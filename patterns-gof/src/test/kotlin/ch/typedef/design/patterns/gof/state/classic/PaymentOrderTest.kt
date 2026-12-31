package ch.typedef.design.patterns.gof.state.classic

import ch.typedef.design.domain.PaymentId
import ch.typedef.design.patterns.gof.state.OrderContractTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import kotlin.test.Test

class PaymentOrderTest : OrderContractTest() {

    override fun perform(from: Status, action: Action): Status? {
        val order = orderIn(from)
        try {
            when (action) {
                Action.RELEASE -> order.release()
                Action.EXECUTE -> order.execute()
                Action.CANCEL -> order.cancel()
            }
        } catch (_: IllegalStateException) {
            return null
        }
        return when (order.state) {
            OrderState.Entered -> Status.ENTERED
            OrderState.Released -> Status.RELEASED
            OrderState.Executed -> Status.EXECUTED
            OrderState.Cancelled -> Status.CANCELLED
            else -> error("Unknown state ${order.state}")
        }
    }

    private fun orderIn(status: Status): PaymentOrder {
        val order = PaymentOrder(PaymentId("P-1"))
        when (status) {
            Status.ENTERED -> Unit
            Status.RELEASED -> order.release()
            Status.EXECUTED -> {
                order.release()
                order.execute()
            }
            Status.CANCELLED -> order.cancel()
        }
        return order
    }

    @Test
    fun `forbidden transition names action and state`() {
        assertThatThrownBy { orderIn(Status.ENTERED).execute() }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessage("Cannot execute an order in state Entered")
    }

    @Test
    fun `forbidden transition leaves the state unchanged`() {
        val order = orderIn(Status.EXECUTED)

        assertThatThrownBy { order.cancel() }

        assertThat(order.state).isEqualTo(OrderState.Executed)
    }
}
