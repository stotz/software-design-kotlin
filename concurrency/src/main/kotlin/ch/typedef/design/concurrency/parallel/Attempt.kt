package ch.typedef.design.concurrency.parallel

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Runs [block] and returns its value or its failure.
 *
 * If the caller itself was cancelled, the cancellation is passed on. A time limit that expires inside [block] is a
 * failure like any other. `runCatching` cannot tell the two apart.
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
        Result.failure(e)
    }
