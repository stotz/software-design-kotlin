package ch.typedef.design.domain

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency
import kotlin.test.Test

/** Expected decimals per currency: ISO 4217 (CHF 2, JPY 0, KWD 3). Amounts are calculated by hand. */
class MoneyTest {

    private val chf = Currency.getInstance("CHF")
    private val eur = Currency.getInstance("EUR")

    @ParameterizedTest
    @CsvSource("CHF, 1, CHF 1.00", "JPY, 100, JPY 100", "KWD, 1.5, KWD 1.500", "CHF, -0.05, CHF -0.05")
    fun `amount gets the decimals of its currency`(currency: String, amount: String, expected: String) {
        assertThat(Money.of(amount, Currency.getInstance(currency)).toString()).isEqualTo(expected)
    }

    @Test
    fun `amounts with different notation are equal`() {
        assertThat(Money.of("1.0", chf)).isEqualTo(Money.of("1.00", chf))
    }

    @Test
    fun `amounts with different notation have the same hash code`() {
        assertThat(Money.of("1.0", chf)).hasSameHashCodeAs(Money.of("1.00", chf))
    }

    @Test
    fun `same number in another currency is not equal`() {
        assertThat(Money.of("1.00", chf)).isNotEqualTo(Money.of("1.00", eur))
    }

    @ParameterizedTest
    @CsvSource("CHF, 1.005", "JPY, 0.5")
    fun `too many decimals are rejected`(currency: String, amount: String) {
        assertThatThrownBy { Money.of(amount, Currency.getInstance(currency)) }
            .isInstanceOf(ArithmeticException::class.java)
    }

    @Test
    fun `text that is not a number is rejected`() {
        assertThatThrownBy { Money.of("abc", chf) }.isInstanceOf(NumberFormatException::class.java)
    }

    @Test
    fun `pseudo currency is rejected`() {
        assertThatThrownBy { Money.of("1", Currency.getInstance("XXX")) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("XXX has no defined number of decimals")
    }

    @ParameterizedTest
    @CsvSource("1.004, 1.00", "1.005, 1.01", "-1.005, -1.01")
    fun `calculated value is rounded with the given rule`(value: String, expected: String) {
        assertThat(Money.rounded(BigDecimal(value), chf, RoundingMode.HALF_UP)).isEqualTo(Money.of(expected, chf))
    }

    @Test
    fun `plus adds amounts of the same currency`() {
        assertThat(Money.of("0.10", chf) + Money.of("0.20", chf)).isEqualTo(Money.of("0.30", chf))
    }

    @Test
    fun `plus rejects different currencies`() {
        assertThatThrownBy { Money.of("1", chf) + Money.of("1", eur) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("Currencies differ: CHF and EUR")
    }

    @Test
    fun `minus can give a negative amount`() {
        assertThat(Money.of("0.10", chf) - Money.of("0.30", chf)).isEqualTo(Money.of("-0.20", chf))
    }

    @Test
    fun `minus rejects different currencies`() {
        assertThatThrownBy { Money.of("1", chf) - Money.of("1", eur) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("Currencies differ: CHF and EUR")
    }

    @Test
    fun `amounts are ordered by value`() {
        assertThat(listOf("10", "9", "-1").map { Money.of(it, chf) }.sorted())
            .containsExactly(Money.of("-1", chf), Money.of("9", chf), Money.of("10", chf))
    }

    @Test
    fun `comparing different currencies is rejected`() {
        assertThatThrownBy { isLess(Money.of("1", chf), Money.of("2", eur)) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    private fun isLess(left: Money, right: Money) = left < right

    @Test
    fun `sum adds all amounts`() {
        assertThat(listOf("1.10", "2.20", "3.30").map { Money.of(it, chf) }.sum(chf)).isEqualTo(Money.of("6.60", chf))
    }

    @Test
    fun `sum of nothing is zero in the given currency`() {
        assertThat(emptyList<Money>().sum(eur)).isEqualTo(Money.of("0", eur))
    }
}
