package ch.typedef.design.patterns.gof.observer.coroutines

import ch.typedef.design.patterns.gof.observer.Status
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Observer with coroutines: the subject publishes its state, each observer collects it in a coroutine of its own.
 *
 * **Advantages over [ch.typedef.design.patterns.gof.observer.classic.ObservableStatus]:** a failing or slow observer
 * affects neither the others nor the caller. A late observer receives the current status immediately. An observer ends
 * with its scope, so nobody has to remember to remove it.
 *
 * **Disadvantages:** an observer that is too slow skips intermediate values and sees only the latest one. The
 * reaction happens later and outside the transaction of the caller. Isolation needs a scope with a `SupervisorJob`:
 * with a normal `Job`, one failing observer cancels the others.
 *
 * **Wrong choice** when every change counts, for example for bookings or an audit log. Use a channel, or a table if
 * nothing may be lost.
 *
 * **Threads:** safe. [changeTo] can be called from any thread and never waits for an observer.
 *
 * **Read:** GoF Observer, p. 293.
 */
class StatusFlow {
    private val current = MutableStateFlow(Status.ENTERED)

    /** The current status and all later ones. Read-only for observers. */
    val status: StateFlow<Status> = current.asStateFlow()

    /** Changes the status. Setting the current status again notifies nobody. */
    fun changeTo(next: Status) {
        current.value = next
    }
}
