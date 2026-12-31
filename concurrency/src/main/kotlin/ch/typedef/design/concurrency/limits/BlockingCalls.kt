package ch.typedef.design.concurrency.limits

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

/**
 * Runs a blocking [call] and interrupts it at the [limit].
 *
 * Works only if the call reacts to interrupts. Many drivers do not. Set their own time limit as well, for example the
 * query timeout of JDBC.
 *
 * **Protected state:** none.
 *
 * **Threads:** safe. The call runs in `Dispatchers.IO` and occupies one of its threads.
 *
 * **Read:** `docs/19-threads-and-coroutines.md`, section 19.2.
 *
 * @return the result, or `null` if there was none in time. The call may have had an effect nevertheless.
 */
suspend fun <T : Any> callWithin(limit: Duration, call: () -> T): T? =
    withTimeoutOrNull(limit) { runInterruptible(Dispatchers.IO) { call() } }

/**
 * **Do not use this function.** It shows the mistake: the time limit is ignored until [call] returns by itself.
 *
 * Cancellation is cooperative, and a blocking call does not cooperate. The caller waits for the whole duration and then
 * receives `null`, although the call has finished.
 *
 * **Protected state:** none.
 *
 * **Threads:** safe, but it occupies a thread of `Dispatchers.IO` for the whole duration.
 *
 * **Solution:** [callWithin].
 */
suspend fun <T : Any> unsafeCallWithin(limit: Duration, call: () -> T): T? =
    withTimeoutOrNull(limit) { withContext(Dispatchers.IO) { call() } }
