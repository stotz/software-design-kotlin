package ch.typedef.design.concurrency.loading

import ch.typedef.design.concurrency.parallel.WorkCancelled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.assertj.core.api.Assertions.assertThat
import java.io.IOException
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class LoadingCacheTest {

    private val loaded = mutableListOf<String>()
    private var source = "active"

    private fun TestScope.loadScope() = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())

    /** Loading takes 100 ms and returns what [source] contained at the start. */
    private fun TestScope.cache(
        maxSize: Int = 10,
        validFor: Duration = 10.seconds,
        scope: CoroutineScope = loadScope(),
    ) = LoadingCache<String, String>(scope, maxSize, validFor, testTimeSource) { key ->
        loaded += key
        source.also { delay(100) }
    }

    @Test
    fun `value is loaded once until it expires`() = runTest {
        val cache = cache()
        cache.get("A") // started at 0, finished at 100 ms

        delay(9_899)
        cache.get("A")
        assertThat(loaded).hasSize(1)

        delay(1) // 10,000 ms after the start of loading
        cache.get("A")
        assertThat(loaded).hasSize(2)
    }

    @Test
    fun `simultaneous requests share one load`() = runTest {
        val cache = cache()

        List(50) { async { cache.get("A") } }.awaitAll()

        assertThat(loaded).hasSize(1)
    }

    @Test
    fun `slow load is shared although it takes longer than a value is valid`() = runTest {
        val cache = cache(validFor = 50.milliseconds)
        val first = async { cache.get("A") }
        delay(80)

        cache.get("A")
        first.await()

        assertThat(loaded).hasSize(1)
    }

    @Test
    fun `late load does not bring back the old value`() = runTest {
        val cache = cache()
        val early = async { cache.get("A") }
        delay(50)

        source = "blocked"
        cache.remove("A")

        assertThat(cache.get("A")).isEqualTo("blocked")
        assertThat(early.await()).isEqualTo("active") // asked before the change
        assertThat(cache.get("A")).isEqualTo("blocked")
        assertThat(loaded).hasSize(2)
    }

    @Test
    fun `removing one key does not prevent storing another`() = runTest {
        val cache = cache()
        val other = async { cache.get("B") }
        delay(50)
        cache.remove("A")
        other.await()

        cache.get("B")

        assertThat(loaded).containsExactly("B")
    }

    @Test
    fun `entry that was not used for the longest time leaves`() = runTest {
        val cache = cache(maxSize = 2)
        cache.get("A")
        cache.get("B")
        cache.get("A") // B is now the older one
        cache.get("C")
        loaded.clear()

        cache.get("A")
        cache.get("C")
        assertThat(loaded).isEmpty()

        cache.get("B")
        assertThat(loaded).containsExactly("B")
        assertThat(cache.size).isEqualTo(2)
    }

    @Test
    fun `failure is not stored`() = runTest {
        var calls = 0
        val cache =
            LoadingCache<String, String>(loadScope(), 10, 10.seconds, testTimeSource) {
                if (++calls == 1) throw IOException("down") else "value"
            }

        assertFailsWith<IOException> { cache.get("A") }

        assertThat(cache.size).isZero()
        assertThat(cache.get("A")).isEqualTo("value")
    }

    // the failed load was removed from the map before, its place belongs to somebody else
    @Test
    fun `failure of an older load does not remove a newer value`() = runTest {
        var calls = 0
        val cache =
            LoadingCache<String, Int>(loadScope(), 10, 10.seconds, testTimeSource) {
                val call = ++calls
                if (call == 1) { delay(100); throw IOException("down") }
                call
            }
        val early = async { assertFailsWith<IOException> { cache.get("A") } }
        runCurrent()
        cache.remove("A")
        cache.get("A")
        early.await()

        assertThat(cache.get("A")).isEqualTo(2)
    }

    @Test
    fun `cancelled caller does not take the value away from the others`() = runTest {
        val cache = cache()
        val leaving = launch { cache.get("A") }
        val staying = async { cache.get("A") }
        runCurrent()

        leaving.cancel()

        assertThat(staying.await()).isEqualTo("active")
    }

    @Test
    fun `ended scope is a failure and leaves no entry`() = runTest {
        val scope = loadScope()
        val cache = cache(scope = scope)
        val waiting = async { assertFailsWith<WorkCancelled> { cache.get("A") } }
        runCurrent()

        scope.cancel()

        waiting.await()
        assertFailsWith<WorkCancelled> { cache.get("B") }
        assertThat(cache.size).isZero()
    }

    @Test
    fun `time limit of the load is a failure and not a cancellation`() = runTest {
        val cache =
            LoadingCache<String, String>(loadScope(), 10, 10.seconds, testTimeSource) {
                withTimeout(10) { awaitCancellation() }
            }

        assertFailsWith<WorkCancelled> { cache.get("A") }
    }

    @Test
    fun `size and validity must be positive`() = runTest {
        assertFailsWith<IllegalArgumentException> { cache(maxSize = 0) }
        assertFailsWith<IllegalArgumentException> { cache(validFor = Duration.ZERO) }
    }

    /**
     * Real threads. Each key has a version at the source. A writer raises it, removes the entry and only then publishes
     * the new version. A reader must never receive less than what was published before it asked.
     */
    @Test
    fun `no old value after removing with several threads`() = runBlocking<Unit> {
        val keys = 8
        val versions = AtomicIntegerArray(keys)
        val published = AtomicIntegerArray(keys)
        val loads = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val cache =
            LoadingCache<Int, Int>(loads, maxSize = 5, validFor = 1.minutes) { key ->
                versions.get(key).also { yield() }
            }

        val (old, sizes) =
            withTimeout(10.seconds) {
                val readers =
                    List(6) { seed ->
                        async(Dispatchers.Default) {
                            val random = Random(seed)
                            var old = 0
                            var highest = 0
                            repeat(5_000) {
                                val key = random.nextInt(keys)
                                val expected = published.get(key)
                                if (cache.get(key) < expected) old++
                                highest = maxOf(highest, cache.size)
                            }
                            old to highest
                        }
                    }
                val writer =
                    launch(Dispatchers.Default) {
                        val random = Random(99)
                        repeat(5_000) {
                            val key = random.nextInt(keys)
                            val version = versions.incrementAndGet(key)
                            cache.remove(key)
                            published.set(key, version)
                            yield()
                        }
                    }
                writer.join()
                readers.awaitAll().unzip()
            }
        loads.cancel()

        assertThat(old.sum()).isZero()
        assertThat(sizes.max()).isEqualTo(5)
    }

    @Test
    fun `unsafe version keeps the old value`() = runTest {
        val cache = UnsafeCache<String, String> { source.also { delay(100) } }
        val early = async { cache.get("A") }
        delay(50)

        source = "blocked"
        cache.remove("A")
        early.await()

        assertThat(cache.get("A")).isEqualTo("active")
    }
}
