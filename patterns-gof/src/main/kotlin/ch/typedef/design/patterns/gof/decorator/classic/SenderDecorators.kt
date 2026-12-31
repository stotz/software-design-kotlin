package ch.typedef.design.patterns.gof.decorator.classic

import ch.typedef.design.domain.Money
import ch.typedef.design.patterns.gof.decorator.Payment
import ch.typedef.design.patterns.gof.decorator.PaymentSender
import ch.typedef.design.patterns.gof.decorator.SendResult

/**
 * Decorator, classic form: an object with the same interface that adds one responsibility and forwards the rest.
 *
 * **Problem:** limit check and logging are needed around different senders and in different combinations. With
 * inheritance, every combination would be a class.
 *
 * **Advantages:** each responsibility stands alone and is tested alone. The composition root decides on the
 * combination and the order.
 *
 * **Disadvantages:** the order matters: logging outside the limit check sees rejections, logging inside does not.
 * A decorated object is not identical to the original. Many small objects make debugging harder.
 *
 * **Better alternative:** `by` saves the forwarding if the interface is large, see
 * [ch.typedef.design.patterns.gof.decorator.kotlin.LimitedSender]. Around a remote call, use a suspending
 * decorator, see [ch.typedef.design.patterns.gof.decorator.coroutines.withTimeLimit].
 *
 * **The classic form is right** for security checks: a new abstract member of the interface does not compile until
 * someone has decided whether it needs the check.
 *
 * `sendAll` is deliberately not overridden. The inherited implementation calls [send] of this decorator, so the
 * check applies to every payment. The price is that a faster batch function of [inner] is not used.
 *
 * **Threads:** no state of its own, so it is as safe as [inner]. A decorator that sums up amounts, for example for
 * a daily limit, needs protection.
 *
 * **Read:** GoF Decorator, p. 175.
 *
 * @property limit highest amount that is still sent
 */
class LimitedSender(private val inner: PaymentSender, private val limit: Money) : PaymentSender {
    /**
     * Sends [payment] if its amount is not above the limit.
     *
     * @throws IllegalArgumentException when the currency differs from the currency of the limit. Nothing is sent.
     */
    override fun send(payment: Payment): SendResult =
        if (payment.amount > limit) SendResult.Rejected("limit exceeded") else inner.send(payment)
}

/**
 * Writes one line per payment with its id and result to [log]. Exceptions of [inner] are passed on without a line.
 *
 * **Threads:** as safe as [inner] and [log].
 */
class LoggingSender(private val inner: PaymentSender, private val log: (String) -> Unit) : PaymentSender {
    override fun send(payment: Payment): SendResult =
        inner.send(payment).also { log("${payment.id}: $it") }
}
