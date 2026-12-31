package ch.typedef.design.patterns.gof.singleton.kotlin

/**
 * Lazy creation with `by lazy`: the first choice if an instance is expensive and often not needed.
 *
 * In real code, the one line with `by lazy` is enough. This class only makes it comparable with the other solutions.
 *
 * **Advantages:** one word instead of the lock. If [create] fails, the next access tries again.
 *
 * **Disadvantages:** errors appear at the first request instead of at startup. The value cannot be reset.
 *
 * **Threads:** safe. The first thread creates the instance, the others wait. They wait without a time limit, so
 * [create] must not take long. If it must suspend, see `docs/17-kotlin-solutions.md`, section 17.6.
 */
class LazyHolder<T : Any>(create: () -> T) {
    private val instance: T by lazy(create)

    /** Returns the instance and creates it on first access. An exception of the creation is passed on. */
    fun get(): T = instance
}
