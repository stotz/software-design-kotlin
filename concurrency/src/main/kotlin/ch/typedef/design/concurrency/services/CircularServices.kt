package ch.typedef.design.concurrency.services

import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.time.Duration

/**
 * Two services that call each other in a circle: payments asks rates, and rates asks payments for the fee.
 *
 * Shows a distributed deadlock. The services are represented by two thread pools in one process. If all threads of
 * payments wait for rates, nobody is left to answer the question of rates.
 *
 * **Protected state:** none. The scarce resource is the threads.
 *
 * **Threads:** can be called from several threads. Without a time limit, [pay] can block forever, and with it all later
 * callers. With a limit, the circle still arises, but it is broken.
 *
 * **Better solution:** no circle. Payments sends the fee along with its request.
 *
 * **Read:** `docs/19-threads-and-coroutines.md`, section 19.7 | ReleaseIt ch. 5, Timeouts.
 *
 * @param threads threads per service
 * @param limit time the client waits. The inner calls get half and a quarter of it, so that they give up before their
 * caller does. `null` means no limit, which is the mistake.
 * @property onAccepted is called by each request that occupies a thread of payments, so that a test can force the
 * overlap
 */
class CircularServices(
    threads: Int,
    limit: Duration?,
    private val onAccepted: () -> Unit = {},
) : AutoCloseable {
    private val payments = Service("payments", threads)
    private val rates = Service("rates", threads)

    private val clientLimit = limit
    private val paymentsLimit = limit?.div(2)
    private val ratesLimit = limit?.div(4)

    /** Returns the confirmation, or `null` if the result is unknown because an answer was missing. */
    fun pay(): String? = payments.call(clientLimit) {
        onAccepted()
        val fee = rates.call(paymentsLimit) {
            payments.call(ratesLimit) { "fee 1.00" }
        }
        fee?.let { "paid, $it" }
    }

    /** A simple request without a circle. Shows whether payments still answers. `null` means no answer in time. */
    fun ping(limit: Duration): String? = payments.call(limit) { "ok" }

    /** Interrupts all running requests. Their callers receive an exception. */
    override fun close() {
        payments.close()
        rates.close()
    }
}

/** A service with a fixed number of daemon threads. Requests beyond that wait in an unlimited queue. */
private class Service(name: String, threads: Int) : AutoCloseable {
    private val pool = Executors.newFixedThreadPool(threads, Thread.ofPlatform().daemon().name(name, 1).factory())

    /** Runs [work] in this service and waits for the answer. `null` means unknown, either here or further inside. */
    fun <T : Any> call(limit: Duration?, work: () -> T?): T? {
        val answer: Future<T?> = pool.submit<T?> { work() }
        if (limit == null) return answer.get()
        return try {
            answer.get(limit.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            answer.cancel(true) // otherwise the thread stays occupied, or the queue keeps work nobody waits for
            null
        }
    }

    override fun close() {
        pool.shutdownNow()
    }
}
