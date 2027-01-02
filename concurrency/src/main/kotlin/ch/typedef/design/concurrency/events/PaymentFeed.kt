package ch.typedef.design.concurrency.events

import ch.typedef.design.domain.PaymentId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

/** Receives messages from a [PaymentFeed], one after the other. */
interface PaymentListener {
    fun onExecuted(id: PaymentId)

    /** The feed has failed. Nothing follows. */
    fun onFailure(failure: Exception)

    /** The feed has ended regularly. Nothing follows. */
    fun onEnd()
}

/** Interface with callbacks, as many libraries offer it. It may call the listener during [register] already. */
interface PaymentFeed {
    fun register(listener: PaymentListener)

    fun unregister(listener: PaymentListener)
}

/**
 * The messages of [feed] as a stream. Each collector registers its own listener and removes it at the end.
 *
 * Nothing is lost while the collector is active. If it is slower than the feed, the thread of the callback waits. If
 * that thread must not wait, a persistent queue is needed. An unlimited buffer only moves the problem into memory.
 *
 * **Protected state:** none. The channel between callback and collector is thread-safe.
 *
 * **Threads:** registration runs on [dispatcher], the collector keeps its own thread. The two must not share a single
 * thread: the callback would wait for a collector that cannot run.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.8.
 *
 * @param dispatcher for the registration, which may block
 */
fun paymentEvents(
    feed: PaymentFeed,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
): Flow<PaymentId> =
    callbackFlow {
        val listener =
            object : PaymentListener {
                override fun onExecuted(id: PaymentId) {
                    trySendBlocking(id) // fails only if the collector has left, then nobody needs the value
                }

                override fun onFailure(failure: Exception) {
                    close(failure)
                }

                override fun onEnd() {
                    close()
                }
            }
        feed.register(listener)
        awaitClose { feed.unregister(listener) }
    }.flowOn(dispatcher)

/**
 * **Do not use: shows a mistake.** `trySend` does not wait. As soon as the buffer is full, messages disappear, and the
 * result that says so is ignored.
 *
 * **Protected state:** none.
 *
 * **Threads:** same as [paymentEvents].
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.8.
 */
fun unsafePaymentEvents(
    feed: PaymentFeed,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
): Flow<PaymentId> =
    callbackFlow {
        val listener =
            object : PaymentListener {
                override fun onExecuted(id: PaymentId) {
                    trySend(id)
                }

                override fun onFailure(failure: Exception) {
                    close(failure)
                }

                override fun onEnd() {
                    close()
                }
            }
        feed.register(listener)
        awaitClose { feed.unregister(listener) }
    }.flowOn(dispatcher)
