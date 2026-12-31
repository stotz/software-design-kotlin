package ch.typedef.design.patterns.gof

/**
 * patterns-gof - library entry point.
 *
 * Replace with the real API. Kept deliberately small: a library template must
 * not ship a framework, only prove that compile, test and coverage gate work.
 */
object Greeter {

    /**
     * Returns a greeting for the given name.
     *
     * @throws IllegalArgumentException when [name] is blank
     */
    fun greet(name: String): String {
        require(name.isNotBlank()) { "name must not be blank" }
        return "Hello from $name!"
    }
}
