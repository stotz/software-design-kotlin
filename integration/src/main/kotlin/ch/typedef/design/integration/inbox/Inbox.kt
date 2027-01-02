package ch.typedef.design.integration.inbox

import ch.typedef.design.integration.jdbc.Transactions
import ch.typedef.design.integration.jdbc.query
import ch.typedef.design.integration.jdbc.update
import java.sql.Connection
import java.util.UUID

/** What happened to a delivery. In both cases it can be acknowledged to the broker. */
enum class Receipt { PROCESSED, DUPLICATE }

/**
 * Processes each message once, although it may be delivered several times.
 *
 * **Protected state:** none in memory. The primary key of the table `inbox` decides which delivery is the first one. If
 * two arrive at the same time, the database lets the second wait until the first has finished.
 *
 * **Threads:** safe, also with several instances. Does not keep an order, see section 23.5.
 *
 * **Read:** `docs/08-integration-and-messaging.md`, section 8.3.
 *
 * @param receiver name of this receiver, so that several can share the table
 */
class Inbox(
    private val transactions: Transactions,
    private val receiver: String,
) {
    /**
     * Runs [effect] unless the message was processed before. Acknowledge the message only after this function returns.
     *
     * @param effect changes data only through the connection it receives. An email or a call to another service is not
     *   undone when the transaction fails, and needs an outbox of its own
     * @throws Exception the failure of [effect]. The message then counts as not received
     */
    fun handle(
        messageId: UUID,
        effect: (Connection) -> Unit,
    ): Receipt =
        transactions.run { connection ->
            // first, so that a simultaneous delivery waits here and not after the effect
            val inserted =
                connection.update(
                    "INSERT INTO inbox (receiver, message_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    receiver,
                    messageId,
                )
            if (inserted == 0) return@run Receipt.DUPLICATE
            effect(connection)
            Receipt.PROCESSED
        }
}

/**
 * **Do not use: shows a mistake.** Looks up first and stores later. Two deliveries at the same time find nothing, and
 * both take effect. The table has no primary key that would stop the second one.
 *
 * **Protected state:** none.
 *
 * **Threads:** not safe. With a single thread it works, so simple tests do not find the mistake.
 *
 * **Read:** `docs/08-integration-and-messaging.md`, section 8.3.
 */
class UnsafeInbox(
    private val transactions: Transactions,
    private val receiver: String,
) {
    fun handle(
        messageId: UUID,
        effect: (Connection) -> Unit,
    ): Receipt =
        transactions.run { connection ->
            val known =
                connection.query(
                    "SELECT message_id FROM unsafe_inbox WHERE receiver = ? AND message_id = ?",
                    receiver,
                    messageId,
                ) { }
            if (known.isNotEmpty()) return@run Receipt.DUPLICATE
            effect(connection)
            connection.update("INSERT INTO unsafe_inbox (receiver, message_id) VALUES (?, ?)", receiver, messageId)
            Receipt.PROCESSED
        }
}
