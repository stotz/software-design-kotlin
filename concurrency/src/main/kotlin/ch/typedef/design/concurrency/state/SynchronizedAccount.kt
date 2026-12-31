package ch.typedef.design.concurrency.state

import ch.typedef.design.domain.Money

/**
 * Account with `synchronized`: the shortest solution if nothing waits inside the lock.
 *
 * **Protected state:** the balance, by [lock]. Reading takes the lock too, otherwise a thread could see an old value.
 *
 * **Threads:** safe, for platform and virtual threads. A coroutine can call it as well, because the lock is held only
 * for a calculation.
 *
 * **Wrong choice** if a remote call is necessary between check and update. Then use [MutexAccount], or better, make
 * the call before.
 *
 * **Read:** `docs/19-threads-and-coroutines.md`, sections 19.4 and 19.5.
 */
class SynchronizedAccount(initial: Money) {
    private val lock = Any()
    private var current = initial // protected by lock

    /** The current balance. It can have changed as soon as the caller uses it. */
    val balance: Money
        get() = synchronized(lock) { current }

    /**
     * Debits [amount] if the balance covers it. Returns whether it was debited.
     *
     * @throws IllegalArgumentException when [amount] is not positive or has another currency
     */
    fun debit(amount: Money): Boolean {
        requirePositive(amount)
        return synchronized(lock) {
            if (current < amount) {
                false
            } else {
                current -= amount
                true
            }
        }
    }
}

/** @throws IllegalArgumentException when [amount] is not positive */
internal fun requirePositive(amount: Money) {
    require(amount > Money.zero(amount.currency)) { "Amount must be positive: $amount" }
}
