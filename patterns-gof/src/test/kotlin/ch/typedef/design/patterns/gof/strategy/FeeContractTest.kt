package ch.typedef.design.patterns.gof.strategy

import ch.typedef.design.domain.Money
import ch.typedef.design.patterns.gof.chf
import ch.typedef.design.patterns.gof.eur
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.math.BigDecimal
import kotlin.test.Test

/** Behavior that every solution of the fee rules must have. Expected fees are calculated by hand. */
abstract class FeeContractTest {

    protected abstract fun fixed(fee: Money): (Money) -> Money
    protected abstract fun percent(rate: BigDecimal, minimum: Money): (Money) -> Money
    protected abstract val none: (Money) -> Money

    @ParameterizedTest
    @CsvSource("0.01", "1000000.00")
    fun `fixed fee does not depend on the amount`(amount: String) {
        assertThat(fixed(chf("2.50"))(chf(amount))).isEqualTo(chf("2.50"))
    }

    @Test
    fun `fixed fee in another currency is rejected`() {
        assertThatThrownBy { fee(fixed(chf("2.50")), eur("10")) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("Fee is defined in CHF, not EUR")
    }

    // Rate 0.1 %, minimum 1.00
    @ParameterizedTest
    @CsvSource(
        "0.00, 1.00", // minimum
        "990.00, 1.00", // 0.99 is just below the minimum
        "1000.00, 1.00", // exactly the minimum
        "1004.99, 1.00", // 1.00499 rounds down
        "1005.00, 1.01", // 1.005 is the boundary and rounds up
        "1025.00, 1.03", // 1.025, HALF_EVEN would give 1.02
        "50000.00, 50.00",
    )
    fun `percentage is rounded half up and has a minimum`(amount: String, fee: String) {
        assertThat(percent(BigDecimal("0.001"), chf("1.00"))(chf(amount))).isEqualTo(chf(fee))
    }

    @Test
    fun `percentage with a minimum in another currency is rejected`() {
        assertThatThrownBy { fee(percent(BigDecimal("0.001"), chf("1.00")), eur("10")) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `no fee is zero in the currency of the amount`() {
        assertThat(none(eur("10"))).isEqualTo(eur("0.00"))
    }

    private fun fee(rule: (Money) -> Money, amount: Money): Money = rule(amount)
}
