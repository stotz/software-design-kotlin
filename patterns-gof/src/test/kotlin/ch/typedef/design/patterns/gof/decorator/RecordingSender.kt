package ch.typedef.design.patterns.gof.decorator

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId

/** Sends nothing, remembers what it received. */
internal class RecordingSender : PaymentSender {
    val sent = mutableListOf<Payment>()

    override fun send(payment: Payment): SendResult {
        sent += payment
        return SendResult.Sent
    }
}

internal fun payment(id: String, amount: Money) = Payment(PaymentId(id), amount)
