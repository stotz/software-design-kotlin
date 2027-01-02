package ch.typedef.design.integration.jdbc

import java.sql.Connection
import java.sql.SQLException
import javax.sql.DataSource

/**
 * Runs work in a database transaction. All or nothing is stored.
 *
 * The work receives the connection as a parameter. Every function that takes part has to accept it, so the code shows
 * what belongs together. Do not keep the connection, it is closed afterwards.
 *
 * **Protected state:** none. The database protects the data.
 *
 * **Threads:** safe if [dataSource] is. Each call uses a connection of its own. Do not call [run] from within [run]:
 * the inner transaction would be independent, and could wait forever for a lock of the outer one.
 *
 * **Read:** `docs/23-workflows-and-events.md`, section 23.4.
 */
class Transactions(private val dataSource: DataSource) {
    /**
     * Commits after [work], or rolls back if it throws. The isolation level is always read committed: after waiting for
     * another transaction, the next statement has to see what that one has stored.
     *
     * @throws SQLException when the database fails. After a failed commit it can be unclear whether the data is stored
     */
    fun <T> run(work: (Connection) -> T): T =
        dataSource.connection.use { connection ->
            connection.transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
            connection.autoCommit = false
            try {
                work(connection).also { connection.commit() }
            } catch (failure: Throwable) { // also an Error, otherwise closing decides what happens to the data
                try {
                    connection.rollback()
                } catch (second: SQLException) {
                    failure.addSuppressed(second)
                }
                throw failure
            }
        }
}
