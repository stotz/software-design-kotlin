package ch.typedef.design.patterns.gof.singleton

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import kotlin.test.Test

/** Behavior that every lazy holder must have in a single thread. */
abstract class HolderContractTest {

    /** Common access to the solutions, which have no common type. */
    protected fun interface Holder {
        fun get(): Any
    }

    protected abstract fun holder(create: () -> Any): Holder

    @Test
    fun `nothing is created before the first access`() {
        var creations = 0

        holder {
            creations++
            Any()
        }

        assertThat(creations).isZero()
    }

    @Test
    fun `every access returns the same instance`() {
        val holder = holder { Any() }

        assertThat(holder.get()).isSameAs(holder.get())
    }

    @Test
    fun `failed creation is tried again`() {
        var attempts = 0
        val holder = holder { if (++attempts == 1) error("not ready") else "ready" }

        assertThatThrownBy { holder.get() }.hasMessage("not ready")
        assertThat(holder.get()).isEqualTo("ready")
    }
}
