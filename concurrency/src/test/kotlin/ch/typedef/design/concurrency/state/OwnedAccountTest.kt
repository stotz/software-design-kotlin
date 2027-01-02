package ch.typedef.design.concurrency.state

import ch.typedef.design.concurrency.chf
import ch.typedef.design.domain.Money
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import kotlin.test.AfterTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnedAccountTest : AccountContractTest() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun endOwners() {
        scope.cancel()
    }

    override fun account(initial: Money) = object : TestAccount {
        private val account = OwnedAccount(scope, initial)
        override suspend fun debit(amount: Money) = account.debit(amount)
        override suspend fun balance() = account.balance()
    }

    // More callers than the queue has places, so some wait for the reply and some for a place
    @Test
    fun `all waiting callers are cancelled when the scope ends`() = runTest {
        // The owner has a scheduler of its own that runs only after the cancellation, so no command is processed
        val ownerScheduler = TestCoroutineScheduler()
        val ownerScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(ownerScheduler))
        val account = OwnedAccount(ownerScope, chf("100.00"))
        var cancelled = 0
        val callers = List(100) {
            launch {
                try {
                    account.debit(chf("1.00"))
                } catch (e: CancellationException) {
                    cancelled++
                    throw e
                }
            }
        }
        runCurrent()
        assertThat(callers).allMatch { it.isActive }

        ownerScope.cancel()
        ownerScheduler.runCurrent()
        runCurrent()

        assertThat(cancelled).isEqualTo(100)
    }

    @Test
    fun `call after the end of the scope does not wait`() = runTest {
        val ended = CoroutineScope(SupervisorJob()).apply { cancel() }
        val account = OwnedAccount(ended, chf("100.00"))

        val caller = launch { account.balance() }
        runCurrent()

        assertThat(caller.isCancelled).isTrue()
    }

    // 64 commands fit into the queue, so some callers give up while they wait for a place
    @Test
    fun `callers that give up leave nothing behind`() = runTest {
        // The owner never runs, because nobody runs its scheduler
        val ownerJob = SupervisorJob()
        val ownerScope = CoroutineScope(ownerJob + StandardTestDispatcher(TestCoroutineScheduler()))
        val account = OwnedAccount(ownerScope, chf("1.00"))
        val callers = List(100) { launch { account.balance() } }
        runCurrent()

        callers.forEach { it.cancel() }
        runCurrent()

        assertThat(ownerJob.children.single().children.count()).isZero()
        ownerJob.cancel()
    }
}
