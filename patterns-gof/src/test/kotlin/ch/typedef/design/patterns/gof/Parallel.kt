package ch.typedef.design.patterns.gof

import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Runs [action] in [threads] threads that start together. Fails after ten seconds instead of waiting forever. */
internal fun <T> inParallel(threads: Int, action: () -> T): List<T> {
    val start = CyclicBarrier(threads)
    val pool = Executors.newFixedThreadPool(threads)
    try {
        val results = List(threads) {
            pool.submit<T> {
                start.await(10, TimeUnit.SECONDS)
                action()
            }
        }
        return results.map { it.get(10, TimeUnit.SECONDS) }
    } finally {
        pool.shutdownNow()
    }
}
