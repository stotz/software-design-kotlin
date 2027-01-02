package ch.typedef.design.concurrency.parallel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Work has ended by a cancellation that did not come from the caller, for example by its own time limit.
 *
 * A normal exception on purpose. Coroutines treat every [CancellationException] as a regular end: a worker that throws
 * one disappears without a message, and its item is missing in the result.
 */
class WorkCancelled(cause: CancellationException) : RuntimeException("Work was cancelled: ${cause.message}", cause)

/**
 * Runs [block] and returns its value or its failure.
 *
 * If the caller itself was cancelled, the cancellation is passed on. A time limit that expires inside [block] is a
 * failure like any other and is returned as [WorkCancelled]. `runCatching` cannot tell the two apart.
 *
 * **Protected state:** none.
 *
 * **Threads:** safe, runs in the coroutine of the caller.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, sections 17.7 and 17.22.
 */
internal suspend fun <T> attempt(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        Result.failure(if (e is CancellationException) WorkCancelled(e) else e)
    }
