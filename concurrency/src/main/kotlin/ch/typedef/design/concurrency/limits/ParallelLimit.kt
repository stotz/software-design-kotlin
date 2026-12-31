package ch.typedef.design.concurrency.limits

import java.util.concurrent.Semaphore

/**
 * Limits how many calls run at the same time (bulkhead).
 *
 * Virtual threads are cheap, the system behind them is not. Without a limit, 10,000 virtual threads send 10,000
 * requests at once. If a connection pool sets the limit already, this class is unnecessary.
 *
 * **Protected state:** none of its own, it only counts.
 *
 * **Threads:** safe. Callers wait without a time limit until a permit is free, and can be interrupted while waiting. Do
 * not call [run] from within [run]: if all permits are held by callers that need a second one, nobody continues.
 *
 * **Read:** `docs/19-threads-and-coroutines.md`, section 19.2 | ReleaseIt ch. 5, Bulkheads.
 *
 * @param max highest number of simultaneous calls
 * @throws IllegalArgumentException when [max] is not positive
 */
class ParallelLimit(max: Int) {
    init {
        require(max > 0) { "Limit must be positive: $max" }
    }

    private val permits = Semaphore(max)

    /** Runs [call] as soon as a permit is free. The permit is returned after an exception too. */
    fun <T> run(call: () -> T): T {
        permits.acquire()
        try {
            return call()
        } finally {
            permits.release()
        }
    }
}
