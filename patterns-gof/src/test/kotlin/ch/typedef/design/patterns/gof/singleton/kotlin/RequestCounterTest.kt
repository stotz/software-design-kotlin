package ch.typedef.design.patterns.gof.singleton.kotlin

import ch.typedef.design.patterns.gof.inParallel
import org.assertj.core.api.Assertions.assertThat
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test

class RequestCounterTest {

    @Test
    fun `object is created once when threads start together`() {
        inParallel(32) { ProbedObject.touch() }

        assertThat(Creations.count.get()).isEqualTo(1)
    }

    /** Checks only that no number is given twice, because the count is shared by the whole JVM. */
    @Test
    fun `no number is given twice`() {
        val numbers = inParallel(32) { List(1_000) { RequestCounter.next() } }.flatten()

        assertThat(numbers.toSet().size).isEqualTo(32_000)
    }

    /** Counts the creations of [ProbedObject]. Outside of it, so that reading the count does not create it. */
    private object Creations {
        val count = AtomicInteger()
    }

    private object ProbedObject {
        init {
            Creations.count.incrementAndGet()
        }

        fun touch() = Unit
    }
}
