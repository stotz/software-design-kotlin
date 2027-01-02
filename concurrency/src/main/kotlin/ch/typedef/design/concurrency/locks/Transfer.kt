package ch.typedef.design.concurrency.locks

import ch.typedef.design.concurrency.state.requirePositive
import ch.typedef.design.domain.Money
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Account that is changed only by [transfer].
 *
 * **Protected state:** the balance, by [lock].
 *
 * **Threads:** safe. A lock per account lets transfers between different accounts run at the same time.
 *
 * @property id unique among all accounts, because it determines the order of the locks
 */
class LockedAccount(val id: String, initial: Money) {
    internal val lock = ReentrantLock()
    internal var current = initial // protected by lock

    /** The current balance. It can have changed as soon as the caller uses it. */
    val balance: Money
        get() = lock.withLock { current }
}

/**
 * Moves [amount] if the balance of [from] covers it. Returns whether it was moved.
 *
 * **Protected state:** both balances. Nobody sees a state in which the amount is missing on both sides, as long as the
 * reader holds both locks.
 *
 * **Threads:** safe. Both locks are always taken in the order of the account id, so two opposite transfers cannot wait
 * for each other.
 *
 * **Read:** `docs/19-threads-and-coroutines.md`, section 19.5 | JCIP ch. 10.
 *
 * @throws IllegalArgumentException when both accounts have the same id, [amount] is not positive, or the currencies
 * differ
 */
fun transfer(from: LockedAccount, to: LockedAccount, amount: Money): Boolean {
    requireDifferent(from, to)
    requirePositive(amount)
    val (first, second) = if (from.id < to.id) from to to else to to from
    return first.lock.withLock {
        second.lock.withLock { move(from, to, amount) }
    }
}

/**
 * **Do not use this function.** It shows the mistake: the locks are taken in the order of the parameters.
 *
 * **Threads:** two opposite transfers can block each other forever. The locks are taken with `lockInterruptibly`, so
 * that a test can end the threads.
 *
 * **Solution:** [transfer].
 *
 * @param afterFirstLock is called while only the first lock is held, so that a test can force the overlap
 * @throws InterruptedException when the thread is interrupted while waiting for a lock
 */
fun unsafeTransfer(
    from: LockedAccount,
    to: LockedAccount,
    amount: Money,
    afterFirstLock: () -> Unit = {},
): Boolean {
    requireDifferent(from, to)
    requirePositive(amount)
    from.lock.lockInterruptibly()
    try {
        afterFirstLock()
        to.lock.lockInterruptibly()
        try {
            return move(from, to, amount)
        } finally {
            to.lock.unlock()
        }
    } finally {
        from.lock.unlock()
    }
}

private fun requireDifferent(from: LockedAccount, to: LockedAccount) {
    require(from.id != to.id) { "Transfer needs two different accounts: ${from.id}" }
}

/** Expects that the caller holds both locks. Calculates both balances first, so that an error changes nothing. */
private fun move(from: LockedAccount, to: LockedAccount, amount: Money): Boolean {
    if (from.current < amount) return false
    val fromAfter = from.current - amount
    val toAfter = to.current + amount
    from.current = fromAfter
    to.current = toAfter
    return true
}
