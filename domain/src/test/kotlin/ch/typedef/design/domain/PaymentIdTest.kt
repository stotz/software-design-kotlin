package ch.typedef.design.domain

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test

class PaymentIdTest {

    @Test
    fun `text form is the plain value`() {
        assertThat(PaymentId("P-1").toString()).isEqualTo("P-1")
    }

    // As an element of a list the value class becomes an object with a toString of its own
    @Test
    fun `text form in a list is the plain value`() {
        assertThat(listOf(PaymentId("P-1")).toString()).isEqualTo("[P-1]")
    }

    @ParameterizedTest
    @ValueSource(strings = ["", " ", "\t"])
    fun `blank id is rejected`(value: String) {
        assertThatThrownBy { PaymentId(value) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("Payment id must not be blank")
    }
}
