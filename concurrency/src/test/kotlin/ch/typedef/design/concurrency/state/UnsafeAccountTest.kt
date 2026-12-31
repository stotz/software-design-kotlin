package ch.typedef.design.concurrency.state

import ch.typedef.design.concurrency.awaitAll
import ch.typedef.design.concurrency.chf
import ch.typedef.design.concurrency.inParallel
import org.assertj.core.api.Assertions.assertThat
import java.util.concurrent.CyclicBarrier
import kotlin.test.Test

class UnsafeAccountTest {

    @Test
    fun `two callers that pass the check together both succeed`() {
        val bothChecked = CyclicBarrier(2)
        val account = UnsafeAccount(chf("100.00")) {
            bothChecked.awaitAll()
            true
        }

        val results = inParallel(2) { account.debit(chf("100.00")) }

        assertThat(results).containsExactly(true, true)
    }

    @Test
    fun `a single caller notices nothing`() {
        val account = UnsafeAccount(chf("100.00"))

        assertThat(account.debit(chf("100.00"))).isTrue()
        assertThat(account.debit(chf("0.01"))).isFalse()
        assertThat(account.balance).isEqualTo(chf("0.00"))
    }
}
