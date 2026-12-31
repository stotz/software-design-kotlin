package ch.typedef.design.patterns.gof.decorator.coroutines

import ch.typedef.design.patterns.gof.chf
import ch.typedef.design.patterns.gof.decorator.SendResult
import ch.typedef.design.patterns.gof.decorator.payment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** Runs with virtual time, nothing really waits. */
@OptIn(ExperimentalCoroutinesApi::class)
class SuspendingSenderTest {

    private val payment = payment("P-1", chf("10.00"))

    @Test
    fun `answer within the limit is returned`() = runTest {
        val sender = SuspendingSender {
            delay(4.seconds)
            SendResult.Rejected("account closed")
        }

        assertThat(sender.withTimeLimit(5.seconds).send(payment)).isEqualTo(SendResult.Rejected("account closed"))
    }

    @Test
    fun `missing answer is unknown and not rejected`() = runTest {
        val sender = SuspendingSender {
            delay(6.seconds)
            SendResult.Sent
        }

        assertThat(sender.withTimeLimit(5.seconds).send(payment)).isEqualTo(SendResult.Unknown)
        assertThat(currentTime).isEqualTo(5_000)
    }

    @Test
    fun `waiting call is cancelled at the limit`() = runTest {
        var cancelled = false
        val sender = SuspendingSender {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }

        sender.withTimeLimit(5.seconds).send(payment)

        assertThat(cancelled).isTrue()
    }

    @Test
    fun `cancellation of the caller is passed on and gives no result`() = runTest {
        var result: SendResult? = null
        var failure: Throwable? = null
        val sender = SuspendingSender { awaitCancellation() }.withTimeLimit(5.seconds)
        val caller = launch {
            try {
                result = sender.send(payment)
            } catch (e: CancellationException) {
                failure = e
                throw e
            }
        }
        runCurrent()

        caller.cancel(CancellationException("user left"))
        caller.join()

        assertThat(result).isNull()
        assertThat(failure).hasMessage("user left")
    }

    @Test
    fun `failure of the inner sender is passed on`() {
        val sender = SuspendingSender { error("connection refused") }

        assertThatThrownBy { runTest { sender.withTimeLimit(5.seconds).send(payment) } }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("connection refused")
    }
}
