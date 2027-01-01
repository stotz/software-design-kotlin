package ch.typedef.design.concurrency.state

import ch.typedef.design.concurrency.chf
import ch.typedef.design.concurrency.eur
import ch.typedef.design.concurrency.inParallel
import ch.typedef.design.domain.Money
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.RepeatedTest
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** Behavior that every protected account must have. */
abstract class AccountContractTest {

    /** Common access to the solutions, some of which suspend. */
    protected interface TestAccount {
        suspend fun debit(amount: Money): Boolean
        suspend fun balance(): Money
    }

    protected abstract fun account(initial: Money): TestAccount

    @Test
    fun `debit up to the balance succeeds`() = runBlocking<Unit> {
        val account = account(chf("100.00"))

        assertThat(account.debit(chf("100.00"))).isTrue()
        assertThat(account.balance()).isEqualTo(chf("0.00"))
    }

    @Test
    fun `debit above the balance changes nothing`() = runBlocking<Unit> {
        val account = account(chf("100.00"))

        assertThat(account.debit(chf("100.01"))).isFalse()
        assertThat(account.balance()).isEqualTo(chf("100.00"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["0.00", "-0.01"])
    fun `amount that is not positive is rejected`(amount: String) {
        val account = account(chf("100.00"))

        assertThatThrownBy { runBlocking { account.debit(chf(amount)) } }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("Amount must be positive: CHF $amount")
    }

    @Test
    fun `another currency is rejected and the account remains usable`() {
        val account = account(chf("100.00"))

        assertThatThrownBy { runBlocking { account.debit(eur("1.00")) } }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("Currencies differ: CHF and EUR")
        assertThat(runBlocking { account.debit(chf("1.00")) }).isTrue()
    }

    @Test
    fun `reading the balance does not block the next call`() = runBlocking<Unit> {
        val account = account(chf("100.00"))
        account.balance()

        assertThat(withTimeoutOrNull(10.seconds) { account.debit(chf("1.00")) }).isTrue()
    }

    // 4 x 10,000 x 0.01 = 400. So many updates that a missing lock loses some of them even on a busy computer
    @Test
    fun `no debit is lost`() {
        val account = account(chf("1000.00"))

        inParallel(4) { runBlocking { repeat(10_000) { account.debit(chf("0.01")) } } }

        assertThat(runBlocking { account.balance() }).isEqualTo(chf("600.00"))
    }

    // 1000 / 100 = 10 debits are covered. Repeated, because a single run can pass by chance.
    @RepeatedTest(50)
    fun `simultaneous debits never exceed the balance`() {
        val account = account(chf("1000.00"))

        val results = inParallel(100) { runBlocking { account.debit(chf("100.00")) } }

        assertThat(results.count { it }).isEqualTo(10)
        assertThat(runBlocking { account.balance() }).isEqualTo(chf("0.00"))
    }
}
