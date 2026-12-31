package ch.typedef.design.di

import ch.typedef.design.domain.PaymentId

/**
 * Port to the storage of payments. The service defines what it needs, an adapter implements it.
 *
 * **Threads:** implementations must be safe for use by several threads.
 */
interface PaymentStore {
    /**
     * Stores [payment] if its id is new. Check and storing are one atomic step, otherwise two threads could both
     * find the id free.
     *
     * @return the payment that already exists with this id, or `null` if [payment] was stored
     */
    fun saveIfAbsent(payment: Payment): Payment?

    /** Returns the payment with this [id], or `null` if there is none. */
    fun find(id: PaymentId): Payment?
}
