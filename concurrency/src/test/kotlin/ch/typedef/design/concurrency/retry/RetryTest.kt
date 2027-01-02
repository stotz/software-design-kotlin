package ch.typedef.design.concurrency.retry

import ch.typedef.design.concurrency.parallel.WorkCancelled
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import java.io.IOException
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class RetryTest {

    private val policy = RetryPolicy(maxAttempts = 4, initialDelay = 200.milliseconds, maxDelay = 5.seconds)
    private val again: (Exception) -> Verdict = { Verdict.Again() }
    private var attempts = 0

    /** Always returns the upper or the lower limit of the requested range. */
    private class FixedRandom(private val upper: Boolean) : Random() {
        override fun nextBits(bitCount: Int): Int = 0

        override fun nextDouble(from: Double, until: Double): Double = if (upper) until else from
    }

    private val fullDelay = FixedRandom(upper = true)

    // 200 + 400 + 800
    @Test
    fun `delay doubles until an attempt succeeds`() = runTest {
        val value =
            retrying(policy, again, random = fullDelay) {
                if (++attempts < 4) throw IOException("attempt $attempts")
                "value"
            }

        assertThat(value).isEqualTo("value")
        assertThat(currentTime).isEqualTo(1_400)
    }

    @Test
    fun `last failure reaches the caller`() = runTest {
        val failure =
            assertFailsWith<IOException> {
                retrying<Unit>(policy, again) { throw IOException("attempt ${++attempts}") }
            }

        assertThat(failure).hasMessage("attempt 4")
        assertThat(attempts).isEqualTo(4)
    }

    @Test
    fun `permanent failure is not repeated`() = runTest {
        assertFailsWith<IOException> {
            retrying<Unit>(policy, { Verdict.GiveUp }) { attempts++; throw IOException() }
        }

        assertThat(attempts).isEqualTo(1)
        assertThat(currentTime).isZero()
    }

    @Test
    fun `delay stops growing at the maximum`() = runTest {
        val waits = waitsOf(RetryPolicy(maxAttempts = 8, initialDelay = 200.milliseconds), fullDelay)

        assertThat(waits).containsExactly(
            200.milliseconds, 400.milliseconds, 800.milliseconds, 1_600.milliseconds, 3_200.milliseconds,
            5.seconds, 5.seconds,
        )
    }

    @Test
    fun `lowest delay is half of the value`() = runTest {
        val waits = waitsOf(policy, FixedRandom(upper = false))

        assertThat(waits).containsExactly(100.milliseconds, 200.milliseconds, 400.milliseconds)
    }

    @Test
    fun `delays are spread`() = runTest {
        val first = List(100) { waitsOf(policy, Random(it)).first() }

        assertThat(first).allMatch { it in 100.milliseconds..200.milliseconds }
        assertThat(first.toSet()).hasSizeGreaterThan(90)
    }

    // 30 s requested + 200 ms of our own
    @Test
    fun `waiting time of the service is respected`() = runTest {
        retrying(policy, { Verdict.Again(30.seconds) }, random = fullDelay) { if (++attempts < 2) throw IOException() }

        assertThat(currentTime).isEqualTo(30_200)
    }

    @Test
    fun `waiting time up to the limit is accepted`() = runTest {
        retrying(policy, { Verdict.Again(60.seconds) }) { if (++attempts < 2) throw IOException() }

        assertThat(attempts).isEqualTo(2)
    }

    @Test
    fun `gives up when the service asks for too much time`() = runTest {
        assertFailsWith<IOException> {
            retrying<Unit>(policy, { Verdict.Again(61.seconds) }) { attempts++; throw IOException() }
        }

        assertThat(attempts).isEqualTo(1)
        assertThat(currentTime).isZero()
    }

    @Test
    fun `cancelled during an attempt there is no further one`() = runTest {
        val reports = cancelAfter(10) { delay(1.seconds) }

        assertThat(attempts).isEqualTo(1)
        assertThat(reports).isEmpty()
    }

    @Test
    fun `cancelled while waiting there is no further attempt`() = runTest {
        val reports = cancelAfter(10) { throw IOException() }

        assertThat(attempts).isEqualTo(1)
        assertThat(reports).containsExactly(1) // reported before the cancellation
    }

    @Test
    fun `time limit of an attempt can be repeated`() = runTest {
        val value =
            retrying(policy, { if (it is WorkCancelled) Verdict.Again() else Verdict.GiveUp }) {
                if (++attempts < 3) tooSlow() else "value"
            }

        assertThat(value).isEqualTo("value")
    }

    @Test
    fun `time limit of the last attempt is a failure and not a cancellation`() = runTest {
        assertFailsWith<WorkCancelled> { retrying<Unit>(policy, again) { tooSlow() } }
    }

    @Test
    fun `every retry is reported`() = runTest {
        val reports = mutableListOf<String>()

        assertFailsWith<IOException> {
            retrying<Unit>(policy, again, { n, e, wait -> reports += "$n ${e.message} $wait" }, fullDelay) {
                throw IOException("failure ${++attempts}")
            }
        }

        assertThat(reports).containsExactly("1 failure 1 200ms", "2 failure 2 400ms", "3 failure 3 800ms")
    }

    @Test
    fun `contradicting settings are rejected`() {
        assertFailsWith<IllegalArgumentException> { RetryPolicy(maxAttempts = 0) }
        assertFailsWith<IllegalArgumentException> { RetryPolicy(initialDelay = Duration.ZERO) }
        assertFailsWith<IllegalArgumentException> { RetryPolicy(initialDelay = 2.seconds, maxDelay = 1.seconds) }
        assertFailsWith<IllegalArgumentException> { RetryPolicy(longestWait = Duration.ZERO) }
        assertFailsWith<IllegalArgumentException> { Verdict.Again((-1).seconds) }
    }

    @Test
    fun `one attempt means no retry`() = runTest {
        assertFailsWith<IOException> { retrying<Unit>(RetryPolicy(1), again) { attempts++; throw IOException() } }

        assertThat(attempts).isEqualTo(1)
    }

    @Test
    fun `unsafe version ends silently at the first time limit`() = runTest {
        val reported = failuresOfLaunched { unsafeRetrying<Unit>(4, 1.seconds) { attempts++; tooSlow() } }

        assertThat(attempts).isEqualTo(1)
        assertThat(reported).isEmpty()
    }

    @Test
    fun `safe version reports the same situation`() = runTest {
        val reported = failuresOfLaunched { retrying<Unit>(policy, again) { attempts++; tooSlow() } }

        assertThat(attempts).isEqualTo(4)
        assertThat(reported).hasSize(1).first().isInstanceOf(WorkCancelled::class.java)
    }

    @Test
    fun `unsafe version repeats other failures`() = runTest {
        val value = unsafeRetrying(4, 1.seconds) { if (++attempts < 3) throw IOException() else "value" }

        assertThat(value).isEqualTo("value")
    }

    private suspend fun tooSlow(): Nothing = withTimeout(50.milliseconds) { awaitCancellation() }

    private suspend fun waitsOf(policy: RetryPolicy, random: Random): List<Duration> {
        val waits = mutableListOf<Duration>()
        assertFailsWith<IOException> {
            retrying<Unit>(policy, again, { _, _, wait -> waits += wait }, random) { throw IOException() }
        }
        return waits
    }

    /** Returns the numbers of the reported retries. */
    private suspend fun TestScope.cancelAfter(milliseconds: Long, work: suspend () -> Unit): List<Int> {
        val reports = mutableListOf<Int>()
        val caller = launch { retrying(policy, again, { n, _, _ -> reports += n }) { attempts++; work() } }
        advanceTimeBy(milliseconds)
        caller.cancel()
        caller.join()
        return reports
    }

    /** Runs [work] in a `launch` of its own and returns what reaches the exception handler. */
    private suspend fun TestScope.failuresOfLaunched(work: suspend () -> Unit): List<Throwable> {
        val failures = mutableListOf<Throwable>()
        val handler = CoroutineExceptionHandler { _, failure -> failures += failure }
        CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob() + handler).launch { work() }.join()
        return failures
    }
}
