package ch.typedef.design.concurrency.state

import ch.typedef.design.domain.Money
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Account with one owner: a single coroutine has the balance, all others send it commands (Active Object).
 *
 * **Protected state:** the balance is a local variable of the owner. No lock is needed, because nobody else reaches it.
 *
 * **Advantages:** commands are executed in the order of arrival. Callers can be cancelled at any time.
 *
 * **Disadvantages:** more code than a lock. If the caller is cancelled while it waits for the reply, the debit may
 * have been executed.
 *
 * **Threads:** safe for coroutines on any dispatcher. At most [QUEUE_SIZE] commands wait, further callers suspend.
 *
 * **Lifetime:** the owner runs until [scope] ends. Afterwards, and for callers that are waiting at that moment, all
 * functions throw [kotlinx.coroutines.CancellationException]. Note that a coroutine that does not catch it ends without
 * an error message, although it was not cancelled itself.
 *
 * **Read:** `docs/19-threads-and-coroutines.md`, section 19.4 | POSA4 ch. 15, Active Object.
 *
 * @param scope owns the coroutine and must have a job
 */
class OwnedAccount(scope: CoroutineScope, initial: Money) {
    private sealed interface Command
    private class Debit(val amount: Money, val reply: CompletableDeferred<Boolean>) : Command
    private class Read(val reply: CompletableDeferred<Money>) : Command

    private val currency = initial.currency
    private val commands = Channel<Command>(QUEUE_SIZE)

    private val owner = scope.launch {
        var balance = initial // only this coroutine touches it
        for (command in commands) {
            when (command) {
                is Debit -> {
                    val covered = balance >= command.amount
                    if (covered) balance -= command.amount
                    command.reply.complete(covered)
                }
                is Read -> command.reply.complete(balance)
            }
        }
    }

    init {
        // Without this, a caller could wait forever for space in the queue
        owner.invokeOnCompletion { commands.cancel() }
    }

    /** Returns the current balance. It can have changed as soon as the caller uses it. */
    suspend fun balance(): Money = ask { Read(it) }

    /**
     * Debits [amount] if the balance covers it. Returns whether it was debited.
     *
     * @throws IllegalArgumentException when [amount] is not positive or has another currency. This is checked here and
     * not by the owner, because an exception there would end the account for everyone.
     */
    suspend fun debit(amount: Money): Boolean {
        requirePositive(amount)
        require(amount.currency == currency) { "Currencies differ: $currency and ${amount.currency}" }
        return ask { Debit(amount, it) }
    }

    /** Sends a command and waits for the reply. */
    private suspend fun <T> ask(command: (CompletableDeferred<T>) -> Command): T {
        // As a child of the owner, the reply is cancelled together with it
        val reply = CompletableDeferred<T>(parent = owner)
        try {
            commands.send(command(reply))
            return reply.await()
        } finally {
            reply.cancel() // no effect after a reply. Otherwise it would stay attached to the owner
        }
    }

    private companion object {
        const val QUEUE_SIZE = 64
    }
}
