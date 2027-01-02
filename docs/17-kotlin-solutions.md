# 17. Kotlin solutions

[Project](../README.md) | [Overview](README.md)

Concrete replacements for the weak spots listed in the [book profiles](book-profiles.md). Unless marked otherwise, the code was compiled and run with Kotlin 2.5 on JVM 21. Imports are omitted. `Duration` is `kotlin.time.Duration`, `Currency` is `java.util.Currency`.

| Problem | Solution |
|---|---|
| Amounts as `Double`, `1.0` not equal to `1.00` | [17.1](#171-money-type) |
| Forgotten result of a calculation | [17.2](#172-do-not-lose-results) |
| Sorted set loses elements | [17.3](#173-ordering-that-matches-equality) |
| Stale or lost updates in shared state | [17.4](#174-shared-state-that-is-mostly-read), [17.5](#175-check-and-update-across-a-suspension) |
| Cache loads the same value several times | [17.6](#176-load-a-value-only-once) |
| `runCatching` swallows cancellation, callback called twice | [17.7](#177-catching-errors-in-suspending-code) |
| Callback API as `Flow` loses elements or errors | [17.8](#178-callback-api-as-flow) |
| Retry without end | [17.9](#179-retry-with-a-limit) |
| Unbounded queue between coroutines | [17.10](#1710-bounded-processing) |
| External process blocks or hangs | [17.11](#1711-external-processes) |
| Message sent twice or not at all | [17.12](#1712-effects-that-must-happen-exactly-once) |
| Patch cannot set a field to `null` | [17.13](#1713-partial-updates) |
| New parameter breaks existing clients | [17.14](#1714-extending-a-public-function) |
| Annotation or nullability not effective | [17.15](#1715-annotations-and-nullability-at-the-java-boundary) |
| XML assembled as a string | [17.16](#1716-writing-xml) |
| Change listener receives the wrong old value, wrong contract | [17.17](#1717-change-listeners-and-contracts) |
| Rules are known but not followed | [17.18](#1718-enforcing-the-rules-in-the-build) |
| Classic pattern needs too many classes | [17.19](#1719-gof-patterns-in-short-form) |
| Observer or remote call with coroutines | [17.21](#1721-patterns-with-coroutines) |
| Exactly one instance is needed | [17.20](#1720-singleton-and-double-checked-locking) |
| Failure in `async` disappears or stops everything | [17.22](#1722-failures-with-async) |
| Several workers, one result stream | [17.23](#1723-pipeline-fan-out-and-fan-in) |
| The fastest of several sources counts | [17.24](#1724-first-answer-wins) |
| Changes are stored although the work failed | [17.26](#1726-rollback-unless-committed-c-and-kotlin) |
| Event gets lost between sender and receiver | [17.25](#1725-events-that-must-arrive) |

## 17.1 Money type

**Problem:** `Double` cannot represent most decimal amounts exactly. `BigDecimal` compares the scale in `equals`.

```kotlin
@ConsistentCopyVisibility
data class Money private constructor(val amount: BigDecimal, val currency: Currency) {

    operator fun plus(other: Money): Money {
        require(currency == other.currency) { "Cannot add $currency and ${other.currency}" }
        return Money(amount + other.amount, currency)
    }

    companion object {
        // Rejects amounts with too many decimals instead of rounding silently
        fun of(amount: String, currency: Currency): Money {
            val digits = currency.defaultFractionDigits
            require(digits >= 0) { "$currency has no amounts" } // pseudo currencies such as XXX report -1
            return Money(BigDecimal(amount).setScale(digits, RoundingMode.UNNECESSARY), currency)
        }
    }
}

// The currency is a parameter, so an empty list has a defined result
fun Iterable<Money>.sum(currency: Currency): Money = fold(Money.of("0", currency), Money::plus)
```

**Why it works:** Every amount has the scale of its currency, so `equals` and `hashCode` are reliable. The private constructor together with `@ConsistentCopyVisibility` leaves `of` as the only way in. Mixed currencies fail immediately.

**Limit:** Interest and exchange rates need more decimals. Calculate them with `BigDecimal` and round once, with an explicit rule, when creating `Money`. Without the check for pseudo currencies, 10 `XXX` became `1E+1` (tested).

**Code:** [Money.kt](../domain/src/main/kotlin/ch/typedef/design/domain/Money.kt) with rounding, comparison and the check for pseudo currencies

## 17.2 Do not lose results

**Problem:** `total.add(fee)` without an assignment does nothing. Kotlin 2.5 does not warn, because `add` is a Java method.

**Solution**
- Use the operators. For `total + fee` as a statement, Kotlin 2.5 reports the unused value, also for `BigDecimal`.
- Mark your own types. Then every unused result is reported:

```kotlin
@MustUseReturnValues
class Amount(val value: BigDecimal) {
    fun add(other: Amount): Amount = Amount(value + other.value)
}
```

- Make the warning an error in the build: `-Xwarning-level=RETURN_VALUE_NOT_USED:error` (tested, option described in KtAdvanced p. 297).

## 17.3 Ordering that matches equality

**Problem:** A sorted set treats elements as duplicates when the comparator returns 0.

```kotlin
data class Booking(val id: Long, val date: LocalDate)

// The unique id as last criterion: only equal bookings compare as 0
val newestFirst: Comparator<Booking> =
    compareByDescending<Booking> { it.date }.thenBy { it.id }
```

**Remember:** If there is no unique criterion, use a list and sort it for display.

## 17.4 Shared state that is mostly read

**Problem:** A lock only around the writes lets readers see old values.

```kotlin
class Registry<T> {
    private val items = AtomicReference<List<T>>(emptyList())

    fun all(): List<T> = items.get()

    fun add(item: T) {
        items.updateAndGet { it + item }
    }
}
```

**Remember:** The function passed to `updateAndGet` can run several times, so it must be free of side effects. `StateFlow.update` works the same way.

## 17.5 Check and update across a suspension

**Problem:** Between the check and the update another coroutine can pass the same check. A single-threaded dispatcher does not prevent this.

```kotlin
class Account(private var balance: Long, private val limits: LimitService) {
    private val mutex = Mutex()

    suspend fun debit(amount: Long): Boolean {
        require(amount > 0) { "Amount must be positive: $amount" } // a negative debit would be a credit
        return mutex.withLock {
            if (balance < amount) return@withLock false
            limits.check(amount) // suspends, the lock stays held. Throws if the limit is exceeded
            balance -= amount
            true
        }
    }
}
```

**Limit:** A `Mutex` protects one process only. With several instances, let the database decide. The debit was successful only if exactly one row was changed:

```sql
UPDATE account
SET balance = balance - :amount
WHERE id = :id AND balance >= :amount AND :amount > 0
```

**Code:** [MutexAccount.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/state/MutexAccount.kt)

## 17.6 Load a value only once

**Problem:** With `getOrPut`, or with a lookup followed by a separate `put`, simultaneous requests all load the same value.

```kotlin
class SingleFlight<K : Any, V>(
    private val scope: CoroutineScope, // with SupervisorJob
    private val load: suspend (K) -> V,
) {
    private val running = ConcurrentHashMap<K, Deferred<V>>()

    suspend fun get(key: K): V {
        val call = running.computeIfAbsent(key) { scope.async(start = CoroutineStart.LAZY) { load(key) } }
        call.invokeOnCompletion { running.remove(key, call) } // also runs if the scope has already ended
        try {
            return call.await()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive() // the caller itself was cancelled
            throw IllegalStateException("Loading $key was cancelled", e)
        }
    }

    /** Call after the value has changed at its source. The next caller loads again. */
    fun forget(key: K) {
        running.remove(key)
    }
}
```

**Code:** [SingleFlight.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/loading/SingleFlight.kt) with the mistake next to it

**Remember**
- This only merges simultaneous requests. If values are to be stored as well, use the cache in [23.8](23-workflows-and-events.md#238-cache-aside-and-the-late-write). It contains the merging.
- A failure is not kept. The next call loads again.
- **Whoever asks after a change may still join a load that began before it**, and gets the old value (tested). If that matters, for example for a blocked account, call `forget` after the change.
- **Cancellation of somebody else must become a normal failure.** If the scope has ended, or `load` runs into its own `withTimeout`, `await` throws a `CancellationException`. A caller that passes it on ends without any message, although nobody cancelled it (tested).
- Removing the entry in a `finally` inside `async` is not enough: if the scope has ended, the block never starts, and the entry stays forever.
- For the cache itself, for example Caffeine, set `maximumSize` and `expireAfterWrite` instead of soft references.
- For non-suspending code, `ConcurrentHashMap.computeIfAbsent` is enough.

## 17.7 Catching errors in suspending code

**Problem:** `runCatching` also catches `CancellationException`. The coroutine then continues although it was cancelled.

```kotlin
suspend fun <T> suspendRunCatching(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
```

**Remember**
- A timeout from `withTimeout` is also a `CancellationException` and is passed on here. If a timeout is an expected result, use `withTimeoutOrNull`.
- **A time limit inside a worker is dangerous.** `launch` and `async` treat every `CancellationException` as a regular end. The worker disappears, nobody gets a message, and the item is missing. With ten items, one of which ran into its limit, nine results arrived and the program reported success (tested).

Work that is handed to another coroutine therefore needs a clear distinction: was I cancelled, or has the work failed?

```kotlin
class WorkCancelled(cause: CancellationException) : RuntimeException("Work was cancelled: ${cause.message}", cause)

suspend fun <T> attempt(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive() // the caller itself was cancelled
        Result.failure(if (e is CancellationException) WorkCancelled(e) else e)
    }
```

[17.9](#179-retry-with-a-limit), [17.10](#1710-bounded-processing) and [17.22](#1722-failures-with-async) to [17.24](#1724-first-answer-wins) use it. **Code:** [Attempt.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/parallel/Attempt.kt)

**Callback:** `attempt` also solves the callback problem. The callback runs outside the `try`, so an exception inside it does not trigger a second call:

```kotlin
fun <T> CoroutineScope.launchWithCallback(
    callback: (Result<T>) -> Unit,
    body: suspend () -> T,
): Job = launch {
    val result = attempt(body)
    callback(result) // outside the try: called at most once
}
```

After a cancellation of the coroutine itself the callback is not called. Document this for the caller.

## 17.8 Callback API as Flow

**Problem:** `trySend` drops elements when the buffer is full, `cancel(CancellationException(...))` hides the failure.

```kotlin
fun events(api: Api): Flow<String> = callbackFlow {
    val listener = object : Listener {
        override fun onValue(v: String) {
            trySendBlocking(v) // waits for the collector, loses nothing while it is active
        }
        override fun onError(e: Throwable) { close(e) } // the collector sees the real exception
        override fun onCompleted() { close() }
    }
    api.register(listener)
    awaitClose { api.unregister(listener) }
}.flowOn(Dispatchers.IO) // the collector keeps its own thread
```

**Code:** [PaymentFeed.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/events/PaymentFeed.kt) with the mistake next to it. With a slow collector, 65 of 500 values arrived with `trySend`, and nobody was told

**Remember:** `trySendBlocking` blocks the thread of the callback. If that thread must not be blocked, choose deliberately: `conflate()` if only the latest value counts, otherwise a persistent queue.

**Without `flowOn`:** Some interfaces deliver stored values already during `register`. If collector and registration share one thread, `trySendBlocking` waits for a collector that cannot run. With a single thread and 500 values the program stood still (tested). The same happens if the callback itself arrives on the thread of the collector, for example the thread of a user interface. Then collect on another one.

## 17.9 Retry with a limit

**Problem:** Endless or immediate retries keep a struggling service down.

```kotlin
sealed interface Verdict {
    data object GiveUp : Verdict
    data class Again(val notBefore: Duration = Duration.ZERO) : Verdict // time requested by the service
}

class RetryPolicy(
    val maxAttempts: Int = 4,
    val initialDelay: Duration = 200.milliseconds,
    val maxDelay: Duration = 5.seconds,
    val longestWait: Duration = 60.seconds,
) {
    init {
        require(maxAttempts >= 1) { "At least one attempt is needed: $maxAttempts" }
        require(initialDelay.isPositive() && maxDelay >= initialDelay) { "Wrong delays: $initialDelay, $maxDelay" }
        require(longestWait.isPositive()) { "Longest wait must be positive: $longestWait" }
    }
}

suspend fun <T> retrying(policy: RetryPolicy, judge: (Exception) -> Verdict, block: suspend () -> T): T {
    var backoff = policy.initialDelay
    repeat(policy.maxAttempts - 1) {
        val result = attempt(block) // our own cancellation ends the retries, see 17.7
        val failure = result.exceptionOrNull() as? Exception ?: return result.getOrThrow()
        val verdict = judge(failure)
        if (verdict !is Verdict.Again || verdict.notBefore > policy.longestWait) throw failure
        delay(verdict.notBefore + backoff * Random.nextDouble(0.5, 1.0)) // jitter
        backoff = minOf(backoff * 2, policy.maxDelay)
    }
    return attempt(block).getOrThrow() // last attempt, its exception reaches the caller
}
```

**Code:** [Retry.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/retry/Retry.kt), with a report of every retry and the mistake next to it

**Remember**
- Retry only operations that are idempotent (see [8.3](08-integration-and-messaging.md#83-idempotency)). After a timeout it is unknown whether a payment was executed.
- `judge` returns `Again` for connection errors and HTTP 503, and `GiveUp` for validation errors. For the three kinds of failure see [25.15](25-secure-and-reliable-apis.md#2515-limits).
- If the service names a waiting time, never try earlier. If it is too long for the caller, give up at once.
- Retry inside a load that is shared ([17.6](#176-load-a-value-only-once)), not around it at every caller. Otherwise all callers retry on their own.
- A `withTimeout` inside `block` reaches `judge` as `WorkCancelled` from [17.7](#177-catching-errors-in-suspending-code), so it can be retried. Passing on every `CancellationException` would end the retries at the first timeout. And if the last attempt ran into its limit, a surrounding `launch` would end without any message (both tested).
- Retry at one level only. Nested retries multiply.

## 17.10 Bounded processing

**Problem:** `Channel.UNLIMITED` moves an overload into memory until the process fails.

```kotlin
suspend fun <T> processAll(
    source: Flow<T>,
    workers: Int = 8,
    capacity: Int = 100,
    handle: suspend (T) -> Unit,
) {
    require(workers > 0) { "At least one worker is needed: $workers" } // with 0 it would wait forever
    require(capacity >= 0) { "Wrong capacity: $capacity" } // -1 means CONFLATED and drops elements
    coroutineScope {
        val queue = Channel<T>(capacity)
        launch {
            try { source.collect { queue.send(it) } } finally { queue.close() } // send waits when full
        }
        repeat(workers) {
            launch { for (item in queue) attempt { handle(item) }.getOrThrow() } // attempt: see 17.7
        }
    }
}
```

**Remember**
- If one item fails, everything stops. If that is not wanted, handle the error inside `handle` and record the item.
- To limit only the number of concurrent calls, `Semaphore(n)` with `withPermit` is enough. A rate limiter limits calls per period, which is something else.
- After a restart the content is gone. For work that must not be lost, see [17.12](#1712-effects-that-must-happen-exactly-once).

## 17.11 External processes

**Problem:** `Runtime.exec` with a concatenated string splits arguments at spaces and returns before the process ends.

```kotlin
data class ProcessResult(val exitCode: Int, val output: String)

class ProcessRunner(maxParallel: Int, private val charset: Charset = Charsets.UTF_8) {
    private val dispatcher = Dispatchers.IO.limitedParallelism(maxParallel)

    /** Throws [IllegalStateException] after [timeout]. The caller decides what an exit code means. */
    suspend fun run(command: List<String>, timeout: Duration): ProcessResult =
        withContext(dispatcher) {
            val output = Files.createTempFile("process", ".log")
            try {
                val process = ProcessBuilder(command) // argument list, no shell, no concatenation
                    .redirectErrorStream(true)
                    .redirectOutput(output.toFile()) // a full pipe cannot block the process
                    .start()
                try {
                    process.outputStream.close() // no input. A program that reads does not wait for it
                    val finished = runInterruptible {
                        process.waitFor(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                    }
                    check(finished) { "Timeout after $timeout" }
                    // Replaces invalid bytes. Files.readString would throw
                    ProcessResult(process.exitValue(), String(Files.readAllBytes(output), charset))
                } finally {
                    endAll(process)
                }
            } finally {
                Files.deleteIfExists(output)
            }
        }

    private fun endAll(process: Process) {
        // Collect the children first. They are not found any more once the parent has ended
        val all = process.descendants().toList() + process.toHandle()
        all.forEach { it.destroyForcibly() }
        // Windows does not delete a file that is still open, so wait for the end
        CompletableFuture.allOf(*all.map { it.onExit() }.toTypedArray())
            .completeOnTimeout(null, 5, TimeUnit.SECONDS)
            .join()
    }
}
```

**Why it works:** The limit now applies to running processes, because the call waits. Timeout and cancellation both end the process and its children (tested on Linux).

**Remember**
- The output belongs to the result, also when the exit code is not 0. It usually contains the reason.
- Programs on Windows often write in the code page of the console, not in UTF-8. Pass the right `charset`.
- If the command ends normally and leaves a child in the background, that child goes on running.
- The output goes to a file without a size limit. For programs that write a lot, check the free space.

## 17.12 Effects that must happen exactly once

**Problem:** An order, its invoice and its notification started in parallel leave a partial result after a failure. Sending first and marking later sends twice.

**Solution**
1. Store the business change and an outbox entry in the same database transaction.
2. A separate job reads the outbox, sends, and marks the entry afterwards. A crash in between leads to a second delivery, never to a lost one.
3. The receiver stores the message ID in the same transaction as its own effect:

```sql
INSERT INTO processed_message (message_id)
VALUES (:id)
ON CONFLICT DO NOTHING
```

If no row was inserted, the message is a duplicate and is skipped. The syntax is that of PostgreSQL and SQLite (tested with SQLite). Other databases report a violation of the primary key instead. Do not rely on catching this error and continuing: H2 permits it, PostgreSQL rejects every further statement in the same transaction (tested with H2 and PostgreSQL 16).

Steps 1 and 3 belong together in a service that receives and sends. A duplicate check without the outbox loses events, see [23.4](23-workflows-and-events.md#234-publishing-without-losing-events).

**Code:** module `integration`, with a real database in the tests: [BookingService.kt](../integration/src/main/kotlin/ch/typedef/design/integration/booking/BookingService.kt) for step 1, [OutboxPublisher.kt](../integration/src/main/kotlin/ch/typedef/design/integration/outbox/OutboxPublisher.kt) for step 2, [Inbox.kt](../integration/src/main/kotlin/ch/typedef/design/integration/inbox/Inbox.kt) for step 3

**Read:** [8.3](08-integration-and-messaging.md#83-idempotency) and [8.4](08-integration-and-messaging.md#84-outbox-saga-process-manager) for the background

## 17.13 Partial updates

**Problem:** With nullable fields, `null` means either "do not change" or "delete".

```kotlin
sealed interface Change<out T>
data object Keep : Change<Nothing>
data class ChangeTo<out T>(val value: T) : Change<T>

fun <T> Change<T>.applyTo(old: T): T = when (this) {
    Keep -> old
    is ChangeTo -> value
}

data class Customer(val name: String, val note: String?)
data class CustomerPatch(val name: Change<String> = Keep, val note: Change<String?> = Keep)

fun Customer.apply(patch: CustomerPatch) =
    Customer(name = patch.name.applyTo(name), note = patch.note.applyTo(note))
```

**Remember:** For JSON, the mapping must distinguish a missing field from an explicit `null`. This needs a custom deserializer.

## 17.14 Extending a public function

**Problem:** Adding a parameter with a default value removes the old signature from the bytecode. Clients that are not recompiled fail with `NoSuchMethodError` (tested).

```kotlin
@Deprecated("Binary compatibility", level = DeprecationLevel.HIDDEN)
fun send(to: String): String = send(to, urgent = false)

fun send(to: String, urgent: Boolean = false): String = if (urgent) "express to $to" else "to $to"
```

**Why it works:** Old clients still find the old signature, new code sees only the new function.

**Remember**
- Do not publish a `data class` from a library if it may get further properties. Use a normal class with a factory or builder.
- Check the public API in the build with the binary compatibility validation of the Kotlin Gradle plugin.

## 17.15 Annotations and nullability at the Java boundary

**Problem:** Up to Kotlin 2.3 a validation annotation on a constructor property reaches only the parameter. A framework that reads fields ignores it.

```kotlin
class PaymentRequest(
    @field:NotBlank val iban: String,
    @field:Positive val amount: BigDecimal,
)
```

**Solution**
- Always write the target. The result is then the same before and after an upgrade to 2.4. The target was tested with an annotation of our own, not with a validation library.
- Add a test that sends an invalid object and expects the violation.
- In your own Java code, declare packages as `@NullMarked` (JSpecify). Kotlin then reports wrong nullability as an error by default, see [Java interoperability](https://kotlinlang.org/docs/java-interop.html).
- For Java code without annotations, assign to an explicit type at the boundary: `val name: String? = legacy.name`.

## 17.16 Writing XML

**Problem:** A name such as `Meier & Co` in a string template produces invalid XML, and foreign input can add elements.

```kotlin
/** XML 1.0 has no way to write most control characters, not even escaped. */
private fun isXmlCharacter(c: Int): Boolean =
    c == 0x9 || c == 0xA || c == 0xD || c in 0x20..0xD7FF || c in 0xE000..0xFFFD || c in 0x10000..0x10FFFF

fun partyXml(name: String): String {
    require(name.codePoints().allMatch(::isXmlCharacter)) { "Name contains a character that XML does not allow" }
    val out = StringWriter()
    val xml = XMLOutputFactory.newInstance().createXMLStreamWriter(out)
    xml.writeStartElement("Nm")
    xml.writeCharacters(name) // escapes &, < and >
    xml.writeEndElement()
    xml.close()
    return out.toString()
}
```

**Remember:** For payment messages, generate classes from the schema and validate the result against the XSD before sending. The writer only escapes. It writes a control character without complaint, and the receiver rejects the whole file (tested), hence the check.

## 17.17 Change listeners and contracts

**Problem:** A setter that assigns first and then reports `field` passes the new value twice.

```kotlin
class Status(private val onChange: (old: String, new: String) -> Unit) {
    var value: String = "NEW"
        set(new) {
            val old = field
            field = new
            onChange(old, new)
        }
}
```

This is not thread-safe, and neither is `Delegates.observable`. For state shared between coroutines use `MutableStateFlow`.

**Contracts:** Write a `contract` only if the function calls the lambda directly, every time and before it returns. If the call happens later, for example in a timer, leave the contract out and return the first value normally instead.

## 17.18 Enforcing the rules in the build

| Rule | Tool |
|---|---|
| Dependencies between layers | ArchUnit or Konsist test, see [3.5](03-boundaries-and-coupling.md#35-keeping-boundaries-intact) |
| Forbidden calls, such as `runCatching` in suspending code or `Runtime.exec` | detekt `ForbiddenMethodCall`, or a rule of your own |
| Unused results | Kotlin 2.5 compiler, see [17.2](#172-do-not-lose-results) |
| Public API of a library | Binary compatibility validation, see [17.14](#1714-extending-a-public-function) |
| Concurrency | A test that starts many coroutines on `Dispatchers.Default` and checks the final result |

Example for a layer rule with ArchUnit (not run here):

```kotlin
@AnalyzeClasses(packages = ["ch.example.payment"])
class ArchitectureTest {
    @ArchTest
    val domainIsIndependent: ArchRule = noClasses()
        .that().resideInAPackage("..domain..")
        .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
}
```

**Introduction in existing code:** Create a detekt baseline once with `./gradlew detektBaseline`, commit it, let only new findings fail the build, and shorten the baseline step by step. For custom rules, start with detekt 2, because its rule API differs from the one in KtAdvanced.

## 17.19 GoF patterns in short form

The module `patterns-gof` contains Strategy, Decorator and State in the classic and the Kotlin form with tests, see section [18](18-example-project.md). All snippets were run with Kotlin 2.5.

**Strategy:** a function type instead of an interface with classes.

```kotlin
typealias FeeRule = (amount: BigDecimal) -> BigDecimal

fun fixed(fee: BigDecimal): FeeRule = { fee }

fun percent(rate: BigDecimal, minimum: BigDecimal): FeeRule = { amount ->
    (amount * rate).setScale(2, RoundingMode.HALF_UP).max(minimum)
}
```

Keep the interface if a strategy has several operations, needs a name for logging or configuration, or is implemented in Java.

**Code:** [classic](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/strategy/classic/FeeStrategy.kt) | [Kotlin](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/strategy/kotlin/FeeRule.kt)

**Decorator:** `by` writes the forwarding.

```kotlin
interface PaymentSender {
    fun send(amount: BigDecimal)
    fun sendAll(amounts: List<BigDecimal>) = amounts.forEach { send(it) }
}

class LimitedSender(
    private val inner: PaymentSender,
    private val limit: BigDecimal,
) : PaymentSender by inner {
    override fun send(amount: BigDecimal) {
        requireAllowed(amount)
        inner.send(amount)
    }

    // Without this override, sendAll would run inside "inner" and skip the limit
    override fun sendAll(amounts: List<BigDecimal>) {
        amounts.forEach(::requireAllowed) // all of them first, otherwise half of the batch is already sent
        inner.sendAll(amounts)
    }

    private fun requireAllowed(amount: BigDecimal) {
        require(amount.signum() > 0 && amount <= limit) { "Amount is not positive or exceeds the limit" }
    }
}
```

```mermaid
sequenceDiagram
    participant C as Caller
    participant L as Decorator without sendAll
    participant I as Inner sender
    C->>L: send(500)
    L-->>C: limit exceeded
    C->>L: sendAll(500)
    L->>I: sendAll(500), forwarded by "by"
    I->>I: send(500) on itself
    Note over L,I: the limit check is skipped
```

Trap: `by` only forwards. In real delegation as described in GoF 1.6, the delegate knows the original receiver and calls back to it. In Kotlin it does not. `by` forwards every member that is not overridden. A decorator that checks only `send` lets `sendAll` bypass the limit (tested). For every new member of the interface, check all decorators. For security checks, forward explicitly instead of using `by`.

- **Classic form is safer here:** a decorator without `by` that does not override `sendAll` inherits the default from the interface. That default calls `send` of the decorator, so the check applies.
- **Test each decorator alone.** In a chain, an outer decorator can split the batch into single calls and hide that the check is missing inside. This happened in the first version of our own test.

**Code:** [classic](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/decorator/classic/SenderDecorators.kt) | [Kotlin](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/decorator/kotlin/SenderDecorators.kt) | [bypass as a test](../patterns-gof/src/test/kotlin/ch/typedef/design/patterns/gof/decorator/kotlin/SenderDecoratorsTest.kt)

**State:** each state is a type and offers only the transitions that are allowed.

```mermaid
stateDiagram-v2
    [*] --> Entered
    Entered --> Released: release
    Released --> Executed: execute
    Entered --> Cancelled: cancel
    Released --> Cancelled: cancel
    Executed --> [*]
    Cancelled --> [*]
```

```kotlin
sealed interface PaymentOrder {
    val id: String

    data class Entered(override val id: String) : PaymentOrder {
        fun release(by: String) = Released(id, by)
        fun cancel() = Cancelled(id)
    }

    data class Released(override val id: String, val releasedBy: String) : PaymentOrder {
        fun execute(at: Instant) = Executed(id, at)
        fun cancel() = Cancelled(id)
    }

    data class Executed(override val id: String, val at: Instant) : PaymentOrder
    data class Cancelled(override val id: String) : PaymentOrder
}
```

`Entered(...).execute(...)` does not compile (tested). The classic form is better if states come from configuration or if the caller only knows the general type, for example after loading from the database. Then a `when` decides, and a forbidden transition is a normal error result.

**Code:** [classic](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/state/classic/PaymentOrder.kt) | [Kotlin](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/state/kotlin/PaymentOrder.kt), with `releaseOrNull` and similar functions for callers that know only the general type

**Composite and Visitor:** a sealed type and one function per operation.

```kotlin
sealed interface Position
data class Booking(val amount: BigDecimal) : Position
data class Group(val name: String, val items: List<Position>) : Position

fun Position.total(): BigDecimal = when (this) {
    is Booking -> amount
    is Group -> items.fold(BigDecimal.ZERO) { sum, item -> sum + item.total() }
}

fun Position.count(): Int = when (this) {
    is Booking -> 1
    is Group -> items.sumOf { it.count() }
}
```

A new operation is a new function. A new subtype produces compile errors in every `when` without `else`, exactly where a decision is needed. The classic visitor remains useful if other modules have to add their own types.

**Chain of Responsibility:** a list instead of linked handlers.

```kotlin
fun interface Handler {
    fun handle(country: String): String? // null: not responsible
}

fun route(handlers: List<Handler>, country: String): String =
    handlers.firstNotNullOfOrNull { it.handle(country) }
        ?: error("No handler for $country")
```

The order is visible in one place, and the unhandled case is explicit.

**Template Method:** the fixed procedure is a function, the variable steps are parameters.

```kotlin
fun <T> importFile(
    lines: Sequence<String>,
    parse: (String) -> T,
    store: (List<T>) -> Unit,
    onSkipped: (String) -> Unit = {}, // hook with a default
) {
    val (used, skipped) = lines.partition { it.isNotBlank() && !it.startsWith("#") }
    skipped.forEach(onSkipped)
    store(used.map(parse))
}
```

**Prototype:** `copy()` is shallow. A mutable list inside is shared between original and copy (tested). Use immutable properties only.

## 17.20 Singleton and double-checked locking

Singleton looks like the simplest pattern. It is one of the harder ones as soon as several threads are involved, because creating an object, publishing its reference and reading it are separate steps.

```mermaid
sequenceDiagram
    participant A as Thread A
    participant S as Unprotected singleton
    participant B as Thread B
    A->>S: instance == null?
    S-->>A: yes
    B->>S: instance == null?
    S-->>B: yes
    A->>S: create and store instance 1
    B->>S: create and store instance 2
    Note over A,B: two instances, instance 1 is overwritten
```

**Two problems, often mixed up:** "only one instance exists" is often needed. "Everyone can reach it globally" causes the damage: hidden dependencies and tests that affect each other.

**Default:** create one instance in the composition root and pass it in. This is eager, needs no lock, and tests use their own instance. How to test one that already exists: [22.8](22-kinds-of-tests.md#228-testing-a-singleton).

### What Kotlin does

| Form | Created when | How threads are handled |
|---|---|---|
| `object` | On first use | JVM class initialization. The instance is a `static final` field, set in the static initializer |
| `companion object` | When the enclosing class is initialized, for example by its first constructor call, even if the companion is not used (tested) | Same mechanism, on the enclosing class |
| `const val` in either | Never triggers the initialization (tested) | Constant, copied into the calling code |
| `by lazy` | On first access to the property | Double-checked locking: volatile field and `synchronized` (seen in the bytecode of `SynchronizedLazyImpl`) |
| `lazy(PUBLICATION)` | On first access | No lock. Several threads may create, one result wins (tested: 32 created, 1 used) |
| `lazy(NONE)` | On first access | No protection |

**Locking of `object`:** the JVM has one initialization lock per class. The first thread runs the initializer, the others wait. Afterwards everyone sees the finished object. Once the class is initialized, the JVM may drop the check entirely, so later access costs practically nothing. This is guaranteed by the Java Language Specification, not only by the implementation.

**Pitfalls**
- Only the creation is protected, not the content:

```kotlin
object RequestCounter {
    private val count = AtomicInteger() // "object" protects only the creation
    fun next(): Int = count.incrementAndGet()
}
```

  With a plain `var` instead of `AtomicInteger`, 800,000 calls from 8 threads gave only about 767,000 (tested).
- **Deadlock during initialization:** if `object A` uses `B` in its `init` and `B` uses `A`, two threads can block each other forever. `findDeadlockedThreads` reports nothing, and the thread dump shows both as `RUNNABLE` (tested). Look for `<clinit>` in the stack.

  ```mermaid
  sequenceDiagram
      participant T1 as Thread 1
      participant A as object A
      participant B as object B
      participant T2 as Thread 2
      T1->>A: starts to initialize A
      T2->>B: starts to initialize B
      T1->>B: needs B, waits for thread 2
      T2->>A: needs A, waits for thread 1
      Note over T1,T2: both wait forever
  ```

- In a single thread the same cycle does not block, but one of the two sees `null` in a property declared as non-null.
- If `init` fails once, every later access throws `NoClassDefFoundError`. `by lazy` tries again (tested).
- No slow work, such as opening connections, in `init`: all other threads wait without a time limit.
- `init` cannot suspend. For suspending creation see [17.6](#176-load-a-value-only-once).

### Eager or lazy

| | Eager | Lazy |
|---|---|---|
| Kotlin | Composition root, plain `val` | `object`, `by lazy` |
| Errors appear | At startup | At the first request |
| Threads | No problem, created before other threads start | Needs protection on every access path |
| Right for | Almost everything in a service: configuration, pools, clients | Expensive objects that are often not needed, command line tools |

`object` is lazy as a whole, but its properties are eager within it. If only one property is expensive, make that one `by lazy`.

### Double-checked locking

The first check avoids the lock after creation, the second prevents a double creation.

```mermaid
flowchart TB
    call(["get()"]):::start --> first{"instance set?<br/>volatile read"}:::decision
    first -- yes --> ret["Return instance"]:::done
    first -- no --> lock["Take the lock,<br/>wait if necessary"]:::fallback
    lock --> second{"instance set<br/>in the meantime?"}:::decision
    second -- yes --> ret
    second -- no --> create["Create the object,<br/>volatile write"]:::step --> ret

    classDef start fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef step fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef decision fill:#fef9c3,stroke:#ca8a04,color:#713f12
    classDef fallback fill:#ffedd5,stroke:#ea580c,color:#7c2d12
    classDef done fill:#f1f5f9,stroke:#475569,color:#0f172a
```

```kotlin
class ConnectionHolder(private val create: () -> Connection) {
    @Volatile
    private var instance: Connection? = null

    fun get(): Connection =
        instance ?: synchronized(this) {
            instance ?: create().also { instance = it }
        }
}
```

Without `@Volatile`, another thread can see the reference before the fields of the object are written. The error is rare and depends on processor and JIT, so a passing test proves nothing. Write this yourself only if `by lazy` is not enough, for example to reset the value.

**Code:** [unprotected](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/singleton/classic/UnprotectedHolder.kt) | [by lazy](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/singleton/kotlin/LazyHolder.kt) | [double-checked locking](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/singleton/kotlin/DoubleCheckedHolder.kt) | [object with a counter](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/singleton/kotlin/RequestCounter.kt) | [composition root](../di/src/main/kotlin/ch/typedef/design/di/CompositionRoot.kt), the recommended form

### Comparison with C++

**Why it was a problem:** before C++11 the language did not know threads. Creating an object consists of allocating memory, running the constructor and storing the pointer. The compiler and the processor were allowed to store the pointer before the constructor had finished, or to optimize away helper variables and flags that were meant to prevent this.

**`volatile` was not the solution:** in C++ it concerns the compiler and access to hardware, not the order between threads. Some compilers gave additional guarantees, but not the standard. In Java and Kotlin, `volatile` does define this order (since Java 5). Same word, different meaning.

**Solved with C++11, not C++17:** C++11 brought a memory model, `std::atomic`, `std::call_once`, and the guarantee that a local `static` is initialized exactly once. C++17 added `inline` variables, which only make global instances in headers easier.

```cpp
class Settings {
public:
    static Settings& instance() {
        static Settings s; // since C++11: exactly once, other threads wait
        return s;
    }
    int value = 42;
};
```

Double-checked locking is also correct since C++11, but rarely worth writing:

```cpp
class Registry {
public:
    static Registry& instance() {
        Registry* p = ptr.load(std::memory_order_acquire);
        if (!p) {
            std::lock_guard<std::mutex> lock(mutex);
            p = ptr.load(std::memory_order_relaxed);
            if (!p) {
                p = new Registry;
                ptr.store(p, std::memory_order_release);
            }
        }
        return *p;
    }
    int value = 42;
private:
    static std::atomic<Registry*> ptr;
    static std::mutex mutex;
};
```

ThreadSanitizer reported a data race for the variant with `volatile` in 20 of 20 runs, and none for the two variants above (GCC, C++11).

**The solutions in C++**

| Solution | Solves | Leaves open |
|---|---|---|
| Lock on every access | Creation | Cost per access, usually smaller than feared |
| Double-checked locking | Creation without a lock later on | Correct only with atomics |
| Local `static` (Meyers singleton) | Creation, since C++11 | Order of destruction |
| Eager, before threads start | Creation | Order between source files |
| Phoenix singleton | Access after destruction: the object is created again | State is lost, and it is a second instance |
| Singleton with longevity | Order of destruction by priority | Priorities must be maintained by hand |
| Never destroy | Access after destruction | Resources are not released |

The last four rows show the second half of the problem: not the creation but the end of life. The Phoenix singleton does not solve the race during creation.

**Kotlin compared with C++**

| Aspect | Kotlin on the JVM | C++ |
|---|---|---|
| Safe creation | `object`, one word | Local `static`, since C++11 |
| Access after destruction | Not possible, the garbage collector keeps the object | Possible, undefined behavior |
| Defined end | None. Connections and buffers must be closed by the owner | Destructor, with the order problem |
| Cycle during creation | Blocks, or shows `null` | Undefined behavior |
| Uniqueness | Per class loader | Per process, with care for shared libraries |

**Lifetime on the JVM:** a global `object` has no closing order. The composition root closes objects in reverse order of creation.

**Serialization** creates a second instance of an `object`, also of a `data object` (tested). If it must be serializable:

```kotlin
object Registry : Serializable {
    private fun readResolve(): Any = Registry
}
```

**Read:** ModernCpp ch. 6 (6.4-6.8 lifetime, 6.9 threads) | POSA2 ch. 4 (Double-Checked Locking Optimization) | JCIP ch. 16 (safe publication) | DI-PPP ch. 8 (lifetime)

**Sources:** [Java Language Specification 12.4](https://docs.oracle.com/javase/specs/jls/se25/html/jls-12.html) | [Kotlin object declarations](https://kotlinlang.org/docs/object-declarations.html) | [cppreference: static block variables](https://en.cppreference.com/w/cpp/language/storage_duration) | [Meyers, Alexandrescu: C++ and the Perils of Double-Checked Locking](https://www-acc.gsi.de/data/singleton.pdf) | [Double-Checked Locking is Broken (Java)](https://www.cs.umd.edu/~pugh/java/memoryModel/DoubleCheckedLocking.html)

## 17.21 Patterns with coroutines

Which patterns benefit is listed in [6.8](06-patterns.md#68-patterns-and-coroutines).

**Observer with StateFlow**

```kotlin
enum class Status { ENTERED, RELEASED, EXECUTED }

class OrderStatus {
    private val current = MutableStateFlow(Status.ENTERED)
    val status: StateFlow<Status> = current.asStateFlow()

    fun changeTo(next: Status) { current.value = next }
}
```

| Aspect | Classic listener list | `StateFlow` |
|---|---|---|
| Failing observer | Stops the following observers and hits the caller (tested) | Affects only its own coroutine, if the scope uses a `SupervisorJob` (tested) |
| Slow observer | Slows down the caller | Skips intermediate values, always gets the latest (tested) |
| Unsubscribing | By hand, easily forgotten | Ends with the scope |
| Late observer | Misses the current state | Receives it immediately |

- `changeTo` accepts every change, also back from executed to entered. Which changes are allowed is the job of the State pattern in [17.19](#1719-gof-patterns-in-short-form).
- `StateFlow` is wrong if every change counts, for example for an audit log or bookings. Use a channel, or a table if nothing may be lost.
- The classic form remains good for a synchronous reaction within the same transaction, and for Java callers.

**Code:** [classic](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/observer/classic/ObservableStatus.kt) | [StateFlow](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/observer/coroutines/StatusFlow.kt)

**Decorator around a remote call**

```kotlin
fun interface Sender { suspend fun send(amount: BigDecimal): String }

fun Sender.withTimeLimit(limit: Duration) = Sender { amount ->
    withTimeoutOrNull(limit) { send(amount) } ?: "UNKNOWN" // the payment may have been executed
}
```

A timeout does not mean "not executed". For payments the result is unknown and has to be clarified, see [17.12](#1712-effects-that-must-happen-exactly-once).

The limit works only if the inner sender suspends. A call that blocks its thread is not interrupted.

**Code:** [SuspendingSender.kt](../patterns-gof/src/main/kotlin/ch/typedef/design/patterns/gof/decorator/coroutines/SuspendingSender.kt)

## 17.22 Failures with async

**Problem:** A failure in `async` goes two ways: to the caller of `await`, and to the scope. Which one counts depends on the scope.

| Situation | Result (tested) |
|---|---|
| `async` in `coroutineScope`, `await` inside `try`/`catch` | The scope fails anyway and cancels the siblings |
| `async` in `coroutineScope`, never awaited | The scope fails |
| `async` in `supervisorScope`, `await` inside `try`/`catch` | Handled. The siblings go on |
| `async` in `supervisorScope`, never awaited | **The failure disappears silently** |
| Failure handled inside the `async` | Nothing leaves it. Works in every scope |

**Rule:** Is the result necessary? Then `coroutineScope`, and let it fail. Is it optional? Then handle the failure inside the `async`:

```kotlin
suspend fun <T> optional(block: suspend () -> T): T? =
    try {
        block()
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive() // our own cancellation is not a failure of the block
        null
    }

suspend fun <A, B> required(first: suspend () -> A, second: suspend () -> B): Pair<A, B?> =
    coroutineScope {
        val a = async { attempt(first).getOrThrow() } // a time limit inside is a failure, see 17.7
        val b = async { optional(second) }
        a.await() to b.await()
    }
```

**Code:** [AccountPage.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/parallel/AccountPage.kt) with the mistake next to it | [Attempt.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/parallel/Attempt.kt)

**Remember**
- Use `launch` if there is no result. A failure in `launch` is not silent, with one exception: a time limit inside, see [17.7](#177-catching-errors-in-suspending-code).
- `null` hides the reason. Log it, or return a result type if the caller has to distinguish.
- `optional` also turns a time limit inside `block` into `null`. `suspendRunCatching` in [17.7](#177-catching-errors-in-suspending-code) passes it on. Choose deliberately.
- `withTimeout` inside the `try`: the exception can be caught and the coroutine stays active. `withTimeout` around a function that swallows cancellation: the function continues with wrong data until it suspends again (tested).
- A suspending function that returns a `Deferred` from `coroutineScope` has already waited for it, see [20.3](20-review-exercises.md#203-three-calls-in-parallel).

## 17.23 Pipeline, fan-out and fan-in

**Terms:** A pipeline connects stages, each works on the output of the one before. Fan-out: several workers take from one source. Fan-in: several workers deliver to one receiver.

**Problem:** With channels built by hand, someone has to close each one and cancel each stage. Two typical results, both tested: the program waits forever for a result channel that nobody closes. Or the last stage is cancelled, the first stage still wants to send, and the surrounding scope never ends.

With `Flow` both are solved by the library:

```kotlin
fun <T, R> Flow<T>.mapParallel(workers: Int, transform: suspend (T) -> R): Flow<R> {
    require(workers > 0) { "At least one worker is needed" }
    val source = this
    return channelFlow {
        val work = source.produceIn(this)                    // closes when the source ends
        repeat(workers) {
            launch { for (item in work) send(attempt { transform(item) }.getOrThrow()) } // fan-out and fan-in
        }
    }                                                        // closes when all workers have finished
}
```

A pipeline is then a chain of functions:

```kotlin
suspend fun importAll(
    lines: Flow<String>,
    parse: (String) -> Int,
    check: suspend (Int) -> Boolean,
): Int = lines
    .map { parse(it) }
    .mapParallel(workers = 8) { it to check(it) }
    .filter { (_, valid) -> valid }
    .count()
```

| Property | Behaviour (tested) |
|---|---|
| Order | Results arrive in the order of completion. Carry a number or key if the order matters |
| Failure in one item | Stops everything and reaches the collector |
| One item exceeds its own time limit | The same, as `WorkCancelled`. Without `attempt` from [17.7](#177-catching-errors-in-suspending-code) the item was missing without a message |
| Collector ends early, for example `take(3)` | Source and workers are cancelled |
| Slow collector | Workers wait, the source waits. The buffers are limited: with the default size, 152 elements had been taken from an endless source when 20 were processed |

**Code:** [ParallelMap.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/parallel/ParallelMap.kt) with the mistake next to it

**Remember**
- `flatMapMerge(concurrency = n)` does the same and is marked as experimental in the version tested.
- Do not split a pipeline into coroutines for each stage by default. A stage that only calculates costs more for handing over than for working.
- Payments of the same account must not overtake each other. Then distribute by key: one worker per group of accounts, not one common queue.
- Everything is in memory. After a crash the items are gone, see [17.12](#1712-effects-that-must-happen-exactly-once).
- Without results, `processAll` in [17.10](#1710-bounded-processing) is enough.

**Read:** KtPatterns ch. 8 for the idea and the pictures, not for the implementation

## 17.24 First answer wins

**Problem:** Two sources deliver the same information, the faster one is wanted. `select` alone picks the first event. It neither cancels the loser nor handles a first event that is a failure. Both tested: the program does not end, and a quick failure defeats a good but slower answer.

```kotlin
suspend fun <T> firstSuccess(vararg sources: suspend () -> T): T = coroutineScope {
    require(sources.isNotEmpty()) { "At least one source is needed" }
    val results = Channel<Result<T>>(sources.size)
    for (source in sources) launch { results.send(attempt(source)) }

    val failures = mutableListOf<Throwable>()
    repeat(sources.size) {
        results.receive()
            .onSuccess { value ->
                coroutineContext.cancelChildren() // the others are no longer needed
                return@coroutineScope value
            }
            .onFailure { failures += it }
    }
    val first = failures.first()
    failures.filter { it !== first }.forEach(first::addSuppressed) // an exception must not suppress itself
    throw first
}
```

`attempt` is the function from [17.7](#177-catching-errors-in-suspending-code).

**Code:** [FirstSuccess.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/parallel/FirstSuccess.kt) with the mistake next to it

**Remember**
- Only for reading. Never for a payment: the loser may already have been executed when it is cancelled.
- A loser that blocks its thread is not cancelled, and `coroutineScope` waits for it. The answer then takes as long as the slowest source (tested).
- It multiplies the load, and it does so most when the systems are already slow. It is not load balancing. A gentler form starts the second request only if the first has not answered after a while (hedged request).
- With assertions enabled, as in tests, coroutines throw a copy of an exception to improve the stack trace. The suppressed exceptions are then at its `cause` (found by a test).
- If the sources may disagree, "fastest" is the wrong rule. Decide which one is right.

## 17.25 Events that must arrive

**Problem:** "Payment released" should be shown or processed exactly once. The kind of flow decides what gets lost.

| Means | Without a receiver | Several receivers | After a crash |
|---|---|---|---|
| `SharedFlow` without replay | Lost (tested) | Each gets it | Lost |
| `StateFlow` | Only the latest value remains | Each gets the latest | Lost |
| `Channel` | Waits, or stays in the buffer (tested) | **Only one of them gets it** (tested) | Lost |
| Table or outbox | Stays | Each with its own mark | Stays |

**Remember**
- For a message on a screen, model it as state: the state contains the message, and the screen confirms that it was shown. Then nothing depends on the right moment.
- `Channel` with `receiveAsFlow()` is fine for exactly one receiver. If the receiver is cancelled between receiving and processing, the element is gone.
- Bookings, notifications to customers and audit entries belong in a table, see [17.12](#1712-effects-that-must-happen-exactly-once) and [8.4](08-integration-and-messaging.md#84-outbox-saga-process-manager).

## 17.26 Rollback unless committed: C++ and Kotlin

**Problem:** Between the first change and the commit, anything can happen: an exception, an early `return`, a forgotten branch. Losing control must never lead to a commit.

**Rule:** Rollback is the normal case, the commit is the explicit exception. In C++ the destructor does this, in Kotlin `close()` together with `use`.

**C++**

```cpp
class Transaction {
public:
    explicit Transaction(Connection& connection) : connection_(connection) {
        connection_.set_auto_commit(false);
    }

    ~Transaction() {
        if (committed_) return;
        try {
            connection_.rollback();
        } catch (const std::exception& e) { // an exception must not leave a destructor
            std::clog << "Rollback failed: " << e.what() << '\n';
        }
    }

    Transaction(const Transaction&) = delete;
    Transaction& operator=(const Transaction&) = delete;

    void commit() {
        connection_.commit();
        committed_ = true; // not reached if the commit fails, then the destructor rolls back
    }

private:
    Connection& connection_;
    bool committed_ = false;
};
```

```cpp
{
    Transaction transaction(connection);
    debit(connection, booking);
    outbox.add(connection, event);
    transaction.commit(); // not reached: the destructor rolls back
}
```

With a smart pointer whose deleter does not delete but rolls back:

```cpp
struct Rollback {
    void operator()(Connection* connection) const noexcept {
        try {
            connection->rollback();
        } catch (const std::exception& e) {
            std::clog << "Rollback failed: " << e.what() << '\n';
        }
    }
};
```

```cpp
connection.set_auto_commit(false);
std::unique_ptr<Connection, Rollback> guard(&connection);
debit(connection, booking);
outbox.add(connection, event);
connection.commit();
guard.release(); // committed, nothing to roll back any more
```

**Kotlin**

```kotlin
class Transaction(dataSource: DataSource) : AutoCloseable {
    private val open: Connection = dataSource.connection
    private var finished = false

    init {
        try {
            open.autoCommit = false
        } catch (e: Throwable) {
            open.use { throw e } // nobody has the object yet, so nobody else can close the connection
        }
    }

    val connection: Connection
        get() {
            check(!finished) { "Transaction is finished" }
            return open
        }

    fun commit() {
        connection.commit()
        finished = true // not reached if the commit fails, then close() rolls back
    }

    override fun close() {
        open.use {
            if (!finished) {
                finished = true
                it.rollback()
            }
        }
    }
}
```

```kotlin
Transaction(dataSource).use { transaction ->
    debit(transaction.connection, booking)
    outbox.add(transaction.connection, event)
    transaction.commit() // not reached: close() rolls back
} // close() is called here, no matter how the block is left. See the table below
```

**Is `close()` guaranteed at the closing brace?** Yes, as long as the program continues to run. `use` is an ordinary function with `try` and `finally` inside.

| How the block is left | `close()` | Result |
|---|---|---|
| Last line reached | Called | Committed if `commit()` was called, otherwise rolled back |
| `return`, `break`, `continue` | Called | The same |
| Exception, also an `Error` such as `OutOfMemoryError` | Called, then the exception goes on | Rolled back |
| Interrupt of a waiting thread | Called, because it is an exception | Rolled back |
| `System.exit()`, process killed, power failure | **Not called** | The database notices the lost connection and rolls back |
| The block never ends, for example an endless wait | **Not called** | The transaction stays open and keeps its locks. Only a time limit helps |
| Object created without `use` | **Not called** | The same. The connection is missing until the program ends |

Run by us, except for the power failure and the endless wait. That the database rolls back was tested by ending a process with an open transaction on PostgreSQL 16.

If the network fails, the database may notice the lost connection only much later. Until then the locks remain. Set time limits for idle transactions in the database as well.

**As a function, the usual form in Kotlin**

```kotlin
fun <T> DataSource.transaction(work: (Connection) -> T): T =
    Transaction(this).use { transaction ->
        work(transaction.connection).also { transaction.commit() }
    }
```

Nobody can forget `use` or `commit` here. The function is not `inline` on purpose: otherwise a `return` inside the block would skip the commit.

**Code:** [Transaction.kt](../integration/src/main/kotlin/ch/typedef/design/integration/jdbc/Transaction.kt) | [Transactions.kt](../integration/src/main/kotlin/ch/typedef/design/integration/jdbc/Transactions.kt)

| | C++ | Kotlin |
|---|---|---|
| Runs at the end of the scope | Always, for local objects | Only with `use`. The compiler does not demand it |
| Failure while cleaning up | Must not leave the destructor, otherwise the program ends. It can only be logged | Attached to the first exception with `addSuppressed` |
| Who can forget it | Hardly anybody | Everybody, unless a function hides the class |

**Remember**
- **Do not commit in a destructor or in `close()`.** A commit can fail, and a destructor cannot report this. It would also have to find out whether it runs because of an exception. And nobody expects that cleaning up stores something.
- **Switch off auto-commit before the first statement.** JDBC switches it on for new connections. Each statement is then stored at once, and there is nothing left to roll back. With a connection pool, switch it off there, for HikariCP with `autoCommit=false`.
- **Switching it off is not enough.** What `Connection.close()` does with an open transaction is not defined by JDBC. H2 and PostgreSQL roll back (tested). The manual of Oracle 9i describes an implicit commit, precisely when auto-commit is off. Therefore roll back explicitly.
- Without auto-commit, reading opens a transaction too. End it as well.
- In some databases, for example Oracle, statements such as `CREATE` commit on their own.
- The same form fits everything that has to be undone or released: files with `use`, locks with `withLock`, temporary directories with a small class of your own.

The C++ code was compiled with GCC 13 and Clang 18 as C++17 and run against a connection that records its calls. The Kotlin code was run with H2.

**See:** [23.4](23-workflows-and-events.md#234-publishing-without-losing-events) for the transaction with an outbox

---

[Project](../README.md) | [Overview](README.md)
