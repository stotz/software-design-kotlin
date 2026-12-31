package ch.typedef.design.patterns.gof.decorator

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId

/** One payment to be sent. */
data class Payment(val id: PaymentId, val amount: Money)

/** What the caller knows after trying to send a payment. */
sealed interface SendResult {
    /** The payment was handed over. */
    data object Sent : SendResult

    /** The payment was not sent, for the given [reason]. */
    data class Rejected(val reason: String) : SendResult

    /**
     * There was no answer in time. The payment may have been executed, so sending it again without checking can
     * execute it twice.
     */
    data object Unknown : SendResult
}

/** The component that is decorated. Shared by the classic and the Kotlin solution. */
interface PaymentSender {
    /** Sends one payment. */
    fun send(payment: Payment): SendResult

    /** Sends several payments. The results have the order of [payments]. A rejected payment does not stop the rest. */
    fun sendAll(payments: List<Payment>): List<SendResult> = payments.map { send(it) }
}
