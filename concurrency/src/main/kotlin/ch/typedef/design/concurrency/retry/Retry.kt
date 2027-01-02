package ch.typedef.design.concurrency.retry

import ch.typedef.design.concurrency.parallel.WorkCancelled
import ch.typedef.design.concurrency.parallel.attempt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Number of attempts and time between them. The delay doubles after each attempt.
 *
 * **Protected state:** none, immutable.
 *
 * **Threads:** can be shared freely.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.9.
 *
 * @property maxAttempts all attempts, including the first one
 * @property initialDelay delay before the second attempt
 * @property maxDelay the delay does not grow beyond this value
 * @property longestWait if the service asks for a longer waiting time than this, there is no further attempt
 * @throws IllegalArgumentException when a value is not positive or [maxDelay] is smaller than [initialDelay]
 */
class RetryPolicy(
    val maxAttempts: Int = 4,
    val initialDelay: Duration = 200.milliseconds,
    val maxDelay: Duration = 5.seconds,
    val longestWait: Duration = 60.seconds,
) {
    init {
        require(maxAttempts >= 1) { "At least one attempt is needed: $maxAttempts" }
        require(initialDelay.isPositive()) { "Initial delay must be positive: $initialDelay" }
        require(maxDelay >= initialDelay) { "Highest delay $maxDelay is smaller than the initial one $initialDelay" }
        require(longestWait.isPositive()) { "Longest wait must be positive: $longestWait" }
    }
}

/** What to do after a failure. */
sealed interface Verdict {
    /** Permanent failure, for example invalid data. Another attempt would fail as well. */
    data object GiveUp : Verdict

    /**
     * Temporary failure, for example an interrupted connection.
     *
     * @property notBefore waiting time requested by the service, for example from `Retry-After`. Zero if there is none
     * @throws IllegalArgumentException when [notBefore] is negative
     */
    data class Again(
        val notBefore: Duration = Duration.ZERO,
    ) : Verdict {
        init {
            require(!notBefore.isNegative()) { "Waiting time must not be negative: $notBefore" }
        }
    }
}

/**
 * Calls [block] until it succeeds, [judge] gives up, or the attempts are used up. The last failure reaches the caller.
 *
 * Only for calls that may be executed twice. After a time limit nobody knows whether the first one took effect. Retry
 * at one level only, nested retries multiply. The total time is not limited, use `withTimeout` around the call.
 *
 * **Protected state:** none.
 *
 * **Threads:** safe, runs in the coroutine of the caller. If the caller is cancelled, there is no further attempt.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.9.
 *
 * @param judge decides after each failure. A time limit inside [block] arrives as [WorkCancelled]
 * @param onRetry receives number and failure of the attempt and the time until the next one, for example for the log
 * @param random source of the jitter, which spreads the attempts of many callers
 * @throws WorkCancelled when the last attempt exceeded its own time limit
 */
suspend fun <T> retrying(
    policy: RetryPolicy,
    judge: (Exception) -> Verdict,
    onRetry: (attempt: Int, failure: Exception, wait: Duration) -> Unit = { _, _, _ -> },
    random: Random = Random,
    block: suspend () -> T,
): T {
    var backoff = policy.initialDelay
    for (number in 1..<policy.maxAttempts) {
        val result = attempt(block)
        val failure = result.exceptionOrNull() as? Exception ?: return result.getOrThrow()
        val verdict = judge(failure)
        if (verdict !is Verdict.Again || verdict.notBefore > policy.longestWait) throw failure

        val wait = verdict.notBefore + backoff * random.nextDouble(LOWEST_SHARE, 1.0)
        onRetry(number, failure, wait)
        delay(wait)
        backoff = minOf(backoff * 2, policy.maxDelay)
    }
    return attempt(block).getOrThrow()
}

/** The delay is between this share and the full value. */
private const val LOWEST_SHARE = 0.5

/**
 * **Do not use: shows a mistake.** Passes on every cancellation, as rules for coroutines often recommend. A time limit
 * inside [block] is one as well. It ends the attempts at once, and a surrounding `launch` ends without a message.
 *
 * **Protected state:** none.
 *
 * **Threads:** same as [retrying].
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.9.
 */
suspend fun <T> unsafeRetrying(
    maxAttempts: Int,
    wait: Duration,
    block: suspend () -> T,
): T {
    repeat(maxAttempts - 1) {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            delay(wait)
        }
    }
    return block()
}
