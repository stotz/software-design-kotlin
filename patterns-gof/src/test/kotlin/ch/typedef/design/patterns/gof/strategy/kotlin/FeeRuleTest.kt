package ch.typedef.design.patterns.gof.strategy.kotlin

import ch.typedef.design.domain.Money
import ch.typedef.design.patterns.gof.strategy.FeeContractTest
import java.math.BigDecimal

class FeeRuleTest : FeeContractTest() {
    override fun fixed(fee: Money): (Money) -> Money = fixedFee(fee)
    override fun percent(rate: BigDecimal, minimum: Money): (Money) -> Money = percentFee(rate, minimum)
    override val none: (Money) -> Money = noFee
}
