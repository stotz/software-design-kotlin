package ch.typedef.design.integration.booking

import ch.typedef.design.integration.Crash
import ch.typedef.design.integration.FakeBroker
import ch.typedef.design.integration.TestClock
import ch.typedef.design.integration.TestDatabase
import ch.typedef.design.integration.booking
import ch.typedef.design.integration.chf
import ch.typedef.design.integration.inParallel
import ch.typedef.design.integration.outbox.Outbox
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import java.sql.SQLException
import kotlin.test.Test
import kotlin.test.assertFailsWith

class BookingServiceTest {

    private val database = TestDatabase()
    private val service = BookingService(Outbox(TestClock()))

    init {
        database.addAccount("A", "100")
    }

    @AfterEach
    fun closeDatabase() = database.close()

    private fun book(booking: Booking) = database.transactions.run { service.book(it, booking) }

    @Test
    fun `balance and event are stored together`() {
        val result = book(booking("P-1", "A", "30.00"))

        assertThat(result).isEqualTo(BookingResult.Booked(chf("70.00")))
        assertThat(database.balance("A")).isEqualTo(chf("70.00"))
        assertThat(database.texts("SELECT payload FROM outbox")).containsExactly("30.00|70.00|CHF|P-1")
    }

    @Test
    fun `failure after the booking stores neither balance nor event`() {
        assertFailsWith<Crash> {
            database.transactions.run {
                service.book(it, booking("P-1", "A", "30.00"))
                throw Crash()
            }
        }

        assertThat(database.balance("A")).isEqualTo(chf("100.00"))
        assertThat(database.count("outbox")).isZero()
    }

    @Test
    fun `event that cannot be stored undoes the booking`() {
        database.execute("DROP TABLE outbox")

        assertFailsWith<SQLException> { book(booking("P-1", "A", "30.00")) }

        assertThat(database.balance("A")).isEqualTo(chf("100.00"))
    }

    @Test
    fun `whole balance can be used but not more`() {
        assertThat(book(booking("P-1", "A", "100.01"))).isEqualTo(BookingResult.NotCovered)
        assertThat(database.count("outbox")).isZero()

        assertThat(book(booking("P-2", "A", "100.00"))).isEqualTo(BookingResult.Booked(chf("0.00")))
    }

    @Test
    fun `unknown account or other currency is not booked`() {
        database.addAccount("E", "100", "EUR")

        assertThat(book(booking("P-1", "X", "1.00"))).isEqualTo(BookingResult.UnknownAccount)
        assertThat(book(booking("P-2", "E", "1.00"))).isEqualTo(BookingResult.UnknownAccount)
        assertThat(database.count("outbox")).isZero()
    }

    // 100.00 is enough for 3 of 10 bookings of 30.00
    @Test
    fun `simultaneous bookings do not overdraw the account`() {
        val results = inParallel(10) { book(booking("P-$it", "A", "30.00")) }

        assertThat(results.filterIsInstance<BookingResult.Booked>()).hasSize(3)
        assertThat(database.balance("A")).isEqualTo(chf("10.00"))
        assertThat(database.count("outbox")).isEqualTo(3)
    }

    @Test
    fun `amount must be positive`() {
        assertFailsWith<IllegalArgumentException> { booking("P-1", "A", "0.00") }
        assertFailsWith<IllegalArgumentException> { booking("P-1", "A", "-1.00") }
    }

    @Test
    fun `unsafe version loses the event in a crash`() {
        val broker = FakeBroker().apply { beforeAccepting = { throw Crash() } }

        val unsafe = UnsafeBookingService(database.transactions, broker)

        assertFailsWith<Crash> { unsafe.book(booking("P-1", "A", "30.00")) }

        assertThat(database.balance("A")).isEqualTo(chf("70.00"))
        assertThat(broker.messages).isEmpty()
        assertThat(database.count("outbox")).isZero() // nobody will send it later
    }

    @Test
    fun `unsafe version looks correct without a crash`() {
        val broker = FakeBroker()
        val unsafe = UnsafeBookingService(database.transactions, broker)

        unsafe.book(booking("P-1", "A", "30.00"))
        unsafe.book(booking("P-2", "A", "90.00")) // not covered

        assertThat(broker.payloads).containsExactly("30.00|70.00|CHF|P-1")
    }
}
