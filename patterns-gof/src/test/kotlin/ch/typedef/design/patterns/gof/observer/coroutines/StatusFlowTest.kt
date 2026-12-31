package ch.typedef.design.patterns.gof.observer.coroutines

import ch.typedef.design.patterns.gof.observer.Status
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** Runs with virtual time, nothing really waits. */
@OptIn(ExperimentalCoroutinesApi::class)
class StatusFlowTest {

    private val subject = StatusFlow()
    private val seen = mutableListOf<Status>()
    private val failures = mutableListOf<String?>()

    /** Scope of the observers. The [job] decides whether a failure reaches the other observers. */
    private fun TestScope.observers(job: CompletableJob) = CoroutineScope(
        job + StandardTestDispatcher(testScheduler) + CoroutineExceptionHandler { _, e -> failures += e.message },
    )

    @Test
    fun `late observer receives the current status immediately`() = runTest {
        subject.changeTo(Status.RELEASED)
        val scope = observers(SupervisorJob())

        scope.launch { subject.status.collect { seen += it } }
        runCurrent()
        scope.cancel()

        assertThat(seen).containsExactly(Status.RELEASED)
    }

    @Test
    fun `failing observer affects neither the other one nor the caller`() = runTest {
        val scope = observers(SupervisorJob())
        scope.launch { subject.status.collect { if (it == Status.RELEASED) error("observer failed") } }
        scope.launch { subject.status.collect { seen += it } }
        runCurrent()

        subject.changeTo(Status.RELEASED)
        runCurrent()
        subject.changeTo(Status.EXECUTED)
        runCurrent()
        scope.cancel()

        assertThat(failures).containsExactly("observer failed")
        assertThat(seen).containsExactly(Status.ENTERED, Status.RELEASED, Status.EXECUTED)
    }

    @Test
    fun `without a supervisor a failing observer cancels the other one`() = runTest {
        val scope = observers(Job())
        scope.launch { subject.status.collect { if (it == Status.RELEASED) error("observer failed") } }
        val other = scope.launch { subject.status.collect { seen += it } }
        runCurrent()

        subject.changeTo(Status.RELEASED)
        runCurrent()

        assertThat(other.isCancelled).isTrue()
    }

    @Test
    fun `slow observer skips intermediate values and receives the latest`() = runTest {
        val scope = observers(SupervisorJob())
        scope.launch {
            subject.status.collect {
                seen += it
                delay(10.seconds)
            }
        }
        runCurrent()

        subject.changeTo(Status.RELEASED)
        subject.changeTo(Status.EXECUTED)
        advanceTimeBy(11.seconds)
        scope.cancel()

        assertThat(seen).containsExactly(Status.ENTERED, Status.EXECUTED)
    }
}
