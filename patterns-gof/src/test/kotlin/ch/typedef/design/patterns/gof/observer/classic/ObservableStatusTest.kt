package ch.typedef.design.patterns.gof.observer.classic

import ch.typedef.design.patterns.gof.observer.Status
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import kotlin.test.Test

class ObservableStatusTest {

    private val subject = ObservableStatus()
    private val seen = mutableListOf<Status>()

    @Test
    fun `listener receives every change`() {
        subject.addListener { seen += it }

        subject.changeTo(Status.RELEASED)
        subject.changeTo(Status.EXECUTED)

        assertThat(seen).containsExactly(Status.RELEASED, Status.EXECUTED)
    }

    @Test
    fun `late listener is not told the current status`() {
        subject.changeTo(Status.RELEASED)

        subject.addListener { seen += it }

        assertThat(seen).isEmpty()
    }

    @Test
    fun `failing listener hits the caller although the status has changed`() {
        subject.addListener { error("listener failed") }

        assertThatThrownBy { subject.changeTo(Status.RELEASED) }.hasMessage("listener failed")
        assertThat(subject.status).isEqualTo(Status.RELEASED)
    }

    @Test
    fun `failing listener stops the following ones`() {
        subject.addListener { error("listener failed") }
        subject.addListener { seen += it }

        assertThatThrownBy { subject.changeTo(Status.RELEASED) }

        assertThat(seen).isEmpty()
    }

    @Test
    fun `removed listener receives nothing`() {
        subject.addListener { seen += it }.close()

        subject.changeTo(Status.RELEASED)

        assertThat(seen).isEmpty()
    }

    @Test
    fun `listener can remove itself while it is called`() {
        lateinit var handle: AutoCloseable
        handle = subject.addListener {
            seen += it
            handle.close()
        }

        subject.changeTo(Status.RELEASED)
        subject.changeTo(Status.EXECUTED)

        assertThat(seen).containsExactly(Status.RELEASED)
    }
}
