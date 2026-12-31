package ch.typedef.design.di

import ch.typedef.design.domain.PaymentId
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps payments in memory. For the example and for tests, the content is lost at the end of the process.
 *
 * Internal, so that other modules get it only through the [CompositionRoot].
 *
 * **Threads:** safe, `putIfAbsent` checks and stores in one step.
 */
internal class InMemoryPaymentStore : PaymentStore {
    private val payments = ConcurrentHashMap<PaymentId, Payment>()

    override fun saveIfAbsent(payment: Payment): Payment? = payments.putIfAbsent(payment.id, payment)

    override fun find(id: PaymentId): Payment? = payments[id]
}
