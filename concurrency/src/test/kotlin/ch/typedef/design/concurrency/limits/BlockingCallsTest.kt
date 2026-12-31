package ch.typedef.design.concurrency.limits

import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Runs in real time, because a blocking call ignores virtual time. */
class BlockingCallsTest {

    @Test
    fun `result within the limit is returned`() = runBlocking<Unit> {
        assertThat(callWithin(10.seconds) { "answer" }).isEqualTo("answer")
        assertThat(unsafeCallWithin(10.seconds) { "answer" }).isEqualTo("answer")
    }

    /** Without the interrupt, the call ends after ten seconds and the test fails. */
    @Test
    fun `blocking call is interrupted at the limit`() = runBlocking<Unit> {
        val interrupted = AtomicBoolean()

        val result = callWithin(50.milliseconds) {
            try {
                CountDownLatch(1).await(10, TimeUnit.SECONDS)
            } catch (e: InterruptedException) {
                interrupted.set(true)
                throw e
            }
            "answer"
        }

        assertThat(result).isNull()
        assertThat(interrupted.get()).isTrue()
    }

    @Test
    fun `without interruption the caller waits for the end of the call`() = runBlocking<Unit> {
        val finished = AtomicBoolean()

        val result = unsafeCallWithin(50.milliseconds) {
            Thread.sleep(1_000)
            finished.set(true)
            "answer"
        }

        assertThat(finished.get()).isTrue()
        assertThat(result).isNull()
    }
}
