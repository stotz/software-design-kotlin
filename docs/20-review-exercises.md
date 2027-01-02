# 20. Review exercises

[Project](../README.md) | [Overview](README.md)

Ten short code reviews. Every piece of code compiles without errors, runs, and is wrong. Most of it would pass a test that covers only the normal case.

**How to use it**

1. Read the code and the situation. Write down what goes wrong, and when.
2. Think of a test that would fail.
3. Only then open the solution.

The behaviour described in the solutions was reproduced with Kotlin 2.5 and coroutines 1.8 on JVM 21, the corrected version as well. Imports are omitted. `Duration` is `kotlin.time.Duration`.

| Exercise | Situation |
|---|---|
| [20.1](#201-a-batch-with-a-limit) | A batch with a limit |
| [20.2](#202-a-poller-that-survives-errors) | A poller that survives errors |
| [20.3](#203-three-calls-in-parallel) | Three calls in parallel |
| [20.4](#204-counting-with-a-decorator) | Counting with a decorator |
| [20.5](#205-workers-and-a-result-channel) | Workers and a result channel |
| [20.6](#206-an-optional-rate) | An optional rate |
| [20.7](#207-a-nightly-run-with-a-thread-pool) | A nightly run with a thread pool |
| [20.8](#208-a-time-limit-for-an-old-library) | A time limit for an old library |
| [20.9](#209-open-payments-on-a-screen) | Open payments on a screen |
| [20.10](#2010-one-more-try) | One more try |

## 20.1 A batch with a limit

A clearing file may contain at most `capacity` payments.

```kotlin
class Batch(private val capacity: Int) {
    private val ids = mutableListOf<String>()
    val size: Int get() = ids.size

    fun add(id: String): Boolean {
        if (ids.size <= capacity) {
            ids.add(id)
            return true
        }
        return false
    }
}
```

<details>
<summary>Solution</summary>

**Wrong:** The check looks at the size before adding. With `capacity = 1` two payments fit. Every batch can be one too large.

**Test that finds it:** Fill to the limit, add one more, expect `false`. Tests with one payment and capacity 100 find nothing.

```kotlin
class Batch(private val capacity: Int) {
    init { require(capacity > 0) { "Capacity must be positive, was $capacity" } }

    private val ids = mutableListOf<String>()
    val size: Int get() = ids.size

    fun add(id: String): Boolean = if (ids.size < capacity) ids.add(id) else false
}
```

**Remember:** For every limit, test the value below, the limit itself and the value above. Limits in words ("at most", "less than") should be compared with the operator one by one.

**Read:** UnitTest ch. 4 | [11.2](11-testing-and-tdd.md)

</details>

## 20.2 A poller that survives errors

The job must continue when a single query fails.

```kotlin
suspend fun poll(interval: Duration, query: suspend () -> Unit) {
    while (true) {
        try {
            query()
            delay(interval)
        } catch (e: Exception) {
            println("Query failed, trying again: ${e.message}")
        }
    }
}
```

<details>
<summary>Solution</summary>

**Wrong, first:** Cancelling also arrives as an exception. The loop catches it and goes on. The coroutine cannot be stopped. Because `delay` fails at once in a cancelled coroutine, the loop then runs at full speed and fills the log. A shutdown that waits for it hangs.

**Wrong, second:** When `query` fails, `delay` is skipped. A service that is down is called in a tight loop.

**Test that finds it:** Cancel the job and expect that it ends within a time limit.

```kotlin
suspend fun poll(interval: Duration, query: suspend () -> Unit) {
    while (true) {
        try {
            query()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive() // cancelled: leave, do not log
            println("Query failed, trying again: ${e.message}")
        }
        delay(interval)
    }
}
```

**Remember:** `ensureActive()` in the `catch` separates "I was cancelled" from "the query ran into its own time limit". A plain `catch (e: CancellationException) { throw e }` would end the poller in the second case too.

**See:** [10.4](10-concurrency.md#104-coroutines-and-structured-concurrency), [17.7](17-kotlin-solutions.md#177-catching-errors-in-suspending-code), [17.9](17-kotlin-solutions.md#179-retry-with-a-limit)

</details>

## 20.3 Three calls in parallel

`balance` takes 200 ms. Three accounts are meant to take 200 ms together.

```kotlin
suspend fun balanceAsync(account: String, balance: suspend (String) -> Long): Deferred<Long> =
    coroutineScope {
        async { balance(account) }
    }

suspend fun total(accounts: List<String>, balance: suspend (String) -> Long): Long =
    accounts.map { balanceAsync(it, balance) }.awaitAll().sum()
```

<details>
<summary>Solution</summary>

**Wrong:** `coroutineScope` returns only when all its children have finished. The `Deferred` is already complete when the caller receives it. The calls run one after the other: about 600 ms instead of 200 ms. The result is correct, so only a measurement shows the mistake.

**Test that finds it:** `runTest` with `delay` in the fake and a check of `currentTime`.

```kotlin
suspend fun total(accounts: List<String>, balance: suspend (String) -> Long): Long =
    coroutineScope {
        accounts.map { async { balance(it) } }.awaitAll().sum()
    }
```

**Remember**
- One scope around the whole parallel work, `async` directly inside it.
- A function should either suspend and return the value, or be an extension of `CoroutineScope` and return a `Deferred`. A suspending function that returns a `Deferred` is almost always a mistake.
- Limit the number of calls if the list can be long, see [17.10](17-kotlin-solutions.md#1710-bounded-processing).

</details>

## 20.4 Counting with a decorator

Every payment that is sent must be counted.

```kotlin
interface Sender {
    fun send(id: String)
    fun sendAll(ids: List<String>) = ids.forEach { send(it) }
}

class BankSender : Sender {
    override fun send(id: String) = println("sent $id")
}

class CountingSender(private val inner: Sender) : Sender by inner {
    var count = 0
        private set

    override fun send(id: String) {
        count++
        inner.send(id)
    }
}
```

<details>
<summary>Solution</summary>

**Wrong:** `by inner` forwards everything that is not overridden, also `sendAll`. The inner object then calls its own `send`, not the one of the decorator. After `sendAll` with three payments the count is 0.

**Test that finds it:** Call every function of the interface through the decorator, not only the overridden one.

```kotlin
class CountingSender(private val inner: Sender) : Sender {
    var count = 0
        private set

    override fun send(id: String) {
        count++
        inner.send(id)
    }
}
```

**Remember**
- Without `by`, `sendAll` of the interface runs in the decorator and calls the counting `send`. The compiler also reports every abstract function that is added later. With `by` a new function slips past the decorator silently.
- If the inner object has a faster `sendAll` of its own, override `sendAll` and count `ids.size`.
- For checks, permissions and limits this mistake is a security problem, not only a wrong number.

**See:** [6.2](06-patterns.md#62-gof-design-patterns), [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form)

</details>

## 20.5 Workers and a result channel

Four workers check payments, the caller collects the results.

```kotlin
suspend fun checkAll(ids: List<String>, check: suspend (String) -> Boolean): Int = coroutineScope {
    val work = Channel<String>()
    val results = Channel<Boolean>()
    launch {
        ids.forEach { work.send(it) }
        work.close()
    }
    repeat(4) {
        launch { for (id in work) results.send(check(id)) }
    }
    var valid = 0
    for (result in results) if (result) valid++
    valid
}
```

<details>
<summary>Solution</summary>

**Wrong:** Nobody closes `results`. After the last result the loop waits for another one forever. No error, no CPU load, no deadlock report.

**Test that finds it:** Any test, but only with a time limit. Without one the build hangs.

```kotlin
suspend fun checkAll(ids: List<String>, check: suspend (String) -> Boolean): Int = coroutineScope {
    val work = Channel<String>()
    val results = Channel<Boolean>()
    launch {
        ids.forEach { work.send(it) }
        work.close()
    }
    val workers = List(4) {
        launch { for (id in work) results.send(attempt { check(id) }.getOrThrow()) }
    }
    launch {
        workers.joinAll()
        results.close()
    }
    var valid = 0
    for (result in results) if (result) valid++
    valid
}
```

**A second mistake, easily missed:** If `check` runs into a time limit of its own, the worker ends without a message, and the number is too low. `attempt` from [17.7](17-kotlin-solutions.md#177-catching-errors-in-suspending-code) turns this into a failure.

**Remember:** With one sender, the sender closes. With several senders, close after all of them have finished. Shorter and with nothing to close by hand: [17.23](17-kotlin-solutions.md#1723-pipeline-fan-out-and-fan-in).

</details>

## 20.6 An optional rate

If the exchange rate is not available, the page shows the balance without it.

```kotlin
data class Page(val balance: Long, val rate: Double?)

suspend fun page(balance: suspend () -> Long, rate: suspend () -> Double): Page = coroutineScope {
    val amount = async { balance() }
    val quote = async { rate() }
    val optional = try {
        quote.await()
    } catch (e: Exception) {
        null
    }
    Page(amount.await(), optional)
}
```

<details>
<summary>Solution</summary>

**Wrong:** The failure takes two ways. `await` throws it, and the `async` also reports it to the scope. The `try` handles only the first. The scope cancels everything, and `page` throws although the exception seems to be caught.

**Test that finds it:** A fake for `rate` that throws, and the expectation that the balance is returned.

```kotlin
suspend fun page(balance: suspend () -> Long, rate: suspend () -> Double): Page = coroutineScope {
    val amount = async { balance() }
    val quote = async {
        try {
            rate()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            null
        }
    }
    Page(amount.await(), quote.await())
}
```

**Remember:** Handle an expected failure inside the `async`. Then no failure leaves it. All variants in one table: [17.22](17-kotlin-solutions.md#1722-failures-with-async).

</details>

## 20.7 A nightly run with a thread pool

All bookings must be done when the function returns, after 60 seconds at the latest. The caller must learn if a booking has failed.

```kotlin
fun bookAll(ids: List<String>, limitSeconds: Long, book: (String) -> Unit) {
    val pool = Executors.newFixedThreadPool(8)
    for (id in ids) {
        pool.submit { book(id) }
    }
    pool.awaitTermination(limitSeconds, TimeUnit.SECONDS)
    pool.shutdown()
}
```

<details>
<summary>Solution</summary>

**Wrong, first:** `awaitTermination` waits for a pool that has been told to stop. Nobody has done that yet, so it always waits the full 60 seconds, even for one booking.

**Wrong, second:** Its result is ignored. If the time is not enough, the function returns as if everything were done, while bookings go on in the background.

**Wrong, third:** `submit` stores an exception in the returned `Future`. Nobody asks for it, so a failed booking leaves no trace, not even in the log.

**Test that finds it:** One booking that throws, one that takes too long, and a measurement of the time for an empty list.

```kotlin
fun bookAll(ids: List<String>, limitSeconds: Long, book: (String) -> Unit) {
    val pool = Executors.newFixedThreadPool(8)
    try {
        val tasks = ids.map { id -> Callable { book(id) } }
        val futures = pool.invokeAll(tasks, limitSeconds, TimeUnit.SECONDS) // cancels what is not finished
        futures.forEach { it.get() } // throws the failure, or CancellationException after the limit
    } finally {
        pool.shutdownNow()
    }
}
```

**Remember**
- `get` reports the first failure only. Collect them if all are needed.
- `invokeAll` waits for all tasks before a failure becomes visible. If the first failure has to stop the rest, use `coroutineScope` with a limited dispatcher.
- After a failure some bookings are done and others are not. The run must be repeatable, see [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once).

</details>

## 20.8 A time limit for an old library

`lookup` comes from an old library and blocks. The caller must get an answer after `limit`.

```kotlin
suspend fun lookupWithLimit(limit: Duration, lookup: () -> String): String? =
    withTimeoutOrNull(limit) {
        withContext(Dispatchers.IO) { lookup() }
    }
```

<details>
<summary>Solution</summary>

**Wrong:** A time limit cancels a coroutine, and cancelling works only at points where the coroutine suspends. A blocked thread has none. If `lookup` takes 10 seconds, the caller waits 10 seconds and then receives `null`.

**Test that finds it:** A fake that blocks with `Thread.sleep`, and a measurement of the time.

```kotlin
suspend fun lookupWithLimit(limit: Duration, lookup: () -> String): String? =
    withTimeoutOrNull(limit) {
        runInterruptible(Dispatchers.IO) { lookup() }
    }
```

**Remember**
- `runInterruptible` interrupts the thread. This helps only if the library reacts to it. `Thread.sleep`, queues and locks taken with `lockInterruptibly` do, classic socket reads on platform threads do not.
- The most reliable limit is the one of the library itself, for example a socket or query timeout. Set it as well.

**See:** [BlockingCalls.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/limits/BlockingCalls.kt) with tests

</details>

## 20.9 Open payments on a screen

The screen collects `open` and draws the list again after every change.

```kotlin
class OpenPayments {
    private val current = MutableStateFlow(mutableListOf<String>())
    val open: StateFlow<List<String>> = current

    fun add(id: String) {
        current.value.add(id)
    }
}
```

<details>
<summary>Solution</summary>

**Wrong:** The list changes, but the flow does not know it. A `StateFlow` publishes only when a new value that is not equal to the old one is assigned. The screen shows the first state forever. Assigning the same list again does not help either, because it is equal to itself.

**Also wrong:** The list is not protected against several threads, and every reader sees it while it changes.

**Test that finds it:** Collect, add, and expect a second value.

```kotlin
class OpenPayments {
    private val current = MutableStateFlow(emptyList<String>())
    val open: StateFlow<List<String>> = current.asStateFlow()

    fun add(id: String) {
        current.update { it + id }
    }
}
```

**Remember:** Values that are published, shared or used as a snapshot must be immutable. The same mistake appears with a mutable list in an `AtomicReference`, in a cache, in a Memento, and in a transactional variable: the wrapper protects the reference, not the content.

**See:** [17.4](17-kotlin-solutions.md#174-shared-state-that-is-mostly-read), [17.21](17-kotlin-solutions.md#1721-patterns-with-coroutines)

</details>

## 20.10 One more try

The bank sometimes answers slowly. A second attempt usually works.

```kotlin
suspend fun pay(amount: Long, limit: Duration, send: suspend (Long) -> String): String {
    repeat(2) {
        val receipt = withTimeoutOrNull(limit) { send(amount) }
        if (receipt != null) return receipt
    }
    return "FAILED"
}
```

<details>
<summary>Solution</summary>

**Wrong, first:** No answer does not mean no payment. If the bank has booked the first request and only the answer was late, the second attempt pays again.

**Wrong, second:** `FAILED` claims something that nobody knows. A clerk will enter the payment a third time.

**Test that finds it:** A fake bank that books first and then waits longer than the limit. Expect one booking.

```kotlin
sealed interface Outcome {
    data class Paid(val receipt: String) : Outcome
    data object Unknown : Outcome // must be clarified with the bank before anything else happens
}

suspend fun pay(
    paymentId: String,
    amount: Long,
    limit: Duration,
    send: suspend (String, Long) -> String,
): Outcome {
    repeat(2) {
        val receipt = withTimeoutOrNull(limit) { send(paymentId, amount) }
        if (receipt != null) return Outcome.Paid(receipt)
    }
    return Outcome.Unknown
}
```

**Remember**
- The identifier is created once, before the first attempt, and stored. The same identifier goes with every attempt, also after a restart.
- This is correct only if the receiver recognizes the identifier and books once. Otherwise do not repeat, but ask for the status.
- The compiler now forces every caller to handle `Unknown`.

**See:** [8.3](08-integration-and-messaging.md#83-idempotency), [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once) | ReleaseIt ch. 5

</details>

## What the exercises have in common

- The normal case works. The mistakes show up at the limit, on failure, on cancellation, under load or in the time it takes.
- Most of them produce no error message at all.
- A test with an upper time limit, a failing fake or a slow fake would have found nearly all of them.

A list for reviews of concurrent code is in [19.8](19-threads-and-coroutines.md#198-checklist-for-reviews).

---

[Project](../README.md) | [Overview](README.md)
