package ch.typedef.design.concurrency.services

import ch.typedef.design.concurrency.waitUntil
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Timeout
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Runs in real time with wide limits. The upper limit prevents that an error blocks the build. */
@Timeout(30)
class CircularServicesTest {

    private val clients = Executors.newCachedThreadPool(Thread.ofPlatform().daemon().factory())
    private var services: CircularServices? = null

    @AfterTest
    fun end() {
        services?.close()
        clients.shutdownNow()
    }

    /** Two requests that occupy both threads of payments before either of them asks rates. */
    private fun bothThreadsBusy(limit: Duration?): Pair<CircularServices, List<CompletableFuture<String?>>> {
        val bothAccepted = CountDownLatch(2)
        val circular = CircularServices(threads = 2, limit) {
            bothAccepted.countDown()
            bothAccepted.await(10, TimeUnit.SECONDS)
        }
        services = circular
        val requests = List(2) { CompletableFuture.supplyAsync({ circular.pay() }, clients) }
        assertThat(bothAccepted.await(10, TimeUnit.SECONDS)).isTrue()
        return circular to requests
    }

    @Test
    fun `single request is answered in spite of the circle`() {
        CircularServices(threads = 2, limit = 10.seconds).use {
            assertThat(it.pay()).isEqualTo("paid, fee 1.00")
        }
    }

    @Test
    fun `without a limit no request finishes and the service stops answering`() {
        val (circular, requests) = bothThreadsBusy(limit = null)

        assertThat(circular.ping(500.milliseconds)).isNull()
        assertThat(requests).noneMatch { it.isDone }
    }

    /** Whether a request receives the fee or gives up depends on which one frees its thread first. */
    @Test
    fun `with a limit every request ends`() {
        val (_, requests) = bothThreadsBusy(limit = 800.milliseconds)

        val results = requests.map { it.get(10, TimeUnit.SECONDS) }

        assertThat(results).isSubsetOf("paid, fee 1.00", null)
    }

    @Test
    fun `with a limit the service answers again`() {
        val (circular, requests) = bothThreadsBusy(limit = 800.milliseconds)
        requests.forEach { it.get(10, TimeUnit.SECONDS) }

        assertThat(circular.ping(10.seconds)).isEqualTo("ok")
    }

    @Test
    fun `request that nobody waits for any more is interrupted`() {
        val interrupted = CountDownLatch(1)
        val circular = CircularServices(threads = 1, limit = 100.milliseconds) {
            try {
                Thread.sleep(20_000)
            } catch (e: InterruptedException) {
                interrupted.countDown()
                throw e
            }
        }
        services = circular

        assertThat(circular.pay()).isNull()
        assertThat(interrupted.await(10, TimeUnit.SECONDS)).isTrue()
    }

    @Test
    fun `closing ends the threads of both services`() {
        val (circular, _) = bothThreadsBusy(limit = null)

        circular.close()

        waitUntil { serviceThreads().isEmpty() }
    }

    private fun serviceThreads() =
        Thread.getAllStackTraces().keys.filter { it.name.startsWith("payments") || it.name.startsWith("rates") }
}
