package ch.typedef.design.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency

/**
 * An amount in one currency, always with the number of decimals of that currency.
 *
 * The fixed scale makes `equals` and `hashCode` reliable: `1.0` and `1.00` are the same amount.
 * [of] and [rounded] are the only ways to create an instance. `copy` is private like the constructor.
 *
 * Negative amounts are allowed. Rules such as "a payment is positive" belong to the caller.
 *
 * Threads: immutable, can be shared freely.
 *
 * Background: `docs/17-kotlin-solutions.md`, section 17.1.
 */
@ConsistentCopyVisibility
data class Money private constructor(
    val amount: BigDecimal,
    val currency: Currency,
) : Comparable<Money> {

    /**
     * Adds two amounts of the same currency.
     *
     * @throws IllegalArgumentException when the currencies differ
     */
    operator fun plus(other: Money): Money {
        requireSameCurrency(other)
        return Money(amount + other.amount, currency)
    }

    /**
     * Subtracts an amount of the same currency. The result can be negative.
     *
     * @throws IllegalArgumentException when the currencies differ
     */
    operator fun minus(other: Money): Money {
        requireSameCurrency(other)
        return Money(amount - other.amount, currency)
    }

    /**
     * Compares two amounts of the same currency.
     *
     * @throws IllegalArgumentException when the currencies differ
     */
    override fun compareTo(other: Money): Int {
        requireSameCurrency(other)
        return amount.compareTo(other.amount)
    }

    override fun toString(): String = "$currency ${amount.toPlainString()}"

    private fun requireSameCurrency(other: Money) {
        require(currency == other.currency) { "Currencies differ: $currency and ${other.currency}" }
    }

    companion object {
        /**
         * Creates an amount from its decimal notation, for example `"12.50"`.
         *
         * @throws NumberFormatException when [amount] is not a number
         * @throws ArithmeticException when [amount] has more decimals than [currency], instead of rounding silently
         * @throws IllegalArgumentException when [currency] is a pseudo currency without defined decimals, such as `XXX`
         */
        fun of(amount: String, currency: Currency): Money =
            rounded(BigDecimal(amount), currency, RoundingMode.UNNECESSARY)

        /**
         * Creates an amount from a calculated [value], rounded once with the given [rounding].
         *
         * @throws ArithmeticException when [rounding] is [RoundingMode.UNNECESSARY] and rounding would be necessary
         * @throws IllegalArgumentException when [currency] is a pseudo currency without defined decimals, such as `XXX`
         */
        fun rounded(value: BigDecimal, currency: Currency, rounding: RoundingMode): Money {
            val decimals = currency.defaultFractionDigits
            require(decimals >= 0) { "$currency has no defined number of decimals" }
            return Money(value.setScale(decimals, rounding), currency)
        }

        /** Returns zero in the given [currency]. */
        fun zero(currency: Currency): Money = of("0", currency)
    }
}

/**
 * Adds all amounts. The [currency] is a parameter, so an empty collection has a defined result.
 *
 * @throws IllegalArgumentException when an amount has a different currency
 */
fun Iterable<Money>.sum(currency: Currency): Money = fold(Money.zero(currency), Money::plus)
