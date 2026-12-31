package ch.typedef.design.patterns.gof.decorator.classic

import ch.typedef.design.domain.Money
import ch.typedef.design.patterns.gof.decorator.PaymentSender
import ch.typedef.design.patterns.gof.decorator.SenderContractTest

class SenderDecoratorsTest : SenderContractTest() {
    override fun limited(inner: PaymentSender, limit: Money) = LimitedSender(inner, limit)
    override fun logging(inner: PaymentSender, log: (String) -> Unit) = LoggingSender(inner, log)
}
