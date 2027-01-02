package ch.typedef.design.concurrency.parallel

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class FirstSuccessTest {

    // With assertions enabled, coroutines throw a copy with a better stack trace. The original is its cause
    private fun Throwable.original(): Throwable = cause ?: this

    @Test
    fun `fastest answer wins`() = runTest {
        assertThat(firstSuccess({ delay(1_000); "slow" }, { delay(10); "fast" })).isEqualTo("fast")
    }

    @Test
    fun `answer does not wait for the slower source`() = runTest {
        firstSuccess({ delay(10); "fast" }, { delay(1_000); "slow" })

        assertThat(currentTime).isEqualTo(10)
    }

    @Test
    fun `failing source does not win`() = runTest {
        assertThat(firstSuccess({ throw IOException() }, { delay(50); "slow" })).isEqualTo("slow")
    }

    @Test
    fun `all failures are reported`() = runTest {
        val failure =
            assertFailsWith<IOException> {
                firstSuccess<String>({ delay(20); error("second") }, { throw IOException("first") })
            }

        assertThat(failure).hasMessage("first")
        assertThat(failure.original().suppressed.map { it.message }).containsExactly("second")
    }

    @Test
    fun `same exception from two sources is thrown as it is`() = runTest {
        val shared = IOException("shared")

        val failure = assertFailsWith<IOException> { firstSuccess<String>({ throw shared }, { throw shared }) }

        assertThat(failure.original()).isSameAs(shared)
        assertThat(shared.suppressed).isEmpty()
    }

    @Test
    fun `time limits of all sources are a failure and not a cancellation`() = runTest {
        val slow: suspend () -> String = { withTimeout(50.milliseconds) { awaitCancellation() } }

        assertFailsWith<WorkCancelled> { firstSuccess(slow, slow) }
    }

    @Test
    fun `at least one source is needed`() = runTest {
        assertFailsWith<IllegalArgumentException> { firstSuccess<String>() }
    }

    @Test
    fun `unsafe version waits for the slower source`() = runTest {
        val answer = unsafeFirst({ delay(10); "fast" }, { delay(1_000); "slow" })

        assertThat(answer).isEqualTo("fast")
        assertThat(currentTime).isEqualTo(1_000)
    }

    @Test
    fun `unsafe version prefers a quick failure to an answer`() = runTest {
        assertFailsWith<IOException> { unsafeFirst({ throw IOException() }, { delay(50); "slow" }) }
    }
}
