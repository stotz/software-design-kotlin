package ch.typedef.design.di

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Currency
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test

/** Dates are calculated by hand. Zurich is UTC+1 in January. */
class PaymentServiceTest {

    private val id = PaymentId("P-1")

    private fun chf(amount: String) = Money.of(amount, Currency.getInstance("CHF"))

    private fun serviceAt(instant: String) = PaymentService(
        InMemoryPaymentStore(),
        Clock.fixed(Instant.parse(instant), ZoneId.of("Europe/Zurich")),
        cutoff = LocalTime.of(15, 0),
    )

    @ParameterizedTest
    @CsvSource(
        "2027-01-04T13:59:59Z, 2027-01-04", // 14:59:59 in Zurich
        "2027-01-04T14:00:00Z, 2027-01-05", // exactly 15:00:00
        "2027-01-04T23:30:00Z, 2027-01-05", // already 00:30 on 5 January in Zurich
        "2027-01-31T20:00:00Z, 2027-02-01", // end of month
    )
    fun `value date depends on the cutoff in the time zone of the clock`(now: String, valueDate: LocalDate) {
        assertThat(serviceAt(now).submit(id, chf("10.00")))
            .isEqualTo(SubmitResult.Accepted(Payment(id, chf("10.00"), valueDate)))
    }

    @Test
    fun `accepted payment can be found`() {
        val service = serviceAt("2027-01-04T10:00:00Z")
        service.submit(id, chf("10.00"))

        assertThat(service.find(id)).isEqualTo(Payment(id, chf("10.00"), LocalDate.of(2027, 1, 4)))
    }

    @Test
    fun `unknown payment is not found`() {
        assertThat(serviceAt("2027-01-04T10:00:00Z").find(id)).isNull()
    }

    @Test
    fun `second submission with the same id reports the first payment`() {
        val service = serviceAt("2027-01-04T10:00:00Z")
        service.submit(id, chf("10.00"))

        assertThat(service.submit(id, chf("99.00")))
            .isEqualTo(SubmitResult.Duplicate(Payment(id, chf("10.00"), LocalDate.of(2027, 1, 4))))
    }

    @ParameterizedTest
    @ValueSource(strings = ["0.00", "-0.01"])
    fun `amount that is not positive is rejected`(amount: String) {
        assertThatThrownBy { serviceAt("2027-01-04T10:00:00Z").submit(id, chf(amount)) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("Amount must be positive: CHF $amount")
    }

    @Test
    fun `only one of many simultaneous submissions is accepted`() {
        val service = serviceAt("2027-01-04T10:00:00Z")
        val start = CyclicBarrier(32)
        val pool = Executors.newFixedThreadPool(32)

        val results = try {
            List(32) {
                pool.submit<SubmitResult> {
                    start.await(10, TimeUnit.SECONDS)
                    service.submit(id, chf("10.00"))
                }
            }.map { it.get(10, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }

        assertThat(results.filterIsInstance<SubmitResult.Accepted>()).hasSize(1)
    }
}
