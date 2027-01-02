package ch.typedef.design.integration.inbox

import ch.typedef.design.integration.TestDatabase
import ch.typedef.design.integration.inParallel
import ch.typedef.design.integration.jdbc.query
import ch.typedef.design.integration.jdbc.update
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import java.sql.Connection
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertFailsWith

class InboxTest {

    private val database = TestDatabase()
    private val inbox = Inbox(database.transactions, "statement")
    private val id = UUID.randomUUID()

    init {
        database.addAccount("A", "0")
    }

    @AfterEach
    fun closeDatabase() = database.close()

    /** An effect that shows how often it happened. */
    private fun addOne(connection: Connection) {
        connection.update("UPDATE account SET balance = balance + 1 WHERE id = 'A'")
    }

    private fun effects() = database.balance("A").amount.toInt()

    @Test
    fun `second delivery has no effect`() {
        assertThat(inbox.handle(id, ::addOne)).isEqualTo(Receipt.PROCESSED)
        assertThat(inbox.handle(id, ::addOne)).isEqualTo(Receipt.DUPLICATE)

        assertThat(effects()).isEqualTo(1)
    }

    @Test
    fun `different messages both take effect`() {
        inbox.handle(id, ::addOne)
        inbox.handle(UUID.randomUUID(), ::addOne)

        assertThat(effects()).isEqualTo(2)
    }

    @Test
    fun `simultaneous deliveries take effect once`() {
        val receipts = inParallel(20) { inbox.handle(id, ::addOne) }

        assertThat(receipts.count { it == Receipt.PROCESSED }).isEqualTo(1)
        assertThat(effects()).isEqualTo(1)
    }

    @Test
    fun `failed effect counts as not received`() {
        assertFailsWith<IllegalStateException> { inbox.handle(id) { addOne(it); error("no") } }
        assertThat(effects()).isZero()

        assertThat(inbox.handle(id, ::addOne)).isEqualTo(Receipt.PROCESSED)
        assertThat(effects()).isEqualTo(1)
    }

    // only the same transaction sees the entry before the commit. With two, a crash in between loses or repeats it
    @Test
    fun `effect runs in the transaction that stores the message`() {
        inbox.handle(id) { connection ->
            val visible = connection.query("SELECT message_id FROM inbox") { it.getObject(1, UUID::class.java) }

            assertThat(visible).containsExactly(id)
            assertThat(database.count("inbox")).isZero() // a different transaction
        }
    }

    @Test
    fun `two receivers with a common table both process the message`() {
        inbox.handle(id, ::addOne)

        assertThat(Inbox(database.transactions, "notification").handle(id, ::addOne)).isEqualTo(Receipt.PROCESSED)
    }

    // both have looked up before one of them stores
    @Test
    fun `unsafe version takes effect twice`() {
        val unsafe = UnsafeInbox(database.transactions, "statement")
        val bothLookedUp = CyclicBarrier(2)

        val receipts =
            inParallel(2) {
                unsafe.handle(id) { connection ->
                    bothLookedUp.await(10, TimeUnit.SECONDS)
                    addOne(connection)
                }
            }

        assertThat(receipts).containsOnly(Receipt.PROCESSED)
        assertThat(effects()).isEqualTo(2)
    }

    @Test
    fun `unsafe version looks correct with one thread`() {
        val unsafe = UnsafeInbox(database.transactions, "statement")
        unsafe.handle(id, ::addOne)

        assertThat(unsafe.handle(id, ::addOne)).isEqualTo(Receipt.DUPLICATE)
        assertThat(effects()).isEqualTo(1)
    }
}
