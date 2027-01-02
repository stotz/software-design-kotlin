package ch.typedef.design.concurrency.parallel

import ch.typedef.design.concurrency.chf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import java.io.IOException
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class AccountPageTest {

    private val rate = BigDecimal("1.07")

    @Test
    fun `page contains both parts`() = runTest {
        val page = loadPage({ chf("100.00") }, { rate })

        assertThat(page).isEqualTo(AccountPage(chf("100.00"), rate))
    }

    @Test
    fun `failing rate leaves the balance`() = runTest {
        val page = loadPage({ delay(10); chf("100.00") }, { throw IOException("no rate") })

        assertThat(page).isEqualTo(AccountPage(chf("100.00"), null))
    }

    @Test
    fun `reason of the missing rate is reported`() = runTest {
        val reasons = mutableListOf<String?>()

        loadPage({ chf("100.00") }, { throw IOException("no rate") }, { reasons += it.message })

        assertThat(reasons).containsExactly("no rate")
    }

    @Test
    fun `failing balance fails the page`() = runTest {
        val failure = assertFailsWith<IOException> { loadPage({ throw IOException("no balance") }, { rate }) }

        assertThat(failure).hasMessage("no balance")
    }

    @Test
    fun `failing balance cancels loading the rate`() = runTest {
        var ended = false

        assertFailsWith<IOException> {
            loadPage({ delay(10); throw IOException() }, { try { awaitCancellation() } finally { ended = true } })
        }

        assertThat(ended).isTrue()
    }

    @Test
    fun `both parts are loaded at the same time`() = runTest {
        loadPage({ delay(200); chf("100.00") }, { delay(200); rate })

        assertThat(currentTime).isEqualTo(200)
    }

    @Test
    fun `time limit of the rate counts as missing rate`() = runTest {
        val page = loadPage({ delay(100); chf("100.00") }, { withTimeout(50.milliseconds) { awaitCancellation() } })

        assertThat(page.rate).isNull()
    }

    @Test
    fun `time limit of the balance is a failure and not a cancellation`() = runTest {
        assertFailsWith<WorkCancelled> {
            loadPage({ withTimeout(50.milliseconds) { awaitCancellation() } }, { rate })
        }
    }

    @Test
    fun `cancelled caller gets no page and no reason`() = runTest {
        val seen = mutableListOf<Any>()
        val caller = launch { seen += loadPage({ chf("100.00") }, { awaitCancellation() }, { seen += it }) }
        runCurrent()

        caller.cancel()
        caller.join()

        assertThat(seen).isEmpty()
    }

    @Test
    fun `unsafe version fails although the failure seems to be caught`() = runTest {
        val failure =
            assertFailsWith<IOException> {
                unsafeLoadPage({ delay(10); chf("100.00") }, { throw IOException("no rate") })
            }

        assertThat(failure).hasMessage("no rate")
    }

    @Test
    fun `unsafe version works as long as nothing fails`() = runTest {
        assertThat(unsafeLoadPage({ chf("100.00") }, { rate })).isEqualTo(AccountPage(chf("100.00"), rate))
    }
}
