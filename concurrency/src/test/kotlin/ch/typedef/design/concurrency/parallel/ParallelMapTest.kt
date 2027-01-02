package ch.typedef.design.concurrency.parallel

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ParallelMapTest {

    @Test
    fun `every item is transformed once`() = runTest {
        val results = (1..100).asFlow().mapParallel(10) { delay(10); it * 2 }.toList()

        assertThat(results).containsExactlyInAnyOrderElementsOf((2..200 step 2).toList())
    }

    // 100 items x 10 ms / 10 workers
    @Test
    fun `workers share the time`() = runTest {
        (1..100).asFlow().mapParallel(10) { delay(10) }.toList()

        assertThat(currentTime).isEqualTo(100)
    }

    @Test
    fun `never more items than workers at the same time`() = runTest {
        var running = 0
        var highest = 0

        (1..100).asFlow().mapParallel(10) {
            highest = maxOf(highest, ++running)
            delay(10)
            running--
        }.toList()

        assertThat(highest).isEqualTo(10)
    }

    // with the cancellation passed on, the worker ended silently and item 5 was missing
    @Test
    fun `time limit of one item reaches the collector`() = runTest {
        assertFailsWith<WorkCancelled> {
            (1..10).asFlow()
                .mapParallel(3) { if (it == 5) withTimeout(1.seconds) { awaitCancellation() } else it }
                .toList()
        }
    }

    @Test
    fun `failure of one item reaches the collector`() = runTest {
        val failure =
            assertFailsWith<IOException> {
                (1..10).asFlow().mapParallel(3) { if (it == 5) throw IOException("item 5") else it }.toList()
            }

        assertThat(failure).hasMessage("item 5")
    }

    @Test
    fun `failure of one item cancels the others`() = runTest {
        var cancelled = 0

        assertFailsWith<IOException> {
            (1..3).asFlow().mapParallel(3) {
                if (it == 3) throw IOException()
                try { awaitCancellation() } finally { cancelled++ }
            }.toList()
        }

        assertThat(cancelled).isEqualTo(2)
    }

    @Test
    fun `collector that stops early ends an endless source`() = runTest {
        var ended = false
        val source =
            flow {
                try {
                    while (true) emit(1)
                } finally {
                    ended = true
                }
            }

        source.mapParallel(3) { it }.take(3).toList()

        assertThat(ended).isTrue()
    }

    @Test
    fun `empty source gives an empty result`() = runTest {
        assertThat(emptyFlow<Int>().mapParallel(3) { it }.toList()).isEmpty()
    }

    @ParameterizedTest
    @ValueSource(ints = [0, -1])
    fun `at least one worker is needed`(workers: Int) {
        assertFailsWith<IllegalArgumentException> { emptyFlow<Int>().mapParallel(workers) { it } }
    }

    @Test
    fun `unsafe version delivers all results but does not end`() = runTest {
        val results = mutableListOf<Int>()

        val ended =
            withTimeoutOrNull(60.seconds) { unsafeMapParallel(listOf(1, 2, 3), 2, { it * 2 }, { results += it }) }

        assertThat(ended).isNull()
        assertThat(results).containsExactlyInAnyOrder(2, 4, 6)
    }
}
