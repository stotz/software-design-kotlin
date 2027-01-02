package ch.typedef.design.integration.booking

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId
import ch.typedef.design.integration.jdbc.Transactions
import ch.typedef.design.integration.jdbc.query
import ch.typedef.design.integration.jdbc.update
import ch.typedef.design.integration.outbox.Broker
import ch.typedef.design.integration.outbox.Outbox
import java.math.RoundingMode
import java.sql.Connection
import java.util.Currency
import java.util.UUID

/** @throws IllegalArgumentException when [amount] is not positive */
data class Booking(
    val payment: PaymentId,
    val account: String,
    val amount: Money,
) {
    init {
        require(amount > Money.zero(amount.currency)) { "Amount must be positive: $amount" }
    }
}

sealed interface BookingResult {
    data class Booked(val balance: Money) : BookingResult

    data object NotCovered : BookingResult

    /** No account with this ID and currency. */
    data object UnknownAccount : BookingResult
}

/**
 * Debits an account and announces it. Both happen in one transaction.
 *
 * Does not recognize a repeated booking itself. That is the task of `OnceOnly` in front of it.
 *
 * **Protected state:** none in memory. The lock on the account row protects the balance until the commit.
 *
 * **Threads:** safe if each thread uses a connection of its own. Bookings on the same account wait for each other.
 *
 * **Read:** `docs/23-workflows-and-events.md`, section 23.4.
 */
class BookingService(private val outbox: Outbox) {
    fun book(
        connection: Connection,
        booking: Booking,
    ): BookingResult {
        val result = debit(connection, booking)
        if (result is BookingResult.Booked) {
            // after the debit: the lock on the account also puts the events in order
            outbox.add(connection, booking.toEvent(result.balance).toMessage(UUID.randomUUID()))
        }
        return result
    }
}

/**
 * **Do not use: shows a mistake.** Commits first and publishes afterwards. If the program crashes in between, the
 * payment is booked and nobody is told. The other way round, others would learn of a booking that does not exist.
 *
 * **Protected state:** none in memory.
 *
 * **Threads:** same as [BookingService]. In addition, the events of one account can overtake each other.
 *
 * **Read:** `docs/23-workflows-and-events.md`, section 23.4.
 */
class UnsafeBookingService(
    private val transactions: Transactions,
    private val broker: Broker,
) {
    fun book(booking: Booking): BookingResult {
        val result = transactions.run { debit(it, booking) }
        if (result is BookingResult.Booked) {
            broker.send(booking.toEvent(result.balance).toMessage(UUID.randomUUID()))
        }
        return result
    }
}

private fun Booking.toEvent(balance: Money) = PaymentBooked(payment, account, amount, balance)

/** Checks and debits in one statement, so that two bookings cannot use the same money. */
private fun debit(
    connection: Connection,
    booking: Booking,
): BookingResult {
    val amount = booking.amount.amount
    val currency = booking.amount.currency
    val changed =
        connection.update(
            "UPDATE account SET balance = balance - ? WHERE id = ? AND currency = ? AND balance >= ?",
            amount,
            booking.account,
            currency.currencyCode,
            amount,
        )
    val balance = balanceOf(connection, booking.account, currency)
    return when {
        balance == null -> BookingResult.UnknownAccount
        changed == 0 -> BookingResult.NotCovered
        else -> BookingResult.Booked(balance)
    }
}

private fun balanceOf(
    connection: Connection,
    account: String,
    currency: Currency,
): Money? =
    connection
        .query("SELECT balance FROM account WHERE id = ? AND currency = ?", account, currency.currencyCode) {
            Money.rounded(it.getBigDecimal("balance"), currency, RoundingMode.UNNECESSARY)
        }.singleOrNull()
