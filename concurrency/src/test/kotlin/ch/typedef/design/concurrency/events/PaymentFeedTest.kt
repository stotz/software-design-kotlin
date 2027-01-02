package ch.typedef.design.concurrency.events

import ch.typedef.design.domain.PaymentId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds

/** Real threads, because the callback blocks one. */
class PaymentFeedTest {

    /** Sends [count] messages, then the [failure] or the end. During the registration or from a thread of its own. */
    private class FakeFeed(
        private val count: Int,
        private val duringRegistration: Boolean = false,
        private val failure: Exception? = null,
    ) : PaymentFeed {
        val removed = AtomicInteger()
        var sender: Thread? = null

        override fun register(listener: PaymentListener) {
            if (duringRegistration) send(listener) else sender = thread(isDaemon = true) { send(listener) }
        }

        override fun unregister(listener: PaymentListener) {
            removed.incrementAndGet()
        }

        private fun send(listener: PaymentListener) {
            for (number in 1..count) listener.onExecuted(id(number))
            if (failure == null) listener.onEnd() else listener.onFailure(failure)
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `slow collector receives everything in order`(duringRegistration: Boolean) = limited {
        val feed = FakeFeed(500, duringRegistration)

        val received = paymentEvents(feed).slowly().toList()

        assertThat(received).isEqualTo((1..500).map(::id))
        assertThat(feed.removed).hasValue(1)
    }

    /**
     * The thread of `runBlocking` runs other coroutines while it waits, and would hide the problem. A normal thread
     * does not. The collector has its own scope, so that the time limit works even if its thread is blocked.
     */
    @Test
    fun `registration does not block a collector with a single thread`() = limited {
        val single = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory())
        try {
            val received =
                CoroutineScope(single.asCoroutineDispatcher()).async {
                    paymentEvents(FakeFeed(500, duringRegistration = true)).toList()
                }

            assertThat(received.await()).hasSize(500)
        } finally {
            single.shutdownNow()
        }
    }

    @Test
    fun `failure arrives after the values before it`() = limited {
        val feed = FakeFeed(5, failure = IOException("connection lost"))
        val received = mutableListOf<PaymentId>()

        val failure = assertFailsWith<IOException> { paymentEvents(feed).collect { received += it } }

        assertThat(failure).hasMessage("connection lost")
        assertThat(received).isEqualTo((1..5).map(::id))
        assertThat(feed.removed).hasValue(1)
    }

    @Test
    fun `feed without messages ends`() = limited {
        assertThat(paymentEvents(FakeFeed(0)).toList()).isEmpty()
    }

    @Test
    fun `collector that stops early releases the waiting callback`() = limited {
        val feed = FakeFeed(100_000)

        val received = paymentEvents(feed).take(3).toList()
        val sender = checkNotNull(feed.sender)
        sender.join(5_000)

        assertThat(received).isEqualTo((1..3).map(::id))
        assertThat(sender.isAlive).isFalse()
        assertThat(feed.removed).hasValue(1)
    }

    @Test
    fun `unsafe version loses messages`() = limited {
        val received = unsafePaymentEvents(FakeFeed(500, duringRegistration = true)).slowly().toList()

        assertThat(received).hasSizeBetween(1, 499)
    }

    @Test
    fun `unsafe version reports a failure as well`() = limited {
        assertFailsWith<IOException> { unsafePaymentEvents(FakeFeed(1, failure = IOException())).toList() }
    }

    private fun limited(test: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10.seconds, test) }

    private fun Flow<PaymentId>.slowly(): Flow<PaymentId> = onEach { delay(1) }

    private companion object {
        fun id(number: Int) = PaymentId("P-$number")
    }
}
