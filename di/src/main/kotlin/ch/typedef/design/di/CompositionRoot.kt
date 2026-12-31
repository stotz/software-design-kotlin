package ch.typedef.design.di

import java.time.Clock
import java.time.LocalTime
import java.time.ZoneId

/**
 * The only place that creates services and adapters and connects them. Called once at startup.
 *
 * This is also the better singleton: each property is one instance for the whole application, but nobody reaches it
 * globally. Tests build their own root.
 *
 * **Advantages:** plain code, checked by the compiler. No container, no annotations. The whole object graph can be read
 * in one place.
 *
 * **Disadvantages:** grows with the application. Split it by module before you consider a container.
 *
 * **Threads:** everything is created eagerly, before other threads start. No lock is needed.
 *
 * **Read:** DI-PPP ch. 4 (composition root), ch. 12 (without a container).
 *
 * @param cutoff see [PaymentService]
 * @param clock replaced in tests by a fixed clock
 */
class CompositionRoot(
    cutoff: LocalTime = LocalTime.of(15, 0),
    clock: Clock = Clock.system(ZoneId.of("Europe/Zurich")),
) {
    private val store: PaymentStore = InMemoryPaymentStore()

    val paymentService: PaymentService = PaymentService(store, clock, cutoff)
}
