package ch.typedef.design.patterns.gof.strategy.classic

import ch.typedef.design.domain.Money
import ch.typedef.design.patterns.gof.strategy.FeeContractTest
import java.math.BigDecimal

class FeeStrategyTest : FeeContractTest() {
    override fun fixed(fee: Money): (Money) -> Money = FixedFee(fee)::feeFor
    override fun percent(rate: BigDecimal, minimum: Money): (Money) -> Money = PercentFee(rate, minimum)::feeFor
    override val none: (Money) -> Money = NoFee::feeFor
}
