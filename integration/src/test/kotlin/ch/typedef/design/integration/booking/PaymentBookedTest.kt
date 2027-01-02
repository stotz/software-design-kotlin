package ch.typedef.design.integration.booking

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId
import ch.typedef.design.integration.chf
import org.assertj.core.api.Assertions.assertThat
import java.util.Currency
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertFailsWith

class PaymentBookedTest {

    private val event = PaymentBooked(PaymentId("P|1"), "A", chf("30.00"), chf("70.00"))
    private val message = event.toMessage(UUID.randomUUID())

    @Test
    fun `event survives the conversion, also with a separator in the id`() {
        assertThat(PaymentBooked.from(message)).isEqualTo(event)
        assertThat(message.key).isEqualTo("A")
    }

    @Test
    fun `other types and formats are rejected`() {
        assertFailsWith<IllegalArgumentException> { PaymentBooked.from(message.copy(type = "AccountClosed")) }
        assertFailsWith<IllegalArgumentException> { PaymentBooked.from(message.copy(payload = "30.00|70.00|CHF")) }
    }

    @Test
    fun `amount and balance need the same currency`() {
        assertFailsWith<IllegalArgumentException> {
            event.copy(balance = Money.of("70.00", Currency.getInstance("EUR")))
        }
    }
}
