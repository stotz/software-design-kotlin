package ch.typedef.design.patterns.gof.singleton

import ch.typedef.design.patterns.gof.inParallel
import org.assertj.core.api.Assertions.assertThat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test

/** Additional behavior of the holders that are safe with several threads. */
abstract class SafeHolderContractTest : HolderContractTest() {

    /**
     * The creation waits up to 100 ms for a second creation to start. A correct holder never starts one, so the wait
     * always ends at its limit. This makes the error of an unprotected holder likely. A passing test is no proof.
     */
    @Test
    fun `threads that start together get the same single instance`() {
        val creations = AtomicInteger()
        val twoInside = CountDownLatch(2)
        val holder = holder {
            creations.incrementAndGet()
            twoInside.countDown()
            twoInside.await(100, TimeUnit.MILLISECONDS)
            Any()
        }

        val instances = inParallel(32) { holder.get() }

        assertThat(creations.get()).isEqualTo(1)
        assertThat(instances.toSet()).hasSize(1)
    }
}
