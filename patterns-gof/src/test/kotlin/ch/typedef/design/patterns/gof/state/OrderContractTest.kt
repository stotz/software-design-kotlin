package ch.typedef.design.patterns.gof.state

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/**
 * All pairs of state and action. The expected transitions come from AC-4 of `docs/spec_patterns_pilot.md`:
 * entered to released, released to executed, entered or released to cancelled, nothing else.
 */
abstract class OrderContractTest {

    enum class Status { ENTERED, RELEASED, EXECUTED, CANCELLED }

    enum class Action { RELEASE, EXECUTE, CANCEL }

    /** Brings a new order into the state [from], then performs [action]. `null` means that it is not allowed. */
    protected abstract fun perform(from: Status, action: Action): Status?

    @ParameterizedTest
    @CsvSource(
        "ENTERED, RELEASE, RELEASED",
        "ENTERED, EXECUTE,",
        "ENTERED, CANCEL, CANCELLED",
        "RELEASED, RELEASE,",
        "RELEASED, EXECUTE, EXECUTED",
        "RELEASED, CANCEL, CANCELLED",
        "EXECUTED, RELEASE,",
        "EXECUTED, EXECUTE,",
        "EXECUTED, CANCEL,",
        "CANCELLED, RELEASE,",
        "CANCELLED, EXECUTE,",
        "CANCELLED, CANCEL,",
    )
    fun `only the specified transitions are possible`(from: Status, action: Action, expected: Status?) {
        assertThat(perform(from, action)).isEqualTo(expected)
    }
}
