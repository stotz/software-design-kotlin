package ch.typedef.design.patterns.gof

import ch.typedef.design.domain.Money
import java.util.Currency

/** Short form for synthetic amounts in tests. */
internal fun chf(amount: String): Money = Money.of(amount, Currency.getInstance("CHF"))

/** Short form for synthetic amounts in tests. */
internal fun eur(amount: String): Money = Money.of(amount, Currency.getInstance("EUR"))
