package ch.typedef.design.patterns.gof.observer.classic

import ch.typedef.design.patterns.gof.observer.Status
import java.util.concurrent.CopyOnWriteArrayList

/** Is called after each change. Runs in the thread of whoever changes the status, so it must be fast. */
fun interface StatusListener {
    fun onChange(status: Status)
}

/**
 * Observer, classic form: the subject keeps a list of listeners and calls them one after the other.
 *
 * **Problem:** several parts must react to a change without the source knowing them.
 *
 * **Advantages:** no dependency from the source to those who react. The reaction is complete when [changeTo] returns,
 * also within the same database transaction.
 *
 * **Disadvantages:** a failing listener stops the following ones, and the exception reaches the caller although the
 * status has already changed. A slow listener slows down the caller. A listener that is never removed stays in memory.
 *
 * **Better alternative:** `StateFlow`, see [ch.typedef.design.patterns.gof.observer.coroutines.StatusFlow].
 *
 * **The classic form is right** for a synchronous reaction in the same transaction, and for Java callers.
 *
 * **Threads:** adding and removing listeners is safe at any time, also from within a listener, because the list is
 * copied on every change. Changing the status from several threads is not ordered: listeners can receive two changes
 * in a different order than they happened. Let only one thread change the status. Calling listeners while holding a
 * lock would order the changes, but invites deadlocks, because a listener is foreign code.
 *
 * **Read:** GoF Observer, p. 293.
 */
class ObservableStatus {
    private val listeners = CopyOnWriteArrayList<StatusListener>()

    /** The current status. */
    @Volatile
    var status: Status = Status.ENTERED
        private set

    /** Adds [listener]. It is not told the current status. Close the returned handle to remove it again. */
    fun addListener(listener: StatusListener): AutoCloseable {
        listeners += listener
        return AutoCloseable { listeners -= listener }
    }

    /** Changes the status and calls all listeners. An exception of a listener is passed on. */
    fun changeTo(next: Status) {
        status = next
        listeners.forEach { it.onChange(next) }
    }
}
