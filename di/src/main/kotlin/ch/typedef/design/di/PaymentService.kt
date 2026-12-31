package ch.typedef.design.di

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId
import java.time.Clock
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Constructor injection: the service receives everything it needs and creates nothing itself.
 *
 * **Problem:** a service that calls `Instant.now()` or creates its own storage cannot be tested without waiting or
 * without that storage, and its dependencies are visible only in the code.
 *
 * **Advantages:** the constructor shows all dependencies. A test passes a fixed [clock] and storage in memory, without
 * a mocking framework. The service does not know which implementation it uses.
 *
 * **Disadvantages:** the objects must be put together somewhere, see [CompositionRoot]. A long parameter list is a
 * hint that the class has too many tasks.
 *
 * **Alternatives:** property injection leaves an object that may be incomplete. A service locator hides the
 * dependencies again. Prefer the constructor.
 *
 * **Threads:** safe, the service has no state of its own. [PaymentStore.saveIfAbsent] decides which of two
 * simultaneous submissions wins.
 *
 * **Read:** DI-PPP ch. 4 (patterns), ch. 5 (anti-patterns).
 *
 * @property clock provides time and time zone
 * @property cutoff payments submitted before this time are executed on the same day, from this time on the next day.
 * Calendar days only, weekends and holidays are not considered.
 */
class PaymentService(
    private val store: PaymentStore,
    private val clock: Clock,
    private val cutoff: LocalTime,
) {
    /**
     * Accepts a payment. Submitting the same id again changes nothing.
     *
     * @throws IllegalArgumentException when [amount] is not positive
     */
    fun submit(id: PaymentId, amount: Money): SubmitResult {
        require(amount > Money.zero(amount.currency)) { "Amount must be positive: $amount" }
        val now = LocalDateTime.now(clock)
        val today = now.toLocalDate()
        val payment = Payment(id, amount, if (now.toLocalTime() < cutoff) today else today.plusDays(1))
        return when (val existing = store.saveIfAbsent(payment)) {
            null -> SubmitResult.Accepted(payment)
            else -> SubmitResult.Duplicate(existing)
        }
    }

    /** Returns the payment with this [id], or `null` if there is none. */
    fun find(id: PaymentId): Payment? = store.find(id)
}
