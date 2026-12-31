package ch.typedef.design.concurrency.limits

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Timeout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test

class ParallelLimitTest {

    /**
     * The first 10 calls wait for each other, so the limit is really reached. An 11th call would be counted while they
     * wait up to 100 ms for it.
     */
    @Test
    fun `never more calls than allowed run at the same time`() {
        val limit = ParallelLimit(10)
        val running = AtomicInteger()
        val highest = AtomicInteger()
        val eleven = CountDownLatch(11)

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            repeat(100) {
                executor.submit {
                    limit.run {
                        highest.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                        if (highest.get() <= 10) eleven.countDown()
                        eleven.await(100, TimeUnit.MILLISECONDS)
                        running.decrementAndGet()
                    }
                }
            }
        }

        assertThat(highest.get()).isEqualTo(10)
    }

    @Timeout(10) // with a lost permit, the second call would wait forever
    @Test
    fun `failing call returns its permit`() {
        val limit = ParallelLimit(1)

        assertThatThrownBy { limit.run { error("call failed") } }.hasMessage("call failed")

        assertThat(limit.run { "next" }).isEqualTo("next")
    }

    @Test
    fun `limit must be positive`() {
        assertThatThrownBy { ParallelLimit(0) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("Limit must be positive: 0")
    }
}
