package ch.typedef.design.patterns.gof.decorator

import ch.typedef.design.domain.Money
import ch.typedef.design.patterns.gof.chf
import ch.typedef.design.patterns.gof.eur
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test

/** Behavior that every solution of the decorators must have: logging outside, limit check inside. */
abstract class SenderContractTest {

    protected abstract fun limited(inner: PaymentSender, limit: Money): PaymentSender
    protected abstract fun logging(inner: PaymentSender, log: (String) -> Unit): PaymentSender

    private val recorder = RecordingSender()
    private val log = mutableListOf<String>()
    private val rejected = SendResult.Rejected("limit exceeded")

    private fun sender() = logging(limited(recorder, chf("1000.00"))) { log += it }

    @ParameterizedTest
    @ValueSource(strings = ["999.99", "1000.00"])
    fun `payment up to the limit is sent`(amount: String) {
        val payment = payment("P-1", chf(amount))

        assertThat(sender().send(payment)).isEqualTo(SendResult.Sent)
        assertThat(recorder.sent).containsExactly(payment)
    }

    @Test
    fun `payment above the limit is not sent`() {
        assertThat(sender().send(payment("P-1", chf("1000.01")))).isEqualTo(rejected)
        assertThat(recorder.sent).isEmpty()
    }

    @Test
    fun `sent payment is logged`() {
        sender().send(payment("P-1", chf("1.00")))

        assertThat(log).containsExactly("P-1: Sent")
    }

    @Test
    fun `rejection is logged`() {
        sender().send(payment("P-1", chf("1000.01")))

        assertThat(log).containsExactly("P-1: Rejected(reason=limit exceeded)")
    }

    @Test
    fun `payment in another currency than the limit is not sent`() {
        assertThatThrownBy { sender().send(payment("P-1", eur("1.00"))) }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThat(recorder.sent).isEmpty()
    }

    @Test
    fun `limit applies to each payment of a batch`() {
        val small = payment("P-1", chf("600.00"))
        val large = payment("P-2", chf("1000.01"))
        val exact = payment("P-3", chf("1000.00"))

        assertThat(sender().sendAll(listOf(small, large, exact)))
            .containsExactly(SendResult.Sent, rejected, SendResult.Sent)
        assertThat(recorder.sent).containsExactly(small, exact)
    }

    // Each decorator alone: an outer decorator that splits the batch would hide a missing check inside
    @Test
    fun `limit check alone applies to each payment of a batch`() {
        val small = payment("P-1", chf("600.00"))
        val large = payment("P-2", chf("1000.01"))

        assertThat(limited(recorder, chf("1000.00")).sendAll(listOf(small, large)))
            .containsExactly(SendResult.Sent, rejected)
        assertThat(recorder.sent).containsExactly(small)
    }

    @Test
    fun `each payment of a batch is logged`() {
        sender().sendAll(listOf(payment("P-1", chf("1.00")), payment("P-2", chf("1000.01"))))

        assertThat(log).containsExactly("P-1: Sent", "P-2: Rejected(reason=limit exceeded)")
    }
}
