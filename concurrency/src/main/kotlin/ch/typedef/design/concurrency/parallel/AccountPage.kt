package ch.typedef.design.concurrency.parallel

import ch.typedef.design.domain.Money
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.math.BigDecimal

/**
 * Data for the page of one account.
 *
 * @property balance required, without it there is no page
 * @property rate exchange rate, `null` if it was not available
 */
data class AccountPage(val balance: Money, val rate: BigDecimal?)

/**
 * Loads both parts in parallel. A failing [rate] leaves the rate empty, a failing [balance] ends everything.
 *
 * The failure of the optional part is handled inside its `async`, so it never reaches the scope.
 *
 * **Protected state:** none.
 *
 * **Threads:** safe. Both parts run as children of the caller and are cancelled with it.
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.22.
 *
 * @param onMissingRate receives the reason when the rate is missing, for example for the log
 * @throws Exception the failure of [balance], [WorkCancelled] if it exceeds its own time limit
 */
suspend fun loadPage(
    balance: suspend () -> Money,
    rate: suspend () -> BigDecimal,
    onMissingRate: (Throwable) -> Unit = {},
): AccountPage =
    coroutineScope {
        val required = async { attempt(balance).getOrThrow() }
        val optional = async { attempt(rate).onFailure(onMissingRate).getOrNull() }
        AccountPage(required.await(), optional.await())
    }

/**
 * **Do not use: shows a mistake.** The `try` around `await` seems to handle the failure of [rate]. But `async` also
 * reports it to the scope, which cancels everything and fails.
 *
 * **Protected state:** none.
 *
 * **Threads:** same as [loadPage].
 *
 * **Read:** `docs/17-kotlin-solutions.md`, section 17.22.
 */
suspend fun unsafeLoadPage(
    balance: suspend () -> Money,
    rate: suspend () -> BigDecimal,
): AccountPage =
    coroutineScope {
        val required = async { balance() }
        val optional = async { rate() }
        val rateOrNull =
            try {
                optional.await()
            } catch (_: Exception) {
                null
            }
        AccountPage(required.await(), rateOrNull)
    }
