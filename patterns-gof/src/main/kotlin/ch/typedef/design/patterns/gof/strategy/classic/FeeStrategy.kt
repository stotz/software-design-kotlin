package ch.typedef.design.patterns.gof.strategy.classic

import ch.typedef.design.domain.Money
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Strategy, classic form: one interface, one class per algorithm.
 *
 * **Problem:** the way a fee is calculated depends on the contract. A `when` over the contract type in every
 * place that needs a fee would have to be changed for every new rule.
 *
 * **Advantages:** a new rule is a new class, existing code stays unchanged. Each rule is tested alone.
 *
 * **Disadvantages:** one class per rule, even for a single expression. Whoever selects the rule must know the
 * differences between them.
 *
 * **Better alternative:** a function type, see [ch.typedef.design.patterns.gof.strategy.kotlin.FeeRule].
 *
 * **The classic form is right** when a strategy has several operations, needs a name for logging or
 * configuration, or is implemented in Java.
 *
 * **Threads:** safe as long as a strategy has no mutable state, as here. A strategy that remembers something
 * between two calls must not be shared.
 *
 * **Read:** GoF Strategy, p. 315.
 */
interface FeeStrategy {
    /**
     * Returns the fee for [amount], in the same currency.
     *
     * @throws IllegalArgumentException when the rule is defined in another currency
     */
    fun feeFor(amount: Money): Money
}

/** The same [fee] for every amount. */
class FixedFee(private val fee: Money) : FeeStrategy {
    override fun feeFor(amount: Money): Money {
        require(amount.currency == fee.currency) { "Fee is defined in ${fee.currency}, not ${amount.currency}" }
        return fee
    }
}

/** A share of the amount, for example `0.001` for 0.1 %, rounded with `HALF_UP`, but at least [minimum]. */
class PercentFee(private val rate: BigDecimal, private val minimum: Money) : FeeStrategy {
    override fun feeFor(amount: Money): Money =
        maxOf(Money.rounded(amount.amount * rate, amount.currency, RoundingMode.HALF_UP), minimum)
}

/** No fee. */
object NoFee : FeeStrategy {
    override fun feeFor(amount: Money): Money = Money.zero(amount.currency)
}
