package ch.typedef.design.integration.booking

import ch.typedef.design.integration.Crash
import ch.typedef.design.integration.FakeBroker
import ch.typedef.design.integration.TestClock
import ch.typedef.design.integration.TestDatabase
import ch.typedef.design.integration.booking
import ch.typedef.design.integration.chf
import ch.typedef.design.integration.inbox.Inbox
import ch.typedef.design.integration.inbox.Receipt
import ch.typedef.design.integration.outbox.Outbox
import ch.typedef.design.integration.outbox.OutboxMessage
import ch.typedef.design.integration.outbox.OutboxPublisher
import ch.typedef.design.integration.request.OnceOnly
import ch.typedef.design.integration.request.RequestKey
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.UUID
import kotlin.test.assertFailsWith

/** Everything that can be repeated is repeated. The result must be the same as without any trouble. */
class EndToEndTest {

    private val database = TestDatabase()
    private val clock = TestClock()
    private val broker = FakeBroker()
    private val service = BookingService(Outbox(clock))
    private val onceOnly = OnceOnly(database.transactions)
    private val publisher = OutboxPublisher(database.transactions, broker, clock)
    private val statement = StatementReceiver(Inbox(database.transactions, "statement"))

    init {
        database.addAccount("A", "100")
    }

    @AfterEach
    fun closeDatabase() = database.close()

    private fun request(id: String) =
        onceOnly.handle(RequestKey("client-1", id), id.toByteArray()) { connection ->
            service.book(connection, booking(id, "A", "30.00")).toString()
        }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `each payment is debited once and appears once`(crashAfterSending: Boolean) {
        val payments = listOf("payment-00000001", "payment-00000002")
        for (payment in payments + payments) request(payment)

        val crashed = mutableSetOf<UUID>()
        val crashOnce: (OutboxMessage) -> Unit = { if (crashed.add(it.id)) throw Crash() }
        if (crashAfterSending) broker.afterAccepting = crashOnce else broker.beforeAccepting = crashOnce
        repeat(payments.size) { assertFailsWith<Crash> { publisher.publishAll() } }
        publisher.publishAll()

        val receipts = (broker.messages + broker.messages).map(statement::receive)

        assertThat(database.balance("A")).isEqualTo(chf("40.00"))
        assertThat(receipts.count { it == Receipt.PROCESSED }).isEqualTo(2)
        assertThat(database.texts("SELECT payment_id FROM statement_line ORDER BY number")).isEqualTo(payments)
        assertThat(database.texts("SELECT balance FROM statement_line ORDER BY number")).containsExactly("70", "40")
    }
}
