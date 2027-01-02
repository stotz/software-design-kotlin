package ch.typedef.design.integration.request

import ch.typedef.design.integration.TestDatabase
import ch.typedef.design.integration.inParallel
import ch.typedef.design.integration.jdbc.Transactions
import ch.typedef.design.integration.jdbc.query
import ch.typedef.design.integration.proxy
import ch.typedef.design.integration.withThreads
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import java.sql.Connection
import java.sql.SQLException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertFailsWith

class OnceOnlyTest {

    private val database = TestDatabase()
    private val onceOnly = OnceOnly(database.transactions)
    private val key = RequestKey("client-1", "0123456789abcdef")
    private val body = "pay 10.00".toByteArray()
    private val runs = AtomicInteger()

    @AfterEach
    fun closeDatabase() = database.close()

    /** Returns a different answer at each run. */
    @Suppress("UNUSED_PARAMETER")
    private fun action(connection: Connection): String = "answer ${runs.incrementAndGet()}"

    @Test
    fun `repeated request receives the stored answer`() {
        assertThat(onceOnly.handle(key, body, ::action)).isEqualTo(Outcome.Answer("answer 1", repeated = false))
        assertThat(onceOnly.handle(key, body, ::action)).isEqualTo(Outcome.Answer("answer 1", repeated = true))

        assertThat(runs).hasValue(1)
    }

    @Test
    fun `same id with different content is not executed`() {
        onceOnly.handle(key, body, ::action)

        val outcome = onceOnly.handle(key, "pay 99.00".toByteArray(), ::action)

        assertThat(outcome).isEqualTo(Outcome.DifferentContent)
        assertThat(runs).hasValue(1)
    }

    @Test
    fun `two clients can use the same id`() {
        onceOnly.handle(key, body, ::action)

        val other = onceOnly.handle(key.copy(client = "client-2"), body, ::action)

        assertThat(other).isEqualTo(Outcome.Answer("answer 2", repeated = false))
    }

    @Test
    fun `simultaneous attempts run once and receive the same answer`() {
        val outcomes = inParallel(20) { onceOnly.handle(key, body, ::action) as Outcome.Answer }

        assertThat(runs).hasValue(1)
        assertThat(outcomes.map { it.text }).containsOnly("answer 1")
        assertThat(outcomes.count { !it.repeated }).isEqualTo(1)
    }

    @Test
    fun `failed action leaves the id free`() {
        assertFailsWith<IllegalStateException> { onceOnly.handle(key, body) { error("down") } }

        assertThat(onceOnly.handle(key, body, ::action)).isEqualTo(Outcome.Answer("answer 1", repeated = false))
    }

    @Test
    fun `action runs in the transaction that stores the answer`() {
        onceOnly.handle(key, body) { connection ->
            val visible = connection.query("SELECT id FROM request") { it.getString(1) }

            assertThat(visible).containsExactly(key.id)
            assertThat(database.count("request")).isZero() // a different transaction
            "done"
        }
    }

    @Test
    fun `attempt that waits too long learns that the first is still running`() {
        TestDatabase(lockTimeoutMillis = 200).use { impatient ->
            val onceOnly = OnceOnly(impatient.transactions)
            val started = CountDownLatch(1)
            val proceed = CountDownLatch(1)
            withThreads(1) { pool ->
                val first =
                    pool.submit<Outcome> {
                        onceOnly.handle(key, body) {
                            started.countDown()
                            check(proceed.await(10, TimeUnit.SECONDS))
                            action(it)
                        }
                    }
                check(started.await(10, TimeUnit.SECONDS))

                assertThat(onceOnly.handle(key, body, ::action)).isEqualTo(Outcome.StillRunning)

                proceed.countDown()
                assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(Outcome.Answer("answer 1", repeated = false))
            }
        }
    }

    /** H2 throws an `SQLTimeoutException`, the driver of PostgreSQL a general exception with this state. */
    @Test
    fun `lock timeout of PostgreSQL is recognized by its state`() {
        val locked =
            proxy<DataSource> { _, _ ->
                val connection = database.dataSource.connection
                proxy<Connection> { method, arguments ->
                    if (method.name == "prepareStatement") throw SQLException("lock timeout", "55P03")
                    method.invoke(connection, *arguments)
                }
            }

        assertThat(OnceOnly(Transactions(locked)).handle(key, body, ::action)).isEqualTo(Outcome.StillRunning)
        assertThat(runs).hasValue(0)
    }

    @Test
    fun `other database failures reach the caller`() {
        database.execute("DROP TABLE request")

        assertFailsWith<SQLException> { onceOnly.handle(key, body, ::action) }
        assertThat(runs).hasValue(0)
    }

    @Test
    fun `length of client and id is limited`() {
        for (id in listOf("x".repeat(15), "x".repeat(101))) {
            assertFailsWith<IllegalArgumentException> { RequestKey("client-1", id) }
        }
        for (client in listOf("", "x".repeat(51))) {
            assertFailsWith<IllegalArgumentException> { RequestKey(client, "x".repeat(16)) }
        }
        RequestKey("x".repeat(50), "x".repeat(100))
    }
}
