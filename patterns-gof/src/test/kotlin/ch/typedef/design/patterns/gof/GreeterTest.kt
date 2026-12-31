package ch.typedef.design.patterns.gof

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import kotlin.test.Test

class GreeterTest {

    @Test
    fun `greet formats the name`() {
        assertThat(Greeter.greet("Kotlin")).isEqualTo("Hello from Kotlin!")
    }

    @Test
    fun `greet rejects a blank name`() {
        assertThatThrownBy { Greeter.greet(" ") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("name must not be blank")
    }
}
