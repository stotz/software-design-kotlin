package ch.typedef.design.concurrency.loading

import ch.typedef.design.concurrency.parallel.WorkCancelled
import ch.typedef.design.concurrency.parallel.attempt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import java.util.concurrent.ConcurrentHashMap

/**
 * Merges simultaneous requests for the same key into one load. Keeps nothing afterwards, neither values nor failures.
 *
 * A load continues when a caller is cancelled, because others may be waiting for it.
 *
 * **Protected state:** the running loads, in a `ConcurrentHashMap`. Looking up and starting is one atomic step.
 *
 * **Threads:** safe if [load] can run for different keys at the same time. Do not request a key from within its own
 * load, it would wait for itself.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.6.
 *
 * @param scope in which the loads run. Needs a `SupervisorJob`, otherwise one failed load ends all others
 * @param load loads the value
 */
class SingleFlight<K : Any, V>(
    private val scope: CoroutineScope,
    private val load: suspend (K) -> V,
) {
    private val running = ConcurrentHashMap<K, Deferred<V>>()

    internal val runningLoads: Int
        get() = running.size

    /**
     * Returns the value for [key], from a load that is already running if there is one.
     *
     * @throws WorkCancelled when the scope has ended, or the load exceeded its own time limit
     */
    suspend fun get(key: K): V {
        val call = running.computeIfAbsent(key) { scope.async(start = CoroutineStart.LAZY) { load(key) } }
        call.invokeOnCompletion { running.remove(key, call) } // also runs if the scope has already ended
        return attempt { call.await() }.getOrThrow()
    }

    /** Call after the value has changed at its source. The next request loads again and does not join an older load. */
    fun forget(key: K) {
        running.remove(key)
    }
}

/**
 * **Do not use: shows a mistake.** Looking up and storing are two steps. All requests that arrive while the first one
 * is loading find nothing and load as well. In addition, values are never removed.
 *
 * **Protected state:** the map itself, but not the sequence of looking up and storing.
 *
 * **Threads:** no error, but unnecessary loads. This already happens with coroutines on a single thread.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.6.
 */
class UnsafeSingleFlight<K : Any, V : Any>(
    private val load: suspend (K) -> V,
) {
    private val values = ConcurrentHashMap<K, V>()

    suspend fun get(key: K): V = values.getOrPut(key) { load(key) }
}
