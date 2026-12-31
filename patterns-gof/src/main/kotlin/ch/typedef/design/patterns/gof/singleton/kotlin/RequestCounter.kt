package ch.typedef.design.patterns.gof.singleton.kotlin

import java.util.concurrent.atomic.AtomicInteger

/**
 * Singleton with `object`: the shortest form.
 *
 * **Advantage:** the JVM guarantees that it is created once, on first access.
 *
 * **Disadvantages:** global state. All callers share the count, also all tests in the same JVM. The constructor cannot
 * have parameters. If the initializer fails, every later access fails as well.
 *
 * **Right for** objects without state, such as constants and pure functions. This counter is the counterexample that
 * shows what `object` does not protect.
 *
 * **Threads:** `object` protects only the creation, not the content. Without [AtomicInteger], counts would be lost.
 *
 * **Read:** GoF Singleton, p. 127, and `docs/17-kotlin-solutions.md`, section 17.20.
 */
object RequestCounter {
    private val count = AtomicInteger()

    /** Counts one request and returns the new number. Each number is returned once, until the counter overflows. */
    fun next(): Int = count.incrementAndGet()
}
