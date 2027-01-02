package ch.typedef.design.integration.booking

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId
import ch.typedef.design.integration.outbox.OutboxMessage
import java.util.Currency
import java.util.UUID

/**
 * Event: a payment was debited.
 *
 * The text format stands for JSON or Avro, to avoid a dependency. The payment ID comes last, because it may contain the
 * separator.
 *
 * **Protected state:** none, immutable.
 *
 * **Threads:** can be shared freely.
 *
 * **Read:** `docs/23-workflows-and-events.md`, section 23.6.
 *
 * @property balance balance after the booking, in the currency of [amount]
 */
data class PaymentBooked(
    val payment: PaymentId,
    val account: String,
    val amount: Money,
    val balance: Money,
) {
    init {
        require(amount.currency == balance.currency) { "Currencies differ: $amount and $balance" }
    }

    /** The account is the key, so the events of one account stay in order. */
    fun toMessage(id: UUID): OutboxMessage {
        val parts = listOf(amount.amount.toPlainString(), balance.amount.toPlainString(), amount.currency, payment)
        return OutboxMessage(id, account, TYPE, parts.joinToString(SEPARATOR))
    }

    companion object {
        const val TYPE = "PaymentBooked"
        private const val SEPARATOR = "|"

        /** @throws IllegalArgumentException when [message] has another type or format */
        fun from(message: OutboxMessage): PaymentBooked {
            require(message.type == TYPE) { "Unknown type: ${message.type}" }
            val parts = message.payload.split(SEPARATOR, limit = 4)
            require(parts.size == 4) { "Unknown format in message ${message.id}" }
            val (amount, balance, code, payment) = parts
            val currency = Currency.getInstance(code)
            return PaymentBooked(
                PaymentId(payment),
                message.key,
                Money.of(amount, currency),
                Money.of(balance, currency),
            )
        }
    }
}
