package ch.typedef.design.integration.booking

import ch.typedef.design.integration.inbox.Inbox
import ch.typedef.design.integration.inbox.Receipt
import ch.typedef.design.integration.jdbc.update
import ch.typedef.design.integration.outbox.OutboxMessage

/**
 * Another service: keeps a statement of account from the events.
 *
 * **Protected state:** none in memory. [inbox] makes sure that each event is entered once.
 *
 * **Threads:** safe. The order of the lines follows the order of the calls.
 *
 * **Read:** `docs/08-integration-and-messaging.md`, section 8.3.
 */
class StatementReceiver(private val inbox: Inbox) {
    /** @throws IllegalArgumentException when the message cannot be read. It then counts as not received */
    fun receive(message: OutboxMessage): Receipt {
        val event = PaymentBooked.from(message)
        return inbox.handle(message.id) { connection ->
            connection.update(
                "INSERT INTO statement_line (account, payment_id, amount, balance, currency) VALUES (?, ?, ?, ?, ?)",
                event.account,
                event.payment.value,
                event.amount.amount,
                event.balance.amount,
                event.amount.currency.currencyCode,
            )
        }
    }
}
