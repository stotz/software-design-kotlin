package ch.typedef.design.di

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId
import org.assertj.core.api.Assertions.assertThat
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Currency
import kotlin.test.Test

class CompositionRootTest {

    private val id = PaymentId("P-1")
    private val amount = Money.of("10.00", Currency.getInstance("CHF"))

    @Test
    fun `root connects cutoff and clock with the service`() {
        val root = CompositionRoot(
            cutoff = LocalTime.of(9, 0),
            clock = Clock.fixed(Instant.parse("2027-01-04T09:00:00Z"), ZoneOffset.UTC),
        )

        assertThat(root.paymentService.submit(id, amount))
            .isEqualTo(SubmitResult.Accepted(Payment(id, amount, LocalDate.of(2027, 1, 5))))
    }

    @Test
    fun `two roots share nothing`() {
        CompositionRoot().paymentService.submit(id, amount)

        assertThat(CompositionRoot().paymentService.find(id)).isNull()
    }
}
