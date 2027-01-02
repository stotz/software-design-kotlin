package ch.typedef.design.integration.outbox

import ch.typedef.design.integration.Crash
import ch.typedef.design.integration.FakeBroker
import ch.typedef.design.integration.TestClock
import ch.typedef.design.integration.TestDatabase
import ch.typedef.design.integration.booking
import ch.typedef.design.integration.booking.BookingResult
import ch.typedef.design.integration.booking.BookingService
import ch.typedef.design.integration.booking.PaymentBooked
import ch.typedef.design.integration.message
import ch.typedef.design.integration.withThreads
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertFailsWith

class OutboxPublisherTest {

    private val database = TestDatabase()
    private val clock = TestClock()
    private val outbox = Outbox(clock)
    private val broker = FakeBroker()
    private val publisher = OutboxPublisher(database.transactions, broker, clock)

    @AfterEach
    fun closeDatabase() = database.close()

    private fun add(vararg messages: OutboxMessage) {
        for (message in messages) database.transactions.run { outbox.add(it, message) }
    }

    private fun status() = database.transactions.run(outbox::status)

    private fun reject(payload: String) {
        broker.beforeAccepting = { if (it.payload == payload) throw MessageRejected("too large") }
    }

    @Test
    fun `messages are sent once and completely`() {
        val first = message("A", "1")
        val second = message("B", "2")
        add(first, second)

        assertThat(publisher.publishAll()).isEqualTo(2)
        assertThat(publisher.publishAll()).isZero()
        assertThat(broker.messages).containsExactly(first, second)
    }

    @Test
    fun `crash before sending delays the message`() {
        add(message("A", "1"))
        broker.beforeAccepting = { throw Crash() }
        assertFailsWith<Crash> { publisher.publishAll() }
        assertThat(broker.messages).isEmpty()

        broker.beforeAccepting = {}
        publisher.publishAll()

        assertThat(broker.payloads).containsExactly("1")
    }

    @Test
    fun `crash after sending repeats the message with the same id`() {
        val message = message("A", "1")
        add(message)
        broker.afterAccepting = { throw Crash() }
        assertFailsWith<Crash> { publisher.publishAll() }

        broker.afterAccepting = {}
        publisher.publishAll()

        assertThat(broker.messages).containsExactly(message, message)
    }

    // only the last message is repeated, not all of the run
    @Test
    fun `crash repeats one message at most`() {
        add(message("A", "1"), message("A", "2"), message("A", "3"))
        broker.afterAccepting = { if (it.payload == "2") throw Crash() }
        assertFailsWith<Crash> { publisher.publishAll() }

        broker.afterAccepting = {}
        publisher.publishAll()

        assertThat(broker.payloads).containsExactly("1", "2", "2", "3")
    }

    /** 8 threads with 50 bookings of 1.00 each on two accounts, while two publishers are sending. */
    @Test
    fun `simultaneous bookings and publishers keep the order of each account`() {
        database.addAccount("A", "200")
        database.addAccount("B", "200")
        val service = BookingService(outbox)
        val finished = AtomicBoolean()

        withThreads(10) { pool ->
            val publishers =
                List(2) {
                    pool.submit {
                        while (!finished.get()) OutboxPublisher(database.transactions, broker, clock).publishAll()
                    }
                }
            val bookings =
                List(8) { thread ->
                    pool.submit {
                        repeat(50) { number ->
                            val account = if ((thread + number) % 2 == 0) "A" else "B"
                            val booking = booking("P-$thread-$number", account, "1.00")
                            val result = database.transactions.run { service.book(it, booking) }
                            check(result is BookingResult.Booked)
                        }
                    }
                }
            bookings.forEach { it.get(10, TimeUnit.SECONDS) }
            finished.set(true)
            publishers.forEach { it.get(10, TimeUnit.SECONDS) }
        }
        publisher.publishAll()

        assertThat(broker.messages).hasSize(400).doesNotHaveDuplicates()
        for (account in listOf("A", "B")) {
            val events = broker.messages.filter { it.key == account }.map(PaymentBooked::from)
            assertThat(events.map { it.balance.amount.toInt() }).isEqualTo((199 downTo 0).toList())
        }
    }

    @Test
    fun `second publisher does not wait for the first`() {
        add(message("A", "1"), message("B", "2"))
        val sending = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        broker.beforeAccepting = {
            sending.countDown()
            check(proceed.await(10, TimeUnit.SECONDS))
        }

        withThreads(2) { pool ->
            val first = pool.submit<Int> { publisher.publishAll() }
            check(sending.await(10, TimeUnit.SECONDS))
            val second = pool.submit<Int> { OutboxPublisher(database.transactions, broker, clock).publishAll() }

            assertThat(second.get(5, TimeUnit.SECONDS)).isZero()
            proceed.countDown()
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(2)
        }
    }

    @Test
    fun `lost connection of the active publisher frees its place`() {
        add(message("A", "1"))
        val lost = database.dataSource.connection
        lost.autoCommit = false
        lost.createStatement().use { it.executeQuery("SELECT id FROM publisher WHERE id = 1 FOR UPDATE").close() }
        assertThat(publisher.publishAll()).isZero()

        lost.close() // without commit

        assertThat(publisher.publishAll()).isEqualTo(1)
    }

    @Test
    fun `unavailable broker ends the run and loses nothing`() {
        add(message("A", "1"), message("B", "2"))
        broker.beforeAccepting = { throw BrokerUnavailable("no connection") }

        assertFailsWith<BrokerUnavailable> { publisher.publishAll() }

        assertThat(status().parked).isZero()
        broker.beforeAccepting = {}
        publisher.publishAll()
        assertThat(broker.payloads).containsExactly("1", "2")
    }

    @Test
    fun `rejected message stops its own key only`() {
        add(message("A", "1"), message("A", "2"), message("B", "3"))
        reject("1")

        publisher.publishAll()

        assertThat(broker.payloads).containsExactly("3")
        assertThat(status().parked).isEqualTo(1)
        assertThat(database.texts("SELECT parked_reason FROM outbox WHERE payload = '1'")).containsExactly("too large")
    }

    @Test
    fun `very long reason does not prevent putting aside`() {
        add(message("A", "1"), message("B", "2"))
        broker.beforeAccepting = { throw MessageRejected("x".repeat(5_000)) }

        publisher.publishAll()

        assertThat(status().parked).isEqualTo(2)
    }

    @Test
    fun `released message and the waiting ones keep their order`() {
        val rejected = message("A", "1")
        add(rejected, message("A", "2"), message("B", "3"))
        reject("1")
        publisher.publishAll()

        broker.beforeAccepting = {}
        val released = database.transactions.run { outbox.release(it, rejected.id) }
        publisher.publishAll()

        assertThat(released).isTrue()
        assertThat(broker.payloads).containsExactly("3", "1", "2")
        assertThat(status()).isEqualTo(OutboxStatus(oldestUnsent = null, parked = 0))
    }

    @Test
    fun `only a parked message can be released`() {
        val waiting = message("A", "1")
        add(waiting)

        assertThat(database.transactions.run { outbox.release(it, waiting.id) }).isFalse()
        assertThat(database.transactions.run { outbox.release(it, UUID.randomUUID()) }).isFalse()
    }

    @Test
    fun `status shows the age of the oldest unsent message`() {
        add(message("A", "1"))
        publisher.publishAll()
        clock.advance(Duration.ofMinutes(5))
        add(message("A", "2"))
        clock.advance(Duration.ofMinutes(5))
        add(message("A", "3"))

        assertThat(status()).isEqualTo(OutboxStatus(Instant.parse("2027-01-02T10:05:00Z"), parked = 0))
    }

    @Test
    fun `only messages sent before the limit are deleted`() {
        add(message("A", "old"))
        publisher.publishAll()
        clock.advance(Duration.ofDays(1))
        add(message("A", "sent at the limit"), message("B", "parked"), message("B", "waiting"))
        reject("parked")
        publisher.publishAll()

        val deleted = database.transactions.run { outbox.deleteSentBefore(it, clock.instant()) }

        assertThat(deleted).isEqualTo(1)
        assertThat(database.texts("SELECT payload FROM outbox ORDER BY number"))
            .containsExactly("sent at the limit", "parked", "waiting")
    }

    // number 1 is committed after number 2
    @Test
    fun `reader that remembers the last number loses a late message`() {
        val reader = UnsafeOutboxReader(database.transactions)
        val read = mutableListOf<OutboxMessage>()

        database.transactions.run { slow ->
            outbox.add(slow, message("A", "1"))
            add(message("B", "2"))
            read += reader.readNew()
        }
        read += reader.readNew()
        publisher.publishAll()

        assertThat(read.map { it.payload }).containsExactly("2")
        assertThat(broker.payloads).containsExactly("1", "2") // the real publisher finds both
    }
}
