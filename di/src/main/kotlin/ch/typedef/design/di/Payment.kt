package ch.typedef.design.di

import ch.typedef.design.domain.Money
import ch.typedef.design.domain.PaymentId
import java.time.LocalDate

/** An accepted payment that is executed on [valueDate]. */
data class Payment(val id: PaymentId, val amount: Money, val valueDate: LocalDate)

/** Result of [PaymentService.submit]. */
sealed interface SubmitResult {
    /** The payment is new and was stored. */
    data class Accepted(val payment: Payment) : SubmitResult

    /** A payment with this id exists already. Nothing was stored. [existing] can have another amount. */
    data class Duplicate(val existing: Payment) : SubmitResult
}
