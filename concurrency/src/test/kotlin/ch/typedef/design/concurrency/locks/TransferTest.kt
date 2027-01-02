package ch.typedef.design.concurrency.locks

import ch.typedef.design.concurrency.chf
import ch.typedef.design.concurrency.eur
import ch.typedef.design.concurrency.inParallel
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import kotlin.test.Test

class TransferTest {

    private val a = LockedAccount("A", chf("1000.00"))
    private val b = LockedAccount("B", chf("500.00"))

    @Test
    fun `transfer moves the amount`() {
        assertThat(transfer(a, b, chf("300.00"))).isTrue()
        assertThat(listOf(a.balance, b.balance)).containsExactly(chf("700.00"), chf("800.00"))
    }

    @Test
    fun `transfer above the balance changes nothing`() {
        assertThat(transfer(b, a, chf("500.01"))).isFalse()
        assertThat(listOf(a.balance, b.balance)).containsExactly(chf("1000.00"), chf("500.00"))
    }

    @Test
    fun `transfer to the same account is rejected`() {
        assertThatThrownBy { transfer(a, a, chf("1.00")) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("Transfer needs two different accounts: A")
    }

    // A negative amount would move money from b to a without checking the balance of b
    @Test
    fun `transfer of a negative amount is rejected`() {
        assertThatThrownBy { transfer(a, b, chf("-1.00")) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThat(listOf(a.balance, b.balance)).containsExactly(chf("1000.00"), chf("500.00"))
    }

    @Test
    fun `failed transfer changes nothing and releases the locks`() {
        val foreign = LockedAccount("C", eur("0.00"))

        assertThatThrownBy { transfer(a, foreign, chf("1.00")) }.isInstanceOf(IllegalArgumentException::class.java)

        assertThat(a.balance).isEqualTo(chf("1000.00"))
        assertThat(listOf(a.lock.isLocked, foreign.lock.isLocked)).containsExactly(false, false)
    }

    // 8 threads, half of them in each direction. The sum stays 1000 + 500 = 1500.
    @Test
    fun `opposite transfers finish and keep the sum`() {
        inParallel(8) { index ->
            repeat(10_000) { if (index % 2 == 0) transfer(a, b, chf("1.00")) else transfer(b, a, chf("1.00")) }
        }

        assertThat(a.balance + b.balance).isEqualTo(chf("1500.00"))
    }
}
