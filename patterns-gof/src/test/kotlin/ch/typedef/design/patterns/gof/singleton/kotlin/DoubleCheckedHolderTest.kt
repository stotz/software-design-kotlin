package ch.typedef.design.patterns.gof.singleton.kotlin

import ch.typedef.design.patterns.gof.singleton.SafeHolderContractTest
import org.assertj.core.api.Assertions.assertThat
import kotlin.test.Test

class DoubleCheckedHolderTest : SafeHolderContractTest() {
    override fun holder(create: () -> Any) = Holder(DoubleCheckedHolder(create)::get)

    @Test
    fun `reset leads to a new instance`() {
        val holder = DoubleCheckedHolder { Any() }
        val old = holder.get()

        holder.reset()

        assertThat(holder.get()).isNotSameAs(old)
    }
}
