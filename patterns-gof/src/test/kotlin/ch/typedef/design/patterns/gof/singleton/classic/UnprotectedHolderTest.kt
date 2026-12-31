package ch.typedef.design.patterns.gof.singleton.classic

import ch.typedef.design.patterns.gof.inParallel
import ch.typedef.design.patterns.gof.singleton.HolderContractTest
import org.assertj.core.api.Assertions.assertThat
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import kotlin.test.Test

class UnprotectedHolderTest : HolderContractTest() {
    override fun holder(create: () -> Any) = Holder(UnprotectedHolder(create)::get)

    @Test
    fun `two threads that pass the check together get two instances`() {
        // Both threads must be inside the creation before either can store its instance
        val bothInside = CyclicBarrier(2)
        val holder = UnprotectedHolder {
            bothInside.await(10, TimeUnit.SECONDS)
            Any()
        }

        val (first, second) = inParallel(2) { holder.get() }

        assertThat(first).isNotSameAs(second)
    }
}
