package ch.typedef.design.integration

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId
import ch.typedef.design.integration.booking.Booking
import ch.typedef.design.integration.jdbc.Transactions
import ch.typedef.design.integration.jdbc.query
import ch.typedef.design.integration.jdbc.update
import ch.typedef.design.integration.outbox.Broker
import ch.typedef.design.integration.outbox.OutboxMessage
import org.h2.jdbcx.JdbcDataSource
import org.h2.tools.RunScript
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.SQLException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Currency
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.sql.DataSource

/** The program ends at this point. An `Error`, so that nobody catches it by mistake. */
internal class Crash : Error("crash")

/** Short form for synthetic amounts. */
internal fun chf(amount: String): Money = Money.of(amount, Currency.getInstance("CHF"))

internal fun booking(payment: String, account: String, amount: String) =
    Booking(PaymentId(payment), account, chf(amount))

internal fun message(key: String, payload: String) = OutboxMessage(UUID.randomUUID(), key, "Test", payload)

/** Creates an object for the interface [T] that forwards every call to [call]. */
internal inline fun <reified T> proxy(crossinline call: (Method, Array<out Any?>) -> Any?): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, arguments ->
        try {
            call(method, arguments ?: emptyArray())
        } catch (e: InvocationTargetException) {
            throw e.targetException // the original exception and not the one of the reflection
        }
    } as T

/**
 * As strict as PostgreSQL: after a failed statement, the transaction accepts only a rollback. H2 alone would continue,
 * and hide code that catches a duplicate key and goes on.
 */
private fun strict(dataSource: DataSource): DataSource =
    proxy { method, arguments ->
        val connection = method.invoke(dataSource, *arguments)
        if (connection is Connection) strict(connection) else connection
    }

private fun strict(connection: Connection): Connection {
    var failed = false

    fun checkUsable() {
        if (failed) throw SQLException("Transaction has failed, only a rollback is possible", "25P02")
    }

    fun run(call: () -> Any?): Any? {
        checkUsable()
        return try {
            call()
        } catch (e: InvocationTargetException) {
            failed = true
            throw e
        }
    }

    return proxy { method, arguments ->
        when (method.name) {
            "prepareStatement" -> {
                val statement = run { method.invoke(connection, *arguments) }
                proxy<PreparedStatement> { inner, values -> run { inner.invoke(statement, *values) } }
            }
            "commit" -> run { method.invoke(connection, *arguments) }
            "rollback" -> method.invoke(connection, *arguments).also { failed = false }
            else -> method.invoke(connection, *arguments)
        }
    }
}

/**
 * An empty database in memory with the tables of the module. It exists until [close].
 *
 * @param lockTimeoutMillis how long a transaction waits for another one
 */
internal class TestDatabase(lockTimeoutMillis: Int = 10_000) : AutoCloseable {
    private val h2 =
        JdbcDataSource().apply {
            val options = "MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH"
            setURL("jdbc:h2:mem:${UUID.randomUUID()};$options;LOCK_TIMEOUT=$lockTimeoutMillis")
        }

    /** H2 deletes the database when its last connection is closed. */
    private val keepAlive = h2.connection

    val dataSource: DataSource = strict(h2)

    val transactions = Transactions(dataSource)

    init {
        val script = Transactions::class.java.getResourceAsStream("/ch/typedef/design/integration/schema.sql")
        checkNotNull(script).reader().use { RunScript.execute(keepAlive, it).use { } }
    }

    fun execute(sql: String) {
        transactions.run { connection -> connection.createStatement().use { it.execute(sql) } }
    }

    fun addAccount(id: String, balance: String, currency: String = "CHF") {
        transactions.run {
            it.update("INSERT INTO account (id, balance, currency) VALUES (?, ?, ?)", id, BigDecimal(balance), currency)
        }
    }

    fun balance(account: String): Money = chf(texts("SELECT balance FROM account WHERE id = '$account'").single())

    fun count(table: String): Int = texts("SELECT COUNT(*) FROM $table").single().toInt()

    /** First column of each row as text, amounts without trailing zeros. */
    fun texts(sql: String): List<String> =
        transactions.run { connection ->
            connection.query(sql) { row ->
                val value = row.getObject(1)
                if (value is BigDecimal) value.stripTrailingZeros().toPlainString() else value.toString()
            }
        }

    override fun close() {
        keepAlive.close()
    }
}

/** Collects messages in memory. The two functions can fail before or after the message was accepted. */
internal class FakeBroker : Broker {
    private val accepted = CopyOnWriteArrayList<OutboxMessage>()

    @Volatile
    var beforeAccepting: (OutboxMessage) -> Unit = {}

    @Volatile
    var afterAccepting: (OutboxMessage) -> Unit = {}

    val messages: List<OutboxMessage>
        get() = accepted.toList()

    val payloads: List<String>
        get() = accepted.map { it.payload }

    override fun send(message: OutboxMessage) {
        beforeAccepting(message)
        accepted += message
        afterAccepting(message)
    }
}

/** A clock that moves only when told to. */
internal class TestClock(
    @Volatile private var now: Instant = Instant.parse("2027-01-02T10:00:00Z"),
) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = error("Not needed in tests")

    fun advance(duration: Duration) {
        now += duration
    }
}

/** Gives [work] a pool whose threads end with the test. */
internal fun <T> withThreads(threads: Int, work: (ExecutorService) -> T): T {
    val pool = Executors.newFixedThreadPool(threads, Thread.ofPlatform().daemon().factory())
    try {
        return work(pool)
    } finally {
        pool.shutdownNow()
    }
}

/** Runs [action] in [threads] threads that start together. Fails after ten seconds instead of waiting forever. */
internal fun <T> inParallel(threads: Int, action: (index: Int) -> T): List<T> =
    withThreads(threads) { pool ->
        val start = CyclicBarrier(threads)
        List(threads) { index ->
            pool.submit<T> {
                start.await(10, TimeUnit.SECONDS)
                action(index)
            }
        }.map { it.get(10, TimeUnit.SECONDS) }
    }
