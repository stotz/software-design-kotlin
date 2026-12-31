package ch.typedef.design.concurrency.state

import ch.typedef.design.domain.Money
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Account with `Mutex`: for the case that something suspends between check and update.
 *
 * **Protected state:** the balance, by [mutex]. The lock stays held while [approve] suspends.
 *
 * **Disadvantage:** all callers of this account wait for [approve]. With a slow remote call, one debit after the other
 * takes that long. Give [approve] a time limit.
 *
 * **Threads:** safe for coroutines on any dispatcher. Not reentrant: [approve] must not call this account, otherwise
 * it waits forever.
 *
 * **Read:** `docs/19-threads-and-coroutines.md`, section 19.5, and `docs/17-kotlin-solutions.md`, section 17.5.
 *
 * @property approve is asked between check and update, for example a limit check
 */
class MutexAccount(initial: Money, private val approve: suspend (Money) -> Boolean = { true }) {
    private val mutex = Mutex()
    private var current = initial // protected by mutex

    /** Returns the current balance. It can have changed as soon as the caller uses it. */
    suspend fun balance(): Money = mutex.withLock { current }

    /**
     * Debits [amount] if the balance covers it and [approve] agrees. Returns whether it was debited.
     *
     * If the caller is cancelled while waiting, nothing is debited.
     *
     * @throws IllegalArgumentException when [amount] is not positive or has another currency
     */
    suspend fun debit(amount: Money): Boolean {
        requirePositive(amount)
        return mutex.withLock {
            if (current < amount || !approve(amount)) {
                false
            } else {
                current -= amount
                true
            }
        }
    }
}
