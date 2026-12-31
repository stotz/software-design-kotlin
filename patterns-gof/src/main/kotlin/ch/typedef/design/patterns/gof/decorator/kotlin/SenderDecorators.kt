package ch.typedef.design.patterns.gof.decorator.kotlin

import ch.typedef.design.domain.Money
import ch.typedef.design.patterns.gof.decorator.Payment
import ch.typedef.design.patterns.gof.decorator.PaymentSender
import ch.typedef.design.patterns.gof.decorator.SendResult

/**
 * Decorator, Kotlin form: `by` generates the forwarding for all members that are not overridden.
 *
 * **Advantage over [ch.typedef.design.patterns.gof.decorator.classic.LimitedSender]:** only the changed members are
 * written, which pays off for large interfaces.
 *
 * **Disadvantage:** `by` forwards every other member to [inner], also those with a default implementation. Without
 * the override of [sendAll], a batch would run inside [inner] and skip the limit. A new member of the interface is
 * forwarded silently, so every decorator has to be checked again.
 *
 * **Use the classic form instead** for security checks.
 *
 * **Threads:** no state of its own, so it is as safe as [inner].
 *
 * **Read:** GoF Decorator, p. 175, and delegation in GoF 1.6.
 *
 * @property limit highest amount that is still sent
 */
class LimitedSender(private val inner: PaymentSender, private val limit: Money) : PaymentSender by inner {
    /**
     * Sends [payment] if its amount is not above the limit.
     *
     * @throws IllegalArgumentException when the currency differs from the currency of the limit. Nothing is sent.
     */
    override fun send(payment: Payment): SendResult =
        if (payment.amount > limit) SendResult.Rejected("limit exceeded") else inner.send(payment)

    // Necessary: "by" would forward the batch to inner and skip the check
    override fun sendAll(payments: List<Payment>): List<SendResult> = payments.map { send(it) }
}

/**
 * Writes one line per payment with its id and result to [log]. Exceptions of [inner] are passed on without a line.
 *
 * **Threads:** as safe as [inner] and [log].
 */
class LoggingSender(
    private val inner: PaymentSender,
    private val log: (String) -> Unit,
) : PaymentSender by inner {
    override fun send(payment: Payment): SendResult =
        inner.send(payment).also { log("${payment.id}: $it") }

    // Necessary: "by" would forward the batch to inner and write no line
    override fun sendAll(payments: List<Payment>): List<SendResult> = payments.map { send(it) }
}
