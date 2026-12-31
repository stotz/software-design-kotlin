package ch.typedef.design.patterns.gof.state.classic

import ch.typedef.design.domain.PaymentId

/**
 * State, classic form: the order delegates every action to an object that represents its current state.
 *
 * **Problem:** what an action does depends on the state. Without the pattern, every function starts with a `when`
 * over the state, and a new state means changing all of them.
 *
 * **Advantages:** the rules of one state are in one place. The caller needs to know only one type.
 *
 * **Disadvantages:** every state offers every action, so a forbidden transition is found only at runtime. Data that
 * exists only in one state, such as the time of execution, has no natural place.
 *
 * **Better alternative:** one type per state, see [ch.typedef.design.patterns.gof.state.kotlin.PaymentOrder].
 *
 * **The classic form is right** when states come from configuration, when other modules add states, or when callers
 * always work with the general type.
 *
 * **Threads:** not safe. An action reads the state and then writes it. Two threads can both read [OrderState.Entered],
 * and the later write wins. Confine an order to one thread, or let the database decide with a version number.
 *
 * **Read:** GoF State, p. 305.
 */
class PaymentOrder(val id: PaymentId) {
    /** The current state. */
    var state: OrderState = OrderState.Entered
        private set

    /** Releases an entered order. @throws IllegalStateException when the state does not allow it */
    fun release() {
        state = state.release()
    }

    /** Executes a released order. @throws IllegalStateException when the state does not allow it */
    fun execute() {
        state = state.execute()
    }

    /** Cancels an order that is not executed yet. @throws IllegalStateException when the state does not allow it */
    fun cancel() {
        state = state.cancel()
    }
}

/**
 * Behavior of a [PaymentOrder] in one state. Each action returns the next state. The default is "not allowed", so a
 * state lists only what it permits.
 *
 * **Threads:** the states have no data and can be shared by all orders.
 */
interface OrderState {
    /** @throws IllegalStateException when the state does not allow it */
    fun release(): OrderState = notAllowed("release")

    /** @throws IllegalStateException when the state does not allow it */
    fun execute(): OrderState = notAllowed("execute")

    /** @throws IllegalStateException when the state does not allow it */
    fun cancel(): OrderState = notAllowed("cancel")

    private fun notAllowed(action: String): Nothing = error("Cannot $action an order in state $this")

    data object Entered : OrderState {
        override fun release() = Released
        override fun cancel() = Cancelled
    }

    data object Released : OrderState {
        override fun execute() = Executed
        override fun cancel() = Cancelled
    }

    data object Executed : OrderState

    data object Cancelled : OrderState
}
