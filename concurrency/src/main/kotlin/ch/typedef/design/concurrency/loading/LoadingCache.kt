package ch.typedef.design.concurrency.loading

import ch.typedef.design.concurrency.parallel.WorkCancelled
import ch.typedef.design.concurrency.parallel.attempt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * For learning, not for production: use Caffeine.
 *
 * Keeps loaded values for a limited time and number, and loads each missing value only once. An entry is the load
 * itself, running or finished. [remove] takes it out of the map, so a late load has no place to store an old value.
 *
 * **Protected state:** the entries and the order of their use, protected by one lock. Loading happens outside the lock.
 *
 * **Threads:** safe if [load] can run for different keys at the same time. Do not request a key from within its own
 * load, it would wait for itself.
 *
 * **Read:** `docs/23-workflows-and-events.md`, section 23.8, and `docs/21-architecture-and-resource-patterns.md`,
 * section 21.9.
 *
 * @param scope in which the loads run. Needs a `SupervisorJob`, otherwise one failed load ends all others
 * @param maxSize highest number of entries. The one that was not used for the longest time leaves first
 * @param validFor how old a value may be, counted from the start of loading
 * @param clock measures the age
 * @param load loads the value
 * @throws IllegalArgumentException when [maxSize] or [validFor] is not positive
 */
class LoadingCache<K : Any, V : Any>(
    private val scope: CoroutineScope,
    private val maxSize: Int,
    private val validFor: Duration,
    private val clock: TimeSource = TimeSource.Monotonic,
    private val load: suspend (K) -> V,
) {
    init {
        require(maxSize > 0) { "Size must be positive: $maxSize" }
        require(validFor.isPositive()) { "Validity must be positive: $validFor" }
    }

    private class Entry<V>(
        val value: Deferred<V>,
        val started: TimeMark,
    )

    private val lock = Any()

    private val entries = // protected by lock
        object : LinkedHashMap<K, Entry<V>>(16, 0.75f, true) { // true: order of access
            override fun removeEldestEntry(eldest: Map.Entry<K, Entry<V>>): Boolean = size > maxSize
        }

    internal val size: Int
        get() = synchronized(lock) { entries.size }

    /**
     * Returns the stored value, or loads it. Running loads are shared even if they take longer than a value is valid.
     * Otherwise a slow source would receive more and more requests.
     *
     * @throws WorkCancelled when the scope has ended, or the load exceeded its own time limit
     */
    suspend fun get(key: K): V {
        val entry = synchronized(lock) { entries[key]?.takeIf(::isUsable) ?: newEntry(key) }
        entry.value.invokeOnCompletion { failure -> if (failure != null) discard(key, entry) }
        return attempt { entry.value.await() }.getOrThrow()
    }

    /** Call after the value has changed at its source. Requests that arrive later receive the new value. */
    fun remove(key: K) {
        synchronized(lock) { entries.remove(key) }
    }

    private fun isUsable(entry: Entry<V>): Boolean =
        !entry.value.isCompleted || entry.started.elapsedNow() < validFor

    private fun newEntry(key: K): Entry<V> {
        val value = scope.async(start = CoroutineStart.LAZY) { load(key) } // starts outside the lock
        return Entry(value, clock.markNow()).also { entries[key] = it }
    }

    /** Removes only this entry, not a newer one with the same key. */
    private fun discard(
        key: K,
        entry: Entry<V>,
    ) {
        synchronized(lock) { entries.remove(key, entry) }
    }
}

/**
 * **Do not use: shows a mistake.** If a value changes while a reader is loading it, the reader stores the old value
 * after it was removed. It then stays in the cache. Size and age are not limited either.
 *
 * **Protected state:** the map itself, but not the sequence of loading and storing.
 *
 * **Threads:** old values, as soon as reading and removing overlap. This already happens on a single thread.
 *
 * **Read:** `docs/23-workflows-and-events.md`, section 23.8.
 */
class UnsafeCache<K : Any, V : Any>(
    private val load: suspend (K) -> V,
) {
    private val values = ConcurrentHashMap<K, V>()

    suspend fun get(key: K): V = values[key] ?: load(key).also { values[key] = it }

    fun remove(key: K) {
        values.remove(key)
    }
}
