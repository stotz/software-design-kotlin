package ch.typedef.design.concurrency.state

import ch.typedef.design.concurrency.chf
import ch.typedef.design.domain.Money
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

class MutexAccountTest : AccountContractTest() {
    override fun account(initial: Money) = object : TestAccount {
        private val account = MutexAccount(initial)
        override suspend fun debit(amount: Money) = account.debit(amount)
        override suspend fun balance() = account.balance()
    }

    @Test
    fun `rejected approval changes nothing`() = runTest {
        val account = MutexAccount(chf("100.00")) { false }

        assertThat(account.debit(chf("1.00"))).isFalse()
        assertThat(account.balance()).isEqualTo(chf("100.00"))
    }

    @Test
    fun `lock is held while the approval suspends`() = runTest {
        val account = MutexAccount(chf("100.00")) {
            delay(1.seconds)
            true
        }

        val results = List(2) { async { account.debit(chf("100.00")) } }.awaitAll()

        assertThat(results).containsExactly(true, false)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `slow approvals run one after the other`() = runTest {
        val account = MutexAccount(chf("100.00")) {
            delay(1.seconds)
            true
        }

        List(3) { async { account.debit(chf("1.00")) } }.awaitAll()

        assertThat(currentTime).isEqualTo(3_000)
    }
}
