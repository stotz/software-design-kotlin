package ch.typedef.design.integration.jdbc

import java.sql.Connection
import javax.sql.DataSource

/**
 * One transaction with its connection. Rolls back when it is closed, unless [commit] was successful before.
 *
 * Comparable to a guard in C++ that rolls back in its destructor. Kotlin has no destructor, so the caller needs `use`.
 * The compiler does not demand it, therefore the class is internal and [Transactions.run] is the way to use it.
 *
 * Auto-commit is switched off before the first statement. Otherwise each statement would be stored on its own.
 *
 * **Protected state:** none.
 *
 * **Threads:** not safe, belongs to one thread like its connection.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.26.
 */
internal class Transaction(dataSource: DataSource) : AutoCloseable {
    private val open: Connection = dataSource.connection
    private var finished = false

    init {
        try {
            open.transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
            open.autoCommit = false
        } catch (e: Throwable) {
            open.use { throw e } // nobody has the object yet, so nobody else can close the connection
        }
    }

    /** @throws IllegalStateException after [commit], because nobody would commit further changes */
    val connection: Connection
        get() {
            check(!finished) { "Transaction is finished" }
            return open
        }

    fun commit() {
        connection.commit()
        finished = true // not reached if the commit fails, then close() rolls back
    }

    override fun close() {
        open.use {
            if (!finished) {
                finished = true
                it.rollback()
            }
        }
    }
}
