package ch.typedef.design.concurrency.locks

import ch.typedef.design.concurrency.awaitAll
import ch.typedef.design.concurrency.chf
import ch.typedef.design.concurrency.waitUntil
import org.assertj.core.api.Assertions.assertThat
import java.lang.management.ManagementFactory
import java.util.concurrent.CyclicBarrier
import kotlin.test.AfterTest
import kotlin.test.Test

/** Creates real deadlocks. The threads are interrupted after each test. */
class UnsafeTransferTest {

    private val a = LockedAccount("A", chf("1000.00"))
    private val b = LockedAccount("B", chf("1000.00"))
    private var threads = emptyList<Thread>()

    @AfterTest
    fun endThreads() {
        threads.forEach { it.interrupt() }
        threads.forEach { it.join(10_000) }
        assertThat(threads.count { it.isAlive }).isZero()
    }

    /** Two opposite transfers, each of which holds its first lock and waits for the second one. */
    private fun deadlock(builder: Thread.Builder) {
        val bothHoldFirst = CyclicBarrier(2)
        threads = listOf(a to b, b to a).map { (from, to) ->
            builder.start {
                try {
                    unsafeTransfer(from, to, chf("1.00")) { bothHoldFirst.awaitAll() }
                } catch (_: InterruptedException) {
                    // Expected: endThreads ends the deadlock
                }
            }
        }
        waitUntil { a.lock.hasQueuedThreads() && b.lock.hasQueuedThreads() }
    }

    private fun reportedByJvm(): List<Long> =
        ManagementFactory.getThreadMXBean().findDeadlockedThreads()?.toList().orEmpty()

    @Test
    fun `opposite transfers block each other`() {
        deadlock(Thread.ofPlatform().daemon())

        threads.forEach { it.join(200) }

        assertThat(threads.count { it.isAlive }).isEqualTo(2)
    }

    @Test
    fun `JVM reports the deadlock of platform threads`() {
        deadlock(Thread.ofPlatform().daemon())

        assertThat(reportedByJvm()).containsAll(threads.map { it.threadId() })
    }

    /** Observes the JDK, not our code. If this fails, correct section 19.6 of the documentation. */
    @Test
    fun `JVM does not report the deadlock of virtual threads`() {
        deadlock(Thread.ofVirtual())

        assertThat(reportedByJvm()).doesNotContainAnyElementsOf(threads.map { it.threadId() })
    }

    @Test
    fun `transfer without a competitor works`() {
        assertThat(unsafeTransfer(a, b, chf("1.00"))).isTrue()
        assertThat(listOf(a.balance, b.balance)).containsExactly(chf("999.00"), chf("1001.00"))
    }
}
