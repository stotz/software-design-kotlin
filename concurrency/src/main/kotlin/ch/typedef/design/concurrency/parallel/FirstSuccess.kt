package ch.typedef.design.concurrency.parallel

import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select

/**
 * Asks all [sources] at the same time and returns the first successful answer. The others are cancelled.
 *
 * Only for reading. A payment that is cancelled here may have been executed already. The load on the sources is
 * multiplied. A source that blocks its thread cannot be cancelled, and the call waits for it.
 *
 * **Protected state:** none. The list of failures belongs to one coroutine.
 *
 * **Threads:** safe if the sources can run at the same time.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.24.
 *
 * @throws IllegalArgumentException when there is no source
 * @throws Throwable the first failure if all sources fail, with the others as suppressed exceptions. With assertions
 *   enabled, coroutines throw a copy for a better stack trace. Its cause is the original with the suppressed exceptions
 */
suspend fun <T> firstSuccess(vararg sources: suspend () -> T): T =
    coroutineScope {
        require(sources.isNotEmpty()) { "At least one source is needed" }
        val results = Channel<Result<T>>(sources.size)
        for (source in sources) launch { results.send(attempt(source)) }

        val failures = mutableListOf<Throwable>()
        repeat(sources.size) {
            results
                .receive()
                .onSuccess { value ->
                    coroutineContext.cancelChildren()
                    return@coroutineScope value
                }.onFailure { failures += it }
        }
        val first = failures.first()
        // an exception must not suppress itself, and two sources can throw the same object
        failures.filter { it !== first }.forEach(first::addSuppressed)
        throw first
    }

/**
 * **Do not use: shows a mistake.** `select` returns the first answer, but nobody cancels the slower source. The scope
 * waits for it, so the answer takes as long as the slowest source. A quick failure also wins against a good answer.
 *
 * **Protected state:** none.
 *
 * **Threads:** same as [firstSuccess].
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.24.
 */
suspend fun <T> unsafeFirst(
    one: suspend () -> T,
    other: suspend () -> T,
): T =
    coroutineScope {
        val first = async { one() }
        val second = async { other() }
        select {
            first.onAwait { it }
            second.onAwait { it }
        }
    }
