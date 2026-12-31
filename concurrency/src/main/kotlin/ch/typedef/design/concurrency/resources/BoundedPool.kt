package ch.typedef.design.concurrency.resources

import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentLinkedDeque
import kotlin.time.Duration

/** No resource became free within the time limit. */
class PoolExhausted(limit: Duration) : IllegalStateException("No resource free within $limit")

/**
 * For learning, not for production: use HikariCP for database connections.
 *
 * Lends at most [size] resources at the same time and reuses them. A resource is lent only through [use], so nobody
 * can forget to give it back. After a failure or cancellation its state is unknown, and it is closed.
 *
 * **Protected state:** the number of lent resources (semaphore) and the idle ones (concurrent deque).
 *
 * **Threads:** safe. Do not call [use] from within [use]. If all resources are held by callers that need a second one,
 * nobody continues. The smallest size that avoids this is `callers * (resources per caller - 1) + 1`.
 *
 * **Read:** `docs/21-architecture-and-resource-patterns.md`, section 21.8.
 *
 * @param size highest number of open resources
 * @param open opens a resource. If it fails or is cancelled, it must release itself what it has opened so far
 * @param isUsable checks an idle resource before it is lent. An exception counts as "not usable"
 * @param closeResource closes a resource. A blocking call delays the caller that gives the resource back
 * @param onCloseFailure receives failures of [closeResource], for example for the log. They never replace the result
 *   or the failure of the work. Must not throw
 * @throws IllegalArgumentException when [size] is not positive
 */
class BoundedPool<R : Any>(
    size: Int,
    private val open: suspend () -> R,
    private val isUsable: (R) -> Boolean,
    private val closeResource: (R) -> Unit,
    private val onCloseFailure: (Exception) -> Unit,
) : AutoCloseable {
    init {
        require(size > 0) { "Size must be positive: $size" }
    }

    private val permits = Semaphore(size)
    private val idle = ConcurrentLinkedDeque<R>()

    @Volatile
    private var closed = false

    /**
     * Lends a resource to [block] and takes it back.
     *
     * @param limit longest time to wait for a free resource. Opening and [block] are not limited
     * @throws PoolExhausted when no resource became free in time
     * @throws IllegalStateException when the pool is closed
     * @throws IllegalArgumentException when [limit] is not positive
     */
    suspend fun <T> use(
        limit: Duration,
        block: suspend (R) -> T,
    ): T {
        require(limit.isPositive()) { "Limit must be positive: $limit" }
        checkOpen()
        var permit = false
        try {
            acquireWithin(limit, permits::acquire) { permit = true }
            if (!permit) throw PoolExhausted(limit)
            checkOpen() // may have been closed while waiting
            return lend(takeIdle() ?: open(), block)
        } finally {
            if (permit) permits.release()
        }
    }

    /**
     * Closes the idle resources and rejects new requests. Resources in use are closed when they are given back. Calling
     * it again has no effect.
     */
    override fun close() {
        closed = true
        closeIdle()
    }

    private suspend fun <T> lend(
        resource: R,
        block: suspend (R) -> T,
    ): T {
        var reusable = false
        try {
            return block(resource).also { reusable = true }
        } finally {
            if (reusable) giveBack(resource) else discard(resource)
        }
    }

    private fun giveBack(resource: R) {
        idle.addFirst(resource)
        if (closed) closeIdle() // close() may have run just before the resource was added
    }

    private fun takeIdle(): R? {
        while (true) {
            val resource = idle.pollFirst() ?: return null
            if (usable(resource)) return resource
            discard(resource)
        }
    }

    private fun usable(resource: R): Boolean =
        try {
            isUsable(resource)
        } catch (_: Exception) {
            false
        }

    private fun closeIdle() {
        while (true) discard(idle.pollFirst() ?: return)
    }

    private fun discard(resource: R) {
        try {
            closeResource(resource)
        } catch (e: Exception) {
            onCloseFailure(e)
        }
    }

    private fun checkOpen() = check(!closed) { "Pool is closed" }
}

/**
 * Waits at most [limit] for [acquire] and calls [onAcquired] as soon as it has succeeded.
 *
 * The limit can expire after [acquire] has succeeded but before the waiting has ended. A return value would then be
 * lost, and with it the permit. [onAcquired] is called in this case as well.
 */
internal suspend fun acquireWithin(
    limit: Duration,
    acquire: suspend () -> Unit,
    onAcquired: () -> Unit,
) {
    withTimeoutOrNull(limit) {
        acquire()
        onAcquired()
    }
}
