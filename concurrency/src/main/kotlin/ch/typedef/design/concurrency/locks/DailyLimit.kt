package ch.typedef.design.concurrency.locks

import ch.typedef.design.concurrency.state.requirePositive
import ch.typedef.design.domain.Money
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Daily limit with a thread-safe interface: public functions take the lock, private ones trust that it is held.
 *
 * **Protected state:** the used amount, by [mutex].
 *
 * **Threads:** safe for coroutines on any dispatcher. Public functions must not call each other, because `Mutex` is not
 * reentrant.
 *
 * **Read:** `docs/19-threads-and-coroutines.md`, section 19.5 | POSA4 ch. 16, Thread-Safe Interface.
 */
class DailyLimit(private val limit: Money) {
    private val mutex = Mutex()
    private var used = Money.zero(limit.currency) // protected by mutex

    /** Returns the amount that is still available today. */
    suspend fun remaining(): Money = mutex.withLock { remainingLocked() }

    /**
     * Reserves [amount] if it is still available. Returns whether it was reserved.
     *
     * @throws IllegalArgumentException when [amount] is not positive or has another currency
     */
    suspend fun reserve(amount: Money): Boolean {
        requirePositive(amount)
        return mutex.withLock {
            if (amount > remainingLocked()) {
                false
            } else {
                used += amount
                true
            }
        }
    }

    /** Expects that the caller holds [mutex]. */
    private fun remainingLocked(): Money = limit - used
}

/**
 * **Do not use this class.** It shows the mistake: [reserve] holds the lock and calls [remaining], which needs it too.
 *
 * **Protected state:** the used amount, by [mutex].
 *
 * **Threads:** blocks itself with a single caller already. [reserve] never returns, and no other call does either.
 *
 * **Solution:** [DailyLimit].
 */
class UnsafeDailyLimit(private val limit: Money) {
    private val mutex = Mutex()
    private var used = Money.zero(limit.currency) // protected by mutex

    /** Returns the amount that is still available today. */
    suspend fun remaining(): Money = mutex.withLock { limit - used }

    /** Waits forever. */
    suspend fun reserve(amount: Money): Boolean {
        requirePositive(amount)
        return mutex.withLock {
            if (amount > remaining()) {
                false
            } else {
                used += amount
                true
            }
        }
    }
}
