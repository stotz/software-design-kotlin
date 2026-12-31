package ch.typedef.design.concurrency.state

import ch.typedef.design.domain.Money

class SynchronizedAccountTest : AccountContractTest() {
    override fun account(initial: Money) = object : TestAccount {
        private val account = SynchronizedAccount(initial)
        override suspend fun debit(amount: Money) = account.debit(amount)
        override suspend fun balance() = account.balance
    }
}
