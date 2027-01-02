package ch.typedef.design.concurrency.locks

import ch.typedef.design.concurrency.chf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.assertj.core.api.Assertions.assertThat
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes

/** Runs with virtual time, nothing really waits. */
class DailyLimitTest {

    @Test
    fun `amount up to the limit is reserved`() = runTest {
        val limit = DailyLimit(chf("100.00"))

        assertThat(limit.reserve(chf("60.00"))).isTrue()
        assertThat(limit.reserve(chf("40.00"))).isTrue()
        assertThat(limit.remaining()).isEqualTo(chf("0.00"))
    }

    @Test
    fun `amount above the rest is not reserved`() = runTest {
        val limit = DailyLimit(chf("100.00"))
        limit.reserve(chf("60.00"))

        assertThat(limit.reserve(chf("40.01"))).isFalse()
        assertThat(limit.remaining()).isEqualTo(chf("40.00"))
    }

    // A negative amount would raise the limit
    @Test
    fun `negative amount is rejected`() = runTest {
        val limit = DailyLimit(chf("100.00"))

        assertThat(runCatching { limit.reserve(chf("-1.00")) }.exceptionOrNull())
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThat(limit.remaining()).isEqualTo(chf("100.00"))
    }

    @Test
    fun `reading the rest does not block the next call`() = runTest {
        val limit = DailyLimit(chf("100.00"))
        limit.remaining()

        assertThat(withTimeoutOrNull(1.minutes) { limit.reserve(chf("1.00")) }).isTrue()
    }

    @Test
    fun `public function that calls another one blocks itself`() = runTest {
        val limit = UnsafeDailyLimit(chf("100.00"))

        assertThat(withTimeoutOrNull(1.minutes) { limit.reserve(chf("1.00")) }).isNull()
    }

    @Test
    fun `lock is released when the blocked call is cancelled`() = runTest {
        val limit = UnsafeDailyLimit(chf("100.00"))
        withTimeoutOrNull(1.minutes) { limit.reserve(chf("1.00")) }

        assertThat(limit.remaining()).isEqualTo(chf("100.00"))
    }
}
