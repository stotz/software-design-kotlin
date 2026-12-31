package ch.typedef.design.concurrency

import ch.typedef.design.domain.Money
import java.util.Currency
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Short form for synthetic amounts in tests. */
internal fun chf(amount: String): Money = Money.of(amount, Currency.getInstance("CHF"))

/** Short form for synthetic amounts in tests. */
internal fun eur(amount: String): Money = Money.of(amount, Currency.getInstance("EUR"))

/** Runs [action] in [threads] threads that start together. Fails after ten seconds instead of waiting forever. */
internal fun <T> inParallel(threads: Int, action: (index: Int) -> T): List<T> {
    val start = CyclicBarrier(threads)
    val pool = Executors.newFixedThreadPool(threads, Thread.ofPlatform().daemon().factory())
    try {
        val results = List(threads) { index ->
            pool.submit<T> {
                start.awaitAll()
                action(index)
            }
        }
        return results.map { it.get(10, TimeUnit.SECONDS) }
    } finally {
        pool.shutdownNow()
    }
}

/** Waits until all parties have arrived, but not forever. */
internal fun CyclicBarrier.awaitAll() {
    await(10, TimeUnit.SECONDS)
}

/** Waits until [condition] holds. Fails after ten seconds. */
internal fun waitUntil(condition: () -> Boolean) {
    val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
    while (!condition()) {
        check(System.nanoTime() < end) { "Condition did not become true" }
        Thread.sleep(5)
    }
}
