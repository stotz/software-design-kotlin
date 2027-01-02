package ch.typedef.design.concurrency.parallel

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.launch

/**
 * Transforms the items with several workers (fan-out) and returns the results as one stream (fan-in).
 *
 * Results arrive in the order of completion. The first failure cancels the rest and reaches the collector. If the
 * collector stops early, source and workers are cancelled. A slow collector slows down the source, apart from limited
 * buffers.
 *
 * **Protected state:** none. The channels hand over each item to exactly one worker.
 *
 * **Threads:** safe if [transform] is. It is called by several workers at the same time.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.23.
 *
 * @param workers highest number of items processed at the same time
 * @throws IllegalArgumentException when [workers] is not positive
 * @throws WorkCancelled while collecting, when [transform] exceeds its own time limit
 */
fun <T, R> Flow<T>.mapParallel(
    workers: Int,
    transform: suspend (T) -> R,
): Flow<R> {
    require(workers > 0) { "At least one worker is needed: $workers" }
    val source = this
    return channelFlow {
        val work = source.produceIn(this) // closes when the source ends
        repeat(workers) {
            launch { for (item in work) send(attempt { transform(item) }.getOrThrow()) }
        }
    } // closes when all workers have finished
}

/**
 * **Do not use: shows a mistake.** Nobody closes the channel with the results. After the last result the call waits
 * for another one forever.
 *
 * **Protected state:** none.
 *
 * **Threads:** same as [mapParallel].
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.23.
 */
suspend fun <T, R> unsafeMapParallel(
    items: List<T>,
    workers: Int,
    transform: suspend (T) -> R,
    onResult: (R) -> Unit,
): Unit =
    coroutineScope {
        val work = Channel<T>()
        val results = Channel<R>()
        launch {
            for (item in items) work.send(item)
            work.close()
        }
        repeat(workers) {
            launch { for (item in work) results.send(transform(item)) }
        }
        for (result in results) onResult(result)
    }
