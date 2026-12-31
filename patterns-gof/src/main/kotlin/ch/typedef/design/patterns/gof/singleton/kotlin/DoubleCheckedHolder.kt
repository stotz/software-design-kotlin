package ch.typedef.design.patterns.gof.singleton.kotlin

/**
 * Double-checked locking: the first check avoids the lock, the second one prevents a double creation.
 *
 * **Advantage over [LazyHolder]:** the instance can be reset, for example after a configuration change.
 *
 * **Disadvantages:** easy to get wrong, and tests hardly find the error. Without `@Volatile`, another thread can see
 * the reference before the fields of the object are written.
 *
 * **Use `by lazy` instead** unless [reset] is needed.
 *
 * **Threads:** safe. At most one creation runs at a time. The others wait without a time limit. After [reset], callers
 * that already have the old instance keep using it.
 *
 * **Read:** POSA2 ch. 4, Double-Checked Locking Optimization, and `docs/17-kotlin-solutions.md`, section 17.20.
 */
class DoubleCheckedHolder<T : Any>(private val create: () -> T) {
    private val lock = Any()

    @Volatile
    private var instance: T? = null

    /** Returns the instance and creates it on first access. An exception of the creation is passed on. */
    fun get(): T = instance ?: synchronized(lock) {
        instance ?: create().also { instance = it }
    }

    /** Forgets the instance. The next [get] creates a new one. */
    fun reset() {
        synchronized(lock) { instance = null }
    }
}
