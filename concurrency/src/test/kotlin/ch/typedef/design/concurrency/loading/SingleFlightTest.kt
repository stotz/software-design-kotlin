package ch.typedef.design.concurrency.loading

import ch.typedef.design.concurrency.parallel.WorkCancelled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCoroutinesApi::class)
class SingleFlightTest {

    private var loads = 0

    private fun TestScope.loadScope() = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())

    @Test
    fun `simultaneous requests share one load`() = runTest {
        val flight = SingleFlight<String, Int>(loadScope()) { delay(100); ++loads }

        val values = List(50) { async { flight.get("A") } }.awaitAll()

        assertThat(values).hasSize(50).containsOnly(1)
        assertThat(loads).isEqualTo(1)
    }

    @Test
    fun `different keys do not wait for each other`() = runTest {
        val flight = SingleFlight<String, String>(loadScope()) { key -> delay(100); "value of $key" }

        val values = listOf("A", "B", "C").map { async { flight.get(it) } }.awaitAll()

        assertThat(values).containsExactly("value of A", "value of B", "value of C")
        assertThat(currentTime).isEqualTo(100)
    }

    @Test
    fun `value is not kept`() = runTest {
        val flight = SingleFlight<String, Int>(loadScope()) { ++loads }

        flight.get("A")

        assertThat(flight.get("A")).isEqualTo(2)
        assertThat(flight.runningLoads).isZero()
    }

    @Test
    fun `failure is not kept`() = runTest {
        val flight = SingleFlight<String, Int>(loadScope()) { if (++loads == 1) throw IOException("down") else loads }

        assertFailsWith<IOException> { flight.get("A") }

        assertThat(flight.get("A")).isEqualTo(2)
    }

    @Test
    fun `cancelled caller does not take the value away from the others`() = runTest {
        val flight = SingleFlight<String, Int>(loadScope()) { delay(100); ++loads }
        val leaving = launch { flight.get("A") }
        val staying = async { flight.get("A") }
        runCurrent()

        leaving.cancel()

        assertThat(staying.await()).isEqualTo(1)
    }

    @Test
    fun `ended scope is a failure and leaves no entry`() = runTest {
        val scope = loadScope()
        val flight = SingleFlight<String, Int>(scope) { awaitCancellation() }
        val waiting = async { assertFailsWith<WorkCancelled> { flight.get("A") } }
        runCurrent()

        scope.cancel()

        waiting.await()
        assertFailsWith<WorkCancelled> { flight.get("B") }
        assertThat(flight.runningLoads).isZero()
    }

    @Test
    fun `time limit of the load is a failure and not a cancellation`() = runTest {
        val flight = SingleFlight<String, Int>(loadScope()) { withTimeout(10) { awaitCancellation() } }

        assertFailsWith<WorkCancelled> { flight.get("A") }
    }

    @Test
    fun `request after forget does not join an older load`() = runTest {
        var source = "active"
        val flight = SingleFlight<String, String>(loadScope()) { source.also { delay(100) } }
        val early = async { flight.get("A") }
        runCurrent()

        source = "blocked"
        flight.forget("A")

        assertThat(flight.get("A")).isEqualTo("blocked")
        assertThat(early.await()).isEqualTo("active")
    }

    // the older load ends first and must leave the entry of the newer one alone
    @Test
    fun `older load does not remove a newer one`() = runTest {
        val flight = SingleFlight<String, Int>(loadScope()) { ++loads; delay(100); loads }
        val early = async { flight.get("A") }
        delay(50)
        flight.forget("A")
        val later = async { flight.get("A") }
        early.await()

        flight.get("A")
        later.await()

        assertThat(loads).isEqualTo(2)
    }

    @Test
    fun `unsafe version loads twice`() = runTest {
        val flight = UnsafeSingleFlight<String, Int> { delay(100); ++loads }

        List(2) { async { flight.get("A") } }.awaitAll()

        assertThat(loads).isEqualTo(2)
    }
}
