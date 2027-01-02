package ch.typedef.design.integration.outbox

import ch.typedef.design.integration.jdbc.Transactions
import ch.typedef.design.integration.jdbc.query
import ch.typedef.design.integration.jdbc.toSql
import ch.typedef.design.integration.jdbc.update
import java.time.Clock

/** The broker cannot be reached. Sending later can succeed. */
class BrokerUnavailable(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** The broker does not accept this message, now or later, for example because it is too large. */
class MessageRejected(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Passes messages on. Needs a short time limit of its own, because the publisher waits with a transaction open. */
fun interface Broker {
    /**
     * Returns when the broker has confirmed that it has stored the message.
     *
     * @throws BrokerUnavailable when it cannot be reached
     * @throws MessageRejected when it will never accept this message
     */
    fun send(message: OutboxMessage)
}

/**
 * Sends the messages from the outbox. No message is lost, but after a crash the last one can be sent twice.
 *
 * **Order:** messages with the same key are sent in the order in which they were written. If one is rejected, it is put
 * aside, and the following ones with the same key wait. Other keys continue.
 *
 * **Protected state:** the lock on the row in the table `publisher`. It belongs to the connection, so it also ends if
 * the program crashes.
 *
 * **Threads:** safe. Any number of instances may run, also on several servers. Only one of them sends at a time, the
 * others return at once.
 *
 * **Read:** `docs/23-workflows-and-events.md`, section 23.4.
 */
class OutboxPublisher(
    private val transactions: Transactions,
    private val broker: Broker,
    private val clock: Clock,
) {
    /**
     * Sends until nothing is left or another publisher is active. Call it regularly.
     *
     * @return number of processed messages, including those that were put aside
     * @throws BrokerUnavailable when the broker cannot be reached. The next call continues with the same message
     */
    fun publishAll(): Int {
        var count = 0
        while (publishNext()) count++
        return count
    }

    /** One transaction per message. With several, a crash would send all of them again. */
    private fun publishNext(): Boolean =
        transactions.run { connection ->
            val active = connection.query("SELECT id FROM publisher WHERE id = 1 FOR UPDATE SKIP LOCKED") { }
            if (active.isEmpty()) return@run false // another one is sending

            val (number, message) =
                connection.query(OLDEST_UNSENT) { it.getLong("number") to it.toMessage() }.firstOrNull()
                    ?: return@run false
            val now = clock.instant().toSql()
            try {
                broker.send(message)
                // a crash at this point sends the message again. Marking first would lose it
                connection.update("UPDATE outbox SET sent_at = ? WHERE number = ?", now, number)
            } catch (e: MessageRejected) {
                connection.update(
                    "UPDATE outbox SET parked_at = ?, parked_reason = ? WHERE number = ?",
                    now,
                    e.message?.take(REASON_LENGTH),
                    number,
                )
            }
            true
        }

    private companion object {
        /** Length of the column `parked_reason`. */
        const val REASON_LENGTH = 1000

        /** Skips keys with a message that was put aside. Overtaking it would break their order. */
        const val OLDEST_UNSENT = """
            SELECT number, message_id, message_key, type, payload
            FROM outbox candidate
            WHERE sent_at IS NULL
              AND parked_at IS NULL
              AND NOT EXISTS (
                  SELECT 1 FROM outbox parked
                  WHERE parked.message_key = candidate.message_key AND parked.parked_at IS NOT NULL
              )
            ORDER BY number
            FETCH FIRST 1 ROW ONLY
        """
    }
}

/**
 * **Do not use: shows a mistake.** Remembers the last number it has read instead of marking the messages. Numbers are
 * given when a message is written, not when it is committed. If a smaller number is committed later, it is never read.
 *
 * **Protected state:** none. The last number is not protected either.
 *
 * **Threads:** not safe, and the mistake already happens with a single thread.
 *
 * **Read:** `docs/23-workflows-and-events.md`, section 23.4.
 */
class UnsafeOutboxReader(private val transactions: Transactions) {
    private var lastNumber = 0L

    fun readNew(): List<OutboxMessage> =
        transactions.run { connection ->
            connection.query(
                "SELECT number, message_id, message_key, type, payload FROM outbox WHERE number > ? ORDER BY number",
                lastNumber,
            ) { row ->
                lastNumber = row.getLong("number")
                row.toMessage()
            }
        }
}
