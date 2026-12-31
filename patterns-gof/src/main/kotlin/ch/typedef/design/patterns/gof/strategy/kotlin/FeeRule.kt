package ch.typedef.design.patterns.gof.strategy.kotlin

import ch.typedef.design.domain.Money
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Strategy, Kotlin form: the algorithm is a function, its parameters are captured by a factory function.
 *
 * **Advantages over [ch.typedef.design.patterns.gof.strategy.classic.FeeStrategy]:** no class per rule, and a
 * caller can pass a lambda for a special case.
 *
 * **Disadvantages:** a function has no name at runtime and no `equals`. A type alias is not a type of its own:
 * every function from `Money` to `Money` fits, also a wrong one.
 *
 * A rule returns the fee in the currency of the amount and throws [IllegalArgumentException] when it is defined
 * in another currency.
 *
 * **Threads:** safe as long as the function captures only immutable values, as here.
 *
 * **Read:** GoF Strategy, p. 315.
 */
typealias FeeRule = (amount: Money) -> Money

/** The same [fee] for every amount. */
fun fixedFee(fee: Money): FeeRule = { amount ->
    require(amount.currency == fee.currency) { "Fee is defined in ${fee.currency}, not ${amount.currency}" }
    fee
}

/** A share of the amount, for example `0.001` for 0.1 %, rounded with `HALF_UP`, but at least [minimum]. */
fun percentFee(rate: BigDecimal, minimum: Money): FeeRule = { amount ->
    maxOf(Money.rounded(amount.amount * rate, amount.currency, RoundingMode.HALF_UP), minimum)
}

/** No fee. */
val noFee: FeeRule = { amount -> Money.zero(amount.currency) }
