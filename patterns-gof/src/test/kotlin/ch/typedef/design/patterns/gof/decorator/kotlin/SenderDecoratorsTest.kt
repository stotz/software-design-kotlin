package ch.typedef.design.patterns.gof.decorator.kotlin

import ch.typedef.design.domain.Money
import ch.typedef.design.patterns.gof.chf
import ch.typedef.design.patterns.gof.decorator.Payment
import ch.typedef.design.patterns.gof.decorator.PaymentSender
import ch.typedef.design.patterns.gof.decorator.RecordingSender
import ch.typedef.design.patterns.gof.decorator.SendResult
import ch.typedef.design.patterns.gof.decorator.SenderContractTest
import ch.typedef.design.patterns.gof.decorator.payment
import org.assertj.core.api.Assertions.assertThat
import kotlin.test.Test

class SenderDecoratorsTest : SenderContractTest() {
    override fun limited(inner: PaymentSender, limit: Money) = LimitedSender(inner, limit)
    override fun logging(inner: PaymentSender, log: (String) -> Unit) = LoggingSender(inner, log)

    /** The mistake that [LimitedSender] avoids: only `send` is overridden. */
    private class ForgetfulSender(private val inner: PaymentSender, private val limit: Money) :
        PaymentSender by inner {
        override fun send(payment: Payment): SendResult =
            if (payment.amount > limit) SendResult.Rejected("limit exceeded") else inner.send(payment)
    }

    @Test
    fun `without the override of sendAll a batch bypasses the limit`() {
        val recorder = RecordingSender()
        val large = payment("P-1", chf("1000.01"))

        ForgetfulSender(recorder, chf("1000.00")).sendAll(listOf(large))

        assertThat(recorder.sent).containsExactly(large)
    }
}
