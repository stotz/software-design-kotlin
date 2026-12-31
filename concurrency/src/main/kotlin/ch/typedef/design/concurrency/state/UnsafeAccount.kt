package ch.typedef.design.concurrency.state

import ch.typedef.design.domain.Money

/**
 * **Do not use this class.** It shows the mistake: check and update are two separate steps.
 *
 * **Protected state:** none. The balance is shared without protection.
 *
 * **Threads:** not safe. Two callers can pass the check together, and both debits succeed although the balance
 * covers only one. In addition, a thread can see an old balance.
 *
 * **Solutions:** [SynchronizedAccount], [MutexAccount], [OwnedAccount].
 *
 * **Read:** `docs/19-threads-and-coroutines.md`, section 19.4.
 *
 * @property approve is asked between check and update, for example a limit check
 */
class UnsafeAccount(initial: Money, private val approve: (Money) -> Boolean = { true }) {
    /** The current balance. */
    var balance: Money = initial
        private set

    /** Debits [amount] if the balance covers it and [approve] agrees. Returns whether it was debited. */
    fun debit(amount: Money): Boolean {
        if (balance < amount || !approve(amount)) return false
        balance -= amount
        return true
    }
}
