package ch.typedef.design.concurrency.resources

import ch.typedef.design.concurrency.parallel.attempt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class BoundedPoolTest {

    private class Connection(val number: Int) {
        val users = AtomicInteger()

        @Volatile
        var usable = true

        @Volatile
        var closed = false
    }

    private val opened = AtomicInteger()
    private val closed = AtomicInteger()
    private val closeFailures = mutableListOf<String?>()

    private fun pool(
        size: Int,
        isUsable: (Connection) -> Boolean = { it.usable },
        closeResource: (Connection) -> Unit = {
            it.closed = true
            closed.incrementAndGet()
        },
        open: suspend () -> Connection = { Connection(opened.incrementAndGet()) },
    ) = BoundedPool(size, open, isUsable, closeResource) { closeFailures += it.message }

    /** Holds one resource until the returned action is called. */
    private fun CoroutineScope.holdOne(pool: BoundedPool<Connection>): () -> Unit {
        val done = CompletableDeferred<Unit>()
        launch { pool.use(1.seconds) { done.await() } }
        return { done.complete(Unit) }
    }

    // Limit

    @Test
    fun `never more resources open than allowed and never two users of one`() = runBlocking {
        val open = AtomicInteger()
        val highest = AtomicInteger()
        val shared = AtomicInteger()
        val pool =
            pool(3, closeResource = { open.decrementAndGet() }) {
                highest.accumulateAndGet(open.incrementAndGet(), ::maxOf)
                Connection(opened.incrementAndGet())
            }

        withTimeout(10.seconds) {
            List(200) { index ->
                async(Dispatchers.Default) {
                    attempt {
                        pool.use(10.seconds) { connection ->
                            if (connection.users.incrementAndGet() > 1) shared.incrementAndGet()
                            delay(1)
                            connection.users.decrementAndGet()
                            if (index % 10 == 0) throw IOException()
                        }
                    }
                }
            }.awaitAll()
        }

        assertThat(shared).hasValue(0)
        assertThat(highest).hasValueLessThanOrEqualTo(3)
        Unit
    }

    @Test
    fun `waiting ends at the limit`() = runTest {
        val pool = pool(1)
        val giveBack = holdOne(pool)
        runCurrent()

        assertFailsWith<PoolExhausted> { pool.use(100.milliseconds) { } }

        assertThat(currentTime).isEqualTo(100)
        giveBack()
    }

    @Test
    fun `pool is usable after somebody waited in vain`() = runTest {
        val pool = pool(1)
        val giveBack = holdOne(pool)
        runCurrent()
        assertFailsWith<PoolExhausted> { pool.use(100.milliseconds) { } }

        giveBack()

        assertThat(pool.use(100.milliseconds) { it.number }).isEqualTo(1)
    }

    @Test
    fun `waiting caller continues when a resource is given back`() = runTest {
        val pool = pool(1)
        val giveBack = holdOne(pool)
        runCurrent()
        val waiting = async { pool.use(1.seconds) { it.number } }
        runCurrent()

        giveBack()

        assertThat(waiting.await()).isEqualTo(1)
    }

    // The limit expires after the acquisition has succeeded and before the waiting has ended
    @Test
    fun `permit is not lost when the limit expires at the last moment`() = runTest {
        var acquired = false

        acquireWithin(
            limit = 100.milliseconds,
            acquire = {
                delay(50)
                testScheduler.advanceTimeBy(100.milliseconds)
            },
            onAcquired = { acquired = true },
        )

        assertThat(acquired).isTrue()
    }

    // 4 requests x (2 - 1) + 1 = 5
    @ParameterizedTest
    @CsvSource("4, 0", "5, 4")
    fun `requests with two resources need a larger pool`(size: Int, expectedSuccesses: Int) = runTest {
        val pool = pool(size)
        val allHaveOne = CompletableDeferred<Unit>()
        var holding = 0

        val results =
            List(4) {
                async {
                    attempt {
                        pool.use(1.seconds) {
                            if (++holding == 4) allHaveOne.complete(Unit)
                            allHaveOne.await()
                            pool.use(1.seconds) { }
                        }
                    }
                }
            }.awaitAll()

        assertThat(results.count { it.isSuccess }).isEqualTo(expectedSuccesses)
    }

    // Reuse

    @Test
    fun `resource is used again`() = runTest {
        val pool = pool(2)
        val first = pool.use(1.seconds) { it }

        assertThat(pool.use(1.seconds) { it }).isSameAs(first)
    }

    @Test
    fun `resource is closed after a failure`() = runTest {
        val pool = pool(1)
        var used: Connection? = null

        assertFailsWith<IOException> { pool.use(1.seconds) { used = it; throw IOException() } }

        assertThat(used!!.closed).isTrue()
        assertThat(pool.use(1.seconds) { it }).isNotSameAs(used)
    }

    @Test
    fun `resource is closed after a cancellation`() = runTest {
        val pool = pool(1)
        var used: Connection? = null
        val user = launch { pool.use(1.seconds) { used = it; awaitCancellation() } }
        runCurrent()

        user.cancel()
        user.join()

        assertThat(used!!.closed).isTrue()
        assertThat(pool.use(1.seconds) { it }).isNotSameAs(used)
    }

    @Test
    fun `unusable resource is closed and replaced`() = runTest {
        val pool = pool(1)
        val first = pool.use(1.seconds) { it }
        first.usable = false

        assertThat(pool.use(1.seconds) { it }).isNotSameAs(first)
        assertThat(first.closed).isTrue()
    }

    @Test
    fun `failing check counts as unusable`() = runTest {
        val pool = pool(1, isUsable = { throw IOException() })
        val first = pool.use(1.seconds) { it }

        assertThat(pool.use(1.seconds) { it }).isNotSameAs(first)
        assertThat(first.closed).isTrue()
    }

    @Test
    fun `failure while opening returns the permit`() = runTest {
        var attempts = 0
        val pool = pool(1) { if (++attempts == 1) throw IOException("down") else Connection(attempts) }

        val failure = assertFailsWith<IOException> { pool.use(1.seconds) { } }

        assertThat(failure).hasMessage("down")
        assertThat(pool.use(1.seconds) { it.number }).isEqualTo(2)
    }

    @Test
    fun `failure while closing does not hide the failure of the work`() = runTest {
        val pool = pool(1, closeResource = { throw IOException("close") })

        val failure = assertFailsWith<IOException> { pool.use(1.seconds) { throw IOException("work") } }

        assertThat(failure).hasMessage("work")
        assertThat(closeFailures).containsExactly("close")
    }

    // End

    @Test
    fun `closing the pool closes idle resources`() = runTest {
        val pool = pool(2)
        val giveBack = holdOne(pool)
        runCurrent()
        pool.use(1.seconds) { }
        giveBack()
        runCurrent()

        pool.close()

        assertThat(opened).hasValue(2)
        assertThat(closed).hasValue(2)
    }

    @Test
    fun `resource in use is closed when it is given back`() = runTest {
        val pool = pool(1)
        val giveBack = holdOne(pool)
        runCurrent()

        pool.close()
        assertThat(closed).hasValue(0)
        giveBack()
        runCurrent()

        assertThat(closed).hasValue(1)
    }

    @Test
    fun `closed pool rejects new requests`() = runTest {
        val pool = pool(1)
        pool.close()

        assertFailsWith<IllegalStateException> { pool.use(1.seconds) { } }

        assertThat(opened).hasValue(0)
    }

    @Test
    fun `closed pool rejects at once even if a resource is still in use`() = runTest {
        val pool = pool(1)
        val giveBack = holdOne(pool)
        runCurrent()
        pool.close()

        val failure = assertFailsWith<IllegalStateException> { pool.use(1.seconds) { } }

        assertThat(failure).hasMessage("Pool is closed")
        assertThat(currentTime).isEqualTo(0)
        giveBack()
    }

    @Test
    fun `closed pool rejects callers that are waiting`() = runTest {
        val pool = pool(1)
        val giveBack = holdOne(pool)
        runCurrent()
        val waiting = async { attempt { pool.use(1.seconds) { } } }
        runCurrent()

        pool.close()
        giveBack()

        assertThat(waiting.await().exceptionOrNull()).hasMessage("Pool is closed")
        assertThat(opened).hasValue(1)
    }

    @Test
    fun `closing twice has no effect`() = runTest {
        val pool = pool(1)
        pool.use(1.seconds) { }

        pool.close()
        pool.close()

        assertThat(closed).hasValue(1)
    }

    // Arguments

    @ParameterizedTest
    @ValueSource(ints = [0, -1])
    fun `size must be positive`(size: Int) {
        assertFailsWith<IllegalArgumentException> { pool(size) }
    }

    @Test
    fun `limit must be positive`() = runTest {
        assertFailsWith<IllegalArgumentException> { pool(1).use(0.seconds) { } }
    }

    @Test
    fun `cancelled waiting caller takes no permit`() = runTest {
        val pool = pool(1)
        val giveBack = holdOne(pool)
        runCurrent()
        val waiting = async { pool.use(10.seconds) { } }
        advanceTimeBy(10)

        waiting.cancel()
        assertFailsWith<CancellationException> { waiting.await() }
        giveBack()

        assertThat(pool.use(1.seconds) { it.number }).isEqualTo(1)
    }
}
