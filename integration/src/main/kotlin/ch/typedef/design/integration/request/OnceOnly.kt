package ch.typedef.design.integration.request

import ch.typedef.design.integration.jdbc.Transactions
import ch.typedef.design.integration.jdbc.query
import ch.typedef.design.integration.jdbc.update
import java.security.MessageDigest
import java.sql.Connection
import java.sql.SQLException
import java.sql.SQLTimeoutException
import java.util.HexFormat

/**
 * Identifies a request. All attempts use the same key.
 *
 * @property client from the login, never from the request. Otherwise one client could read the answers of another
 * @property id chosen by the client, for example a UUID
 * @throws IllegalArgumentException when the length of a value is not permitted
 */
data class RequestKey(
    val client: String,
    val id: String,
) {
    init {
        require(client.length in 1..50) { "Client must have 1 to 50 characters" }
        require(id.length in 16..100) { "Request ID must have 16 to 100 characters" }
    }
}

sealed interface Outcome {
    /** @property repeated true if the answer comes from an earlier attempt */
    data class Answer(
        val text: String,
        val repeated: Boolean,
    ) : Outcome

    /** Same ID, different content. A mistake of the client, for HTTP 422. */
    data object DifferentContent : Outcome

    /** An earlier attempt has not finished yet. The client tries again later with the same ID, for HTTP 409. */
    data object StillRunning : Outcome
}

/**
 * Executes a request once, although the client may send it several times.
 *
 * **Protected state:** none in memory. The primary key of the table `request` decides which attempt is the first one.
 * Later ones wait until it has finished.
 *
 * **Threads:** safe, also with several instances.
 *
 * **Read:** `docs/25-secure-and-reliable-apis.md`, section 25.2.
 */
class OnceOnly(private val transactions: Transactions) {
    /**
     * Runs [action] in the same transaction in which its answer is stored.
     *
     * @param body the bytes as received, before any conversion. They show whether the content is the same
     * @param action changes data only through the connection it receives and returns the answer, at most 4,000
     *   characters. A definite "no" is an answer as well. An exception means "try again", nothing is stored then
     */
    fun handle(
        key: RequestKey,
        body: ByteArray,
        action: (Connection) -> String,
    ): Outcome {
        val fingerprint = sha256(body)
        return try {
            transactions.run { connection ->
                if (insert(connection, key, fingerprint)) {
                    val answer = action(connection)
                    complete(connection, key, answer)
                    Outcome.Answer(answer, repeated = false)
                } else {
                    earlierAnswer(connection, key, fingerprint)
                }
            }
        } catch (_: KeyIsLocked) { // outside the transaction, which is rolled back by now
            Outcome.StillRunning
        }
    }

    private class KeyIsLocked(cause: SQLException) : Exception(cause)

    private fun insert(
        connection: Connection,
        key: RequestKey,
        fingerprint: String,
    ): Boolean =
        try {
            connection.update(
                "INSERT INTO request (client, id, fingerprint) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                key.client,
                key.id,
                fingerprint,
            ) == 1
        } catch (e: SQLException) {
            throw if (isLockTimeout(e)) KeyIsLocked(e) else e
        }

    private fun complete(
        connection: Connection,
        key: RequestKey,
        answer: String,
    ) {
        connection.update("UPDATE request SET answer = ? WHERE client = ? AND id = ?", answer, key.client, key.id)
    }

    /** Sees the answer of the other transaction, because the isolation level is read committed. */
    private fun earlierAnswer(
        connection: Connection,
        key: RequestKey,
        fingerprint: String,
    ): Outcome {
        val (earlierFingerprint, answer) =
            connection
                .query("SELECT fingerprint, answer FROM request WHERE client = ? AND id = ?", key.client, key.id) {
                    it.getString("fingerprint") to it.getString("answer")
                }.single()
        return if (earlierFingerprint == fingerprint) {
            Outcome.Answer(answer, repeated = true)
        } else {
            Outcome.DifferentContent
        }
    }

    private companion object {
        /** SQL state of PostgreSQL for `lock_timeout`. Its driver does not throw [SQLTimeoutException]. */
        const val LOCK_NOT_AVAILABLE = "55P03"

        fun isLockTimeout(e: SQLException): Boolean = e is SQLTimeoutException || e.sqlState == LOCK_NOT_AVAILABLE

        fun sha256(bytes: ByteArray): String =
            HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
    }
}
