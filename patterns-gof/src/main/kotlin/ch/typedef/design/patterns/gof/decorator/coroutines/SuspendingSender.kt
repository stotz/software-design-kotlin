package ch.typedef.design.patterns.gof.decorator.coroutines

import ch.typedef.design.patterns.gof.decorator.Payment
import ch.typedef.design.patterns.gof.decorator.SendResult
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

/**
 * Sends a payment over the network and suspends while it waits for the answer.
 *
 * With only one operation, a decorator is an extension function, see [withTimeLimit]. Several decorators are read in
 * the order in which they are applied: `sender.withTimeLimit(...).withRetry(...)`.
 */
fun interface SuspendingSender {
    /** Sends one payment. */
    suspend fun send(payment: Payment): SendResult
}

/**
 * Decorator with coroutines: waits at most [limit] for an answer.
 *
 * **Advantage over the classic form:** the time limit really cancels the waiting call. A classic decorator would need
 * a second thread, and the blocked call would continue to run.
 *
 * **Disadvantage:** cancellation is cooperative. If the inner sender blocks the thread instead of suspending, the
 * limit has no effect until the blocking call returns.
 *
 * After the limit, the result is [SendResult.Unknown] and not [SendResult.Rejected]: the payment may have been
 * executed, only the answer is missing. If the caller itself is cancelled, the cancellation is passed on and there is
 * no result.
 *
 * **Threads:** no state of its own, can be called from several coroutines at the same time.
 *
 * **Read:** GoF Decorator, p. 175. For the unknown result see `docs/17-kotlin-solutions.md`, section 17.12.
 */
fun SuspendingSender.withTimeLimit(limit: Duration): SuspendingSender = SuspendingSender { payment ->
    withTimeoutOrNull(limit) { send(payment) } ?: SendResult.Unknown
}
