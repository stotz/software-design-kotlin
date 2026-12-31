package ch.typedef.design.patterns.gof.singleton.classic

/**
 * Singleton, classic form: the instance is created on first access, without protection.
 *
 * **Do not use this class.** It shows the mistake. The function [create] stands for the private constructor of the
 * classic form, so that a test can control the creation.
 *
 * **Problem:** some things should exist only once, for example a connection pool.
 *
 * **Advantage:** nothing is created if nobody asks.
 *
 * **Disadvantages:** with several threads, more than one instance can be created. If the class also offers global
 * access, its users have a hidden dependency, and tests affect each other.
 *
 * **Better alternative:** create one instance in the composition root and pass it in, as in the module `di`. This is
 * eager, needs no lock, and each test has its own instance. If lazy creation is really needed, use
 * [ch.typedef.design.patterns.gof.singleton.kotlin.LazyHolder].
 *
 * **The classic form is right** only if a single thread uses it.
 *
 * **Threads:** not safe. Two threads can pass the check together and create two instances. In addition, a thread can
 * see the reference before the fields of the object are written, because the field is not volatile.
 *
 * **Read:** GoF Singleton, p. 127. Several threads are not covered there, see `docs/17-kotlin-solutions.md`,
 * section 17.20.
 */
class UnprotectedHolder<T : Any>(private val create: () -> T) {
    private var instance: T? = null

    /** Returns the instance and creates it on first access. */
    fun get(): T = instance ?: create().also { instance = it }
}
