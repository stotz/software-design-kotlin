package ch.typedef.design.domain

/**
 * Identifies one payment. A type of its own prevents mixing it up with other strings.
 *
 * Threads: immutable, can be shared freely.
 *
 * @throws IllegalArgumentException when [value] is blank
 */
@JvmInline
value class PaymentId(val value: String) {
    init {
        require(value.isNotBlank()) { "Payment id must not be blank" }
    }

    override fun toString(): String = value
}
