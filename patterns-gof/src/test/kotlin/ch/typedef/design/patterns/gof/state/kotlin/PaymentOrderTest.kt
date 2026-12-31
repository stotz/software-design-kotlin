package ch.typedef.design.patterns.gof.state.kotlin

import ch.typedef.design.domain.PaymentId
import ch.typedef.design.patterns.gof.state.OrderContractTest
import org.assertj.core.api.Assertions.assertThat
import java.time.Instant
import kotlin.test.Test

/** The contract is checked through the general type. Forbidden calls on a concrete state do not compile (AC-5). */
class PaymentOrderTest : OrderContractTest() {

    private val id = PaymentId("P-1")
    private val noon = Instant.parse("2027-01-04T11:00:00Z")

    override fun perform(from: Status, action: Action): Status? {
        val order = orderIn(from)
        val next = when (action) {
            Action.RELEASE -> order.releaseOrNull("anna")
            Action.EXECUTE -> order.executeOrNull(noon)
            Action.CANCEL -> order.cancelOrNull()
        }
        return when (next) {
            null -> null
            is PaymentOrder.Entered -> Status.ENTERED
            is PaymentOrder.Released -> Status.RELEASED
            is PaymentOrder.Executed -> Status.EXECUTED
            is PaymentOrder.Cancelled -> Status.CANCELLED
        }
    }

    private fun orderIn(status: Status): PaymentOrder {
        val entered = PaymentOrder.Entered(id)
        return when (status) {
            Status.ENTERED -> entered
            Status.RELEASED -> entered.release("anna")
            Status.EXECUTED -> entered.release("anna").execute(noon)
            Status.CANCELLED -> entered.cancel()
        }
    }

    @Test
    fun `released order knows who released it`() {
        assertThat(PaymentOrder.Entered(id).release("anna")).isEqualTo(PaymentOrder.Released(id, "anna"))
    }

    @Test
    fun `executed order knows when it was executed`() {
        assertThat(PaymentOrder.Released(id, "anna").execute(noon)).isEqualTo(PaymentOrder.Executed(id, noon))
    }
}
