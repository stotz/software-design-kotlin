package ch.typedef.design.patterns.gof.state.kotlin

import ch.typedef.design.domain.PaymentId
import java.time.Instant

/**
 * State, Kotlin form: each state is a type and offers only the transitions that are allowed.
 *
 * **Advantages over [ch.typedef.design.patterns.gof.state.classic.PaymentOrder]:** a forbidden transition does not
 * compile. `Entered(id).execute(now)` is an unresolved reference, because [Entered] has no such function. Each state
 * carries only its own data, so there is no "executed, but without a time".
 *
 * **Disadvantages:** the advantage is lost when the caller knows only the general type, for example after loading
 * from the database. Then the functions `releaseOrNull`, `executeOrNull` and `cancelOrNull` decide at runtime.
 * All states must be in the same module and package.
 *
 * **Use the classic form instead** when other modules add states.
 *
 * **Threads:** immutable, each transition returns a new object. This protects each object, not the decision: two
 * threads can still start from the same [Entered] and create a [Released] and a [Cancelled]. Which one counts is
 * decided where the order is stored, for example with a version number.
 *
 * **Read:** GoF State, p. 305.
 */
sealed interface PaymentOrder {
    val id: PaymentId

    /** Entered, waiting for release. */
    data class Entered(override val id: PaymentId) : PaymentOrder {
        fun release(releasedBy: String) = Released(id, releasedBy)
        fun cancel() = Cancelled(id)
    }

    /** Released by [releasedBy], waiting for execution. */
    data class Released(override val id: PaymentId, val releasedBy: String) : PaymentOrder {
        fun execute(executedAt: Instant) = Executed(id, executedAt)
        fun cancel() = Cancelled(id)
    }

    /** Executed at [executedAt]. Final. */
    data class Executed(override val id: PaymentId, val executedAt: Instant) : PaymentOrder

    /** Cancelled. Final. */
    data class Cancelled(override val id: PaymentId) : PaymentOrder
}

/** Releases the order. `null` means that its state does not allow it. */
fun PaymentOrder.releaseOrNull(releasedBy: String): PaymentOrder.Released? = when (this) {
    is PaymentOrder.Entered -> release(releasedBy)
    is PaymentOrder.Released, is PaymentOrder.Executed, is PaymentOrder.Cancelled -> null
}

/** Executes the order. `null` means that its state does not allow it. */
fun PaymentOrder.executeOrNull(executedAt: Instant): PaymentOrder.Executed? = when (this) {
    is PaymentOrder.Released -> execute(executedAt)
    is PaymentOrder.Entered, is PaymentOrder.Executed, is PaymentOrder.Cancelled -> null
}

/** Cancels the order. `null` means that its state does not allow it. */
fun PaymentOrder.cancelOrNull(): PaymentOrder.Cancelled? = when (this) {
    is PaymentOrder.Entered -> cancel()
    is PaymentOrder.Released -> cancel()
    is PaymentOrder.Executed, is PaymentOrder.Cancelled -> null
}
