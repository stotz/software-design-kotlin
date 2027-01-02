package ch.typedef.design.integration.outbox

import ch.typedef.design.integration.jdbc.query
import ch.typedef.design.integration.jdbc.toSql
import ch.typedef.design.integration.jdbc.update
import java.sql.Connection
import java.sql.ResultSet
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID

/**
 * An event on its way to others.
 *
 * @property id stays the same when the message is sent again. The receiver recognizes duplicates by it
 * @property key messages with the same key arrive in the order in which they were written, for example an account
 */
data class OutboxMessage(
    val id: UUID,
    val key: String,
    val type: String,
    val payload: String,
)

/**
 * For monitoring. Set an alarm for both values.
 *
 * @property oldestUnsent when the oldest unsent message was written, also if it is parked. Null if all are sent
 * @property parked number of messages that were put aside
 */
data class OutboxStatus(
    val oldestUnsent: Instant?,
    val parked: Int,
)

/**
 * Stores events in the same transaction as the change they report. [OutboxPublisher] sends them later.
 *
 * **Protected state:** none in memory. The table `outbox` is protected by the transaction of the caller.
 *
 * **Threads:** safe if each thread uses a connection of its own.
 *
 * **Read:** `docs/23-workflows-and-events.md`, section 23.4.
 */
class Outbox(private val clock: Clock) {
    /**
     * Stores [message] in the transaction of [connection].
     *
     * **Change the business row first, then call this function.** The lock on that row puts changes with the same key
     * in order, and the numbers in the outbox follow. The other way round, an older state can be sent last.
     */
    fun add(
        connection: Connection,
        message: OutboxMessage,
    ) {
        connection.update(
            "INSERT INTO outbox (message_id, message_key, type, payload, created_at) VALUES (?, ?, ?, ?, ?)",
            message.id,
            message.key,
            message.type,
            message.payload,
            clock.instant().toSql(),
        )
    }

    fun status(connection: Connection): OutboxStatus =
        connection
            .query(
                "SELECT MIN(created_at) AS oldest, COUNT(parked_at) AS parked FROM outbox WHERE sent_at IS NULL",
            ) { OutboxStatus(it.getObject("oldest", OffsetDateTime::class.java)?.toInstant(), it.getInt("parked")) }
            .single()

    /**
     * Lets a message that was put aside be sent again, for example after a correction at the receiver. The messages
     * with the same key that had to wait follow it.
     *
     * @return false if there is no such message
     */
    fun release(
        connection: Connection,
        messageId: UUID,
    ): Boolean =
        connection.update(
            "UPDATE outbox SET parked_at = NULL, parked_reason = NULL WHERE message_id = ? AND parked_at IS NOT NULL",
            messageId,
        ) == 1

    /** Deletes messages that were sent before [limit] and returns their number. Unsent ones always remain. */
    fun deleteSentBefore(
        connection: Connection,
        limit: Instant,
    ): Int = connection.update("DELETE FROM outbox WHERE sent_at < ?", limit.toSql())
}

internal fun ResultSet.toMessage() =
    OutboxMessage(
        id = getObject("message_id", UUID::class.java),
        key = getString("message_key"),
        type = getString("type"),
        payload = getString("payload"),
    )
