package ch.typedef.design.integration.jdbc

import ch.typedef.design.integration.Crash
import ch.typedef.design.integration.TestDatabase
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.SQLException
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertFailsWith

class TransactionsTest {

    private val database = TestDatabase()

    @AfterEach
    fun closeDatabase() = database.close()

    private fun insert(connection: Connection) {
        connection.update("INSERT INTO account (id, balance, currency) VALUES ('A', 10, 'CHF')")
    }

    @Test
    fun `successful work is stored and its result returned`() {
        val result = database.transactions.run { insert(it); "done" }

        assertThat(result).isEqualTo("done")
        assertThat(database.count("account")).isEqualTo(1)
    }

    @Test
    fun `exception rolls back and reaches the caller`() {
        val failure = assertFailsWith<IllegalStateException> { database.transactions.run { insert(it); error("no") } }

        assertThat(failure).hasMessage("no")
        assertThat(database.count("account")).isZero()
    }

    @Test
    fun `error rolls back as well`() {
        assertFailsWith<Crash> { database.transactions.run { insert(it); throw Crash() } }

        assertThat(database.count("account")).isZero()
    }

    /**
     * H2 rolls back when a connection is closed, and would hide a missing rollback. JDBC leaves this open, so another
     * database may commit.
     */
    @Test
    fun `error does not rely on closing the connection`() {
        val recorded = RecordingDataSource(database.dataSource)

        assertFailsWith<Crash> { Transactions(recorded.dataSource).run { throw Crash() } }

        assertThat(recorded.calls).containsSubsequence("rollback", "close").doesNotContain("commit")
    }

    @Test
    fun `failure while rolling back does not replace the first one`() {
        val recorded = RecordingDataSource(database.dataSource, failingMethod = "rollback")
        val transactions = Transactions(recorded.dataSource)

        val failure = assertFailsWith<IllegalStateException> { transactions.run { error("first") } }

        assertThat(failure).hasMessage("first")
        assertThat(failure.suppressed.toList()).hasSize(1).first().isInstanceOf(SQLException::class.java)
        assertThat(recorded.calls).contains("close")
    }

    @Test
    fun `failed commit is rolled back and reported`() {
        val recorded = RecordingDataSource(database.dataSource, failingMethod = "commit")

        assertFailsWith<SQLException> { Transactions(recorded.dataSource).run { insert(it) } }

        assertThat(recorded.calls).containsSubsequence("commit", "rollback", "close")
        assertThat(database.count("account")).isZero()
    }

    @Test
    fun `connection is closed after success`() {
        val recorded = RecordingDataSource(database.dataSource)

        Transactions(recorded.dataSource).run { }

        assertThat(recorded.calls).containsSubsequence("commit", "close").doesNotContain("rollback")
    }

    @Test
    fun `isolation level does not depend on the default of the connection`() {
        val serializable =
            RecordingDataSource(database.dataSource) { it.transactionIsolation = Connection.TRANSACTION_SERIALIZABLE }

        val level = Transactions(serializable.dataSource).run { it.transactionIsolation }

        assertThat(level).isEqualTo(Connection.TRANSACTION_READ_COMMITTED)
    }

    /** Passes everything on, notes the calls on the connection, and lets one method fail before it takes effect. */
    private class RecordingDataSource(
        real: DataSource,
        failingMethod: String? = null,
        prepare: (Connection) -> Unit = {},
    ) {
        val calls = mutableListOf<String>()

        val dataSource: DataSource =
            proxy { _, _ ->
                val connection = real.connection.also(prepare)
                proxy<Connection> { method, arguments ->
                    calls += method.name
                    if (method.name == failingMethod) throw SQLException("$failingMethod failed")
                    method.invoke(connection, *arguments)
                }
            }

        private inline fun <reified T> proxy(
            crossinline call: (Method, Array<out Any?>) -> Any?,
        ): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, arguments ->
                try {
                    call(method, arguments ?: emptyArray())
                } catch (e: InvocationTargetException) {
                    throw e.targetException
                }
            } as T
    }
}
