# 21. Architecture and resource patterns

[Project](../README.md) | [Overview](README.md)

POSA1 (1996) describes how systems are structured, POSA3 (2004) how they acquire, keep and release resources. The examples in both books are old. The drawbacks they list are not.

"Tested" means: run by us with Kotlin 2.5, coroutines 1.8 and JDK 21. Imports are omitted in the code. `Duration` is `kotlin.time.Duration`.

**Architecture patterns:** [overview](#211-architecture-patterns-today) | [layers](#212-layers-and-their-errors) | [pipeline](#213-pipeline-with-bad-records) | [microkernel](#214-microkernel-for-formats) | [design patterns](#215-smaller-patterns-from-posa1)

**Resources:** [choosing](#216-choosing-a-resource-pattern) | [acquiring](#217-acquiring-early-late-or-in-parts) | [pool](#218-pool) | [cache](#219-cache-and-evictor) | [lease](#2110-lease) | [several participants](#2111-several-participants-one-result) | [checklist](#2112-checklist-for-reviews)

## 21.1 Architecture patterns today

| Pattern (POSA1 page) | Still good for | Drawbacks named in the book | Today |
|---|---|---|---|
| Layers (31) | Separating technical concerns inside one module | A change of behavior can run through all layers. Extra work and conversion. Number of layers hard to choose | Inside a module, with the dependency rule from [5.3](05-architecture.md#53-dependency-rule-clean-hexagonal-onion). Split by domain first, by layer second |
| Pipes and Filters (53) | Files and streams processed step by step | Error handling is the weak spot. Shared state is awkward. Parallel stages often bring nothing | `Sequence`, `Flow`, batch frameworks, stream processing. See [21.3](#213-pipeline-with-bad-records) |
| Blackboard (71) | Problems without a known algorithm, several specialists contribute | Hard to test, no guaranteed solution, high effort | Rare. The idea lives on where several independent checks add findings to a common case and a rule decides at the end |
| Broker (99) | Calls across process boundaries without knowing the location | Slower, less tolerant of failures, hard to debug | Do not build one. HTTP or gRPC with service discovery, message broker, API gateway |
| Model-View-Controller (125) | Several views of the same data | View and controller tied together, too many updates | Web frameworks use the name for something simpler. In user interfaces, one-way data flow with an immutable state, see [17.21](17-kotlin-solutions.md#1721-patterns-with-coroutines) |
| Presentation-Abstraction-Control (145) | Interfaces made of independent parts | Many agents, complex control parts | Component trees of UI frameworks |
| Microkernel (171) | Stable core, exchangeable extensions | Hard to know in advance what the core must offer | Plug-ins, format handlers. See [21.4](#214-microkernel-for-formats) |
| Reflection (193) | Changing behavior through metadata | Wrong changes do real damage, more components, slower | Leave it to frameworks. In your own code prefer sealed types, configuration or generated code |

**Remember**
- Nearly every pattern in the book names lower efficiency as a price. For business software the more expensive price is usually another one: following a request through many indirections.
- A pattern for the whole system is a decision that is hard to reverse. Write down why it was chosen, see [5.7](05-architecture.md#57-decisions-and-documentation).

**Read:** POSA1 ch. 2, the sections Problem and Consequences | newer view with ratings: FundArch ch. 10-19

## 21.2 Layers and their errors

**Problem:** A `SQLException` in the user interface, or a `catch (e: Exception)` in every layer. POSA1 gives two rules that are often forgotten: handle an error as low as possible, and translate it into the language of the layer above if it has to go up.

```kotlin
sealed interface SaveResult {
    data object Saved : SaveResult
    data object AlreadyKnown : SaveResult
}

class StorageUnavailable(cause: Throwable) : RuntimeException("Storage not available", cause)

interface PaymentStore { // owned by the domain, knows nothing about SQL
    fun save(id: String): SaveResult
}

class SqlPaymentStore(private val insert: (String) -> Unit) : PaymentStore {
    override fun save(id: String): SaveResult =
        try {
            insert(id)
            SaveResult.Saved
        } catch (e: SQLException) {
            if (e.sqlState == UNIQUE_VIOLATION) SaveResult.AlreadyKnown else throw StorageUnavailable(e)
        }

    private companion object {
        const val UNIQUE_VIOLATION = "23505" // PostgreSQL. Other databases use other codes
    }
}
```

| Error | Handled where |
|---|---|
| Has a meaning for the business, for example "already known" | As a result value. The caller must handle it |
| Technical, may pass later | One exception type of the upper layer, with the cause. Repeated at one place only |
| Programming error | Not caught. It ends the request and is logged once |

**Remember**
- Keep the cause. Translating without it destroys the only trace.
- In PostgreSQL, a transaction accepts only a rollback after a duplicate key. The class above is therefore only for an insert in a transaction of its own. If more follows, use `ON CONFLICT DO NOTHING`, see [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once).
- A layer that only passes calls through can go. POSA1 allows skipping layers (relaxed layers) and warns that maintainability suffers. If you allow it, let a test check the rule, see [17.18](17-kotlin-solutions.md#1718-enforcing-the-rules-in-the-build).

**See:** [13.1](13-errors-stability-security.md#131-error-handling)

## 21.3 Pipeline with bad records

**Problem:** Line 70,000 of a payment file is broken. Stopping loses the rest, ignoring it loses a payment. After a crash nobody knows where to continue. POSA1 calls error handling the Achilles heel of the pattern and suggests a separate error channel and markers for restarting.

```kotlin
sealed interface Line<out T> {
    val number: Long

    data class Good<T>(override val number: Long, val value: T) : Line<T>
    data class Bad(override val number: Long, val raw: String, val reason: String) : Line<Nothing>
}

fun <T> Sequence<String>.parseLines(startAfter: Long = 0, parse: (String) -> T): Sequence<Line<T>> =
    mapIndexed { index, raw -> index + 1L to raw }
        .filter { (number, _) -> number > startAfter }
        .map { (number, raw) ->
            try {
                Line.Good(number, parse(raw))
            } catch (e: IllegalArgumentException) { // also NumberFormatException
                Line.Bad(number, raw, e.message ?: "unreadable")
            }
        }

fun <T> importFile(
    lines: Sequence<String>,
    startAfter: Long,
    parse: (String) -> T,
    commit: (List<Line<T>>, lastLine: Long) -> Unit, // stores results, bad lines and position together
    blockSize: Int = 500,
) {
    lines.parseLines(startAfter, parse)
        .chunked(blockSize)
        .forEach { block -> commit(block, block.last().number) }
}
```

**Remember**
- **Bad lines are results too.** They are stored with number and reason, and someone has to look at them.
- **Position and results in one transaction.** Then a restart after a crash continues at the right place, without gaps and without duplicates (tested with a failure in the third block).
- Only errors in the content are caught. A failure of the database ends the run.
- Decide in advance how many bad lines are acceptable. If half of the file is unreadable, it is probably the wrong file.
- Whether a file may be processed partly is a business question. For some files the rule is all or nothing: then check everything first and book afterwards.
- Parallel stages: first measure. If one stage waits for remote calls, use [17.23](17-kotlin-solutions.md#1723-pipeline-fan-out-and-fan-in).

## 21.4 Microkernel for formats

**Problem:** Each new file format changes the same `when` in the middle of the system. With a microkernel the core knows only the interface, and each format is an extension.

```kotlin
data class Payment(val id: String, val amount: BigDecimal)

interface PaymentFormat {
    val name: String
    fun accepts(content: String): Boolean
    fun read(content: String): List<Payment>
}

class PaymentReader(formats: List<PaymentFormat>) {
    private val formats = formats.toList()

    init {
        val doubled = formats.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
        require(doubled.isEmpty()) { "Formats registered twice: $doubled" }
    }

    fun read(content: String): List<Payment> {
        val matching = formats.filter { it.accepts(content) }
        return when (matching.size) {
            1 -> matching.single().read(content)
            0 -> throw IllegalArgumentException("No format accepts this content, known: ${formats.map { it.name }}")
            else -> throw IllegalStateException("Ambiguous content: ${matching.map { it.name }}")
        }
    }
}
```

**When it pays off**

| Situation | Better |
|---|---|
| Formats come from other teams or customers, or are delivered separately | Microkernel |
| Three known formats, all in your code | Sealed type with `when`. The compiler finds the forgotten case |
| Extensions need more and more access to the core | The boundary is in the wrong place. Redraw it or drop the pattern |

**Remember**
- Two extensions that both feel responsible are the typical failure. "First one wins" hides it, and the result then depends on the order of registration.
- The interface of the core is an API with all consequences, see [7](07-api-design.md).
- Pass the extensions in the composition root. `ServiceLoader` is needed only if they arrive as separate files.
- An extension in the same process can bring down everything. Code that you do not trust belongs in its own process.

**Read:** FundArch ch. 13 | POSA1 p. 171

## 21.5 Smaller patterns from POSA1

| Pattern (page) | Idea | Today |
|---|---|---|
| Whole-Part (225) | An object hides its parts completely, access only through the whole | Aggregate in DDD, see [2.6](02-domain-modeling.md#26-tactical-patterns). Never hand out a mutable list of the parts |
| Master-Slave (245) | Divide work, let equal workers calculate, combine | `async` and `awaitAll`, see [17.22](17-kotlin-solutions.md#1722-failures-with-async). The book also names calculating several times and comparing, to detect wrong results |
| Proxy (263) | Placeholder with a task of its own: remote, protection, cache, counting | See [6.2](06-patterns.md#62-gof-design-patterns). The book warns of clever caches for data that changes often |
| Command Processor (277) | One place executes all commands and adds log, queue, undo | Command as data class, one handler function, cross-cutting parts as decorators |
| View Handler (291) | Manages open windows | Task of the UI framework |
| Forwarder-Receiver (307) | Hides the transport between equal partners | Port with adapter, see [5.3](05-architecture.md#53-dependency-rule-clean-hexagonal-onion) |
| Client-Dispatcher-Server (323) | Lookup of the server by name | Service discovery, DNS |
| Publisher-Subscriber (339) | Informs any number of interested parties | `StateFlow` inside a process, message broker between processes |

**Push or pull:** POSA1 separates sending the change itself (push) from sending only a notice (pull). This question is still open in every event design today:

| | Event with all data | Notice with ID only |
|---|---|---|
| Receiver needs the sender | No | Yes, for every event |
| Reads | The state at the time of the event | The current state, intermediate ones are lost |
| Sensitive data | Spread to all receivers and their logs | Stay with the owner, access can be checked |
| Coupling | To the content of the event | To the API of the sender |

**Worth noticing:** The last variant in the book is a buffer in which every consumer has its own reading position and nothing is deleted on reading. This is the principle of log-based brokers such as Kafka, described in 1996.

**Read:** POSA1 p. 339-343 | SAPAP ch. 14, 23 | version numbers and sensitive data: [23.6](23-workflows-and-events.md#236-what-belongs-in-an-event)

## 21.6 Choosing a resource pattern

**Gist:** Each resource needs four answers: when it is acquired, how many there are, who keeps it, and what releases it if the user forgets or dies.

```mermaid
flowchart TB
    q0(["Resource is expensive<br/>or limited"]):::start --> q1{"Does it matter<br/>which one you get?"}:::decision
    q1 -- "no, all are equal" --> pool["Pool<br/>connections, threads"]:::step
    q1 -- "yes, it has an identity" --> q2{"Can it change<br/>at its source?"}:::decision
    q2 -- no --> cache["Cache with a size limit"]:::step
    q2 -- yes --> ttl["Cache with size limit<br/>and expiry time"]:::step
    q0 --> q3{"Can the user vanish<br/>without giving it back?"}:::decision
    q3 -- "no, same process" --> use["use or try/finally"]:::step
    q3 -- yes --> lease["Lease with a number<br/>that the storage checks"]:::step

    classDef start fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef step fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef decision fill:#fef9c3,stroke:#ca8a04,color:#713f12
```

| Pattern (POSA3) | Benefit | Price | Ready-made |
|---|---|---|---|
| Lookup | Finds resources without knowing the location | Single point of failure, outdated entries | DNS, service discovery |
| Eager Acquisition | Predictable, errors at start | Slow start, too much reserved | Composition root |
| Lazy Acquisition | Fast start, only what is needed | First user waits. Errors late | `by lazy` |
| Partial Acquisition | Large or slow resources in pieces | Every user must cope with incomplete data | Streaming, paging |
| Caching | Fast, works for a while without the source | Outdated data, memory | Caffeine |
| Pooling | Reuse and an upper limit | Must be given back, waiting under load | HikariCP, executors |
| Coordinator | All participants or none | Double number of calls, more in [21.11](#2111-several-participants-one-result) | Mostly replaced by outbox and saga |
| Resource Lifecycle Manager | One place controls everything | One mistake there hits all | DI container, coroutine scope |
| Leasing | Releases what a vanished user holds | Clocks, renewal, more logic | Database table, coordination service |
| Evictor | Upper limit for memory | Loading again costs time | Part of every cache |

**Remember:** Use the ready-made form. The code below shows the rules that you need for configuring and reviewing it.

## 21.7 Acquiring: early, late or in parts

| Question | Early | Late |
|---|---|---|
| When does a wrong password show? | At start, before traffic arrives | With the first customer |
| What happens if the target is down? | The service does not start, or needs a rule | Works until it is needed |
| Many users start at the same time | Prepared | All acquire at the same moment |

**Rule for servers:** Early for everything without which the service is useless: configuration, keys, the first database connection. Late for what is rarely needed. A server that fails at start is replaced by the deployment, one that fails in the night wakes people up.

**Check at start without depending on every partner**

```kotlin
data class Dependency(val name: String, val required: Boolean, val check: suspend () -> Unit)

class StartupFailed(names: List<String>) : IllegalStateException("Required but not available: $names")

/** Returns the names of the optional dependencies that are not available. */
suspend fun checkAtStartup(dependencies: List<Dependency>, limit: Duration): List<String> {
    val failed = coroutineScope {
        dependencies.map { dependency ->
            async {
                val ok = try {
                    withTimeoutOrNull(limit) { dependency.check(); true } ?: false
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    false
                }
                dependency.takeUnless { ok }
            }
        }.awaitAll().filterNotNull()
    }
    val required = failed.filter { it.required }.map { it.name }
    if (required.isNotEmpty()) throw StartupFailed(required)
    return failed.map { it.name }
}
```

**Remember**
- Make as few dependencies as possible required. If A needs B and B needs A at start, neither comes up after a power failure.
- The lazy example in POSA3 checks a flag without protection. With several threads the resource is acquired more than once. In Kotlin `by lazy` solves this, see [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking).
- Partial acquisition is normal today without the name: paging, streaming, loading details later. The price remains: what does the user do if part two fails?

## 21.8 Pool

**Problem:** The sample code in POSA3 creates a new connection whenever none is free. The text demands an upper limit, the code has none, and neither says what happens when the limit is reached. This is exactly what fails in production.

```kotlin
class PoolExhausted(limit: Duration) : IllegalStateException("No resource free within $limit")

class BoundedPool<R : Any>(
    size: Int,
    private val open: suspend () -> R,
    private val isUsable: (R) -> Boolean,
    private val closeResource: (R) -> Unit,
    private val onCloseFailure: (Exception) -> Unit,
) : AutoCloseable {
    init {
        require(size > 0) { "Size must be positive: $size" }
    }

    private val permits = Semaphore(size)
    private val idle = ConcurrentLinkedDeque<R>()

    @Volatile
    private var closed = false

    suspend fun <T> use(
        limit: Duration,
        block: suspend (R) -> T,
    ): T {
        require(limit.isPositive()) { "Limit must be positive: $limit" }
        checkOpen()
        var permit = false
        try {
            acquireWithin(limit, permits::acquire) { permit = true }
            if (!permit) throw PoolExhausted(limit)
            checkOpen() // may have been closed while waiting
            return lend(takeIdle() ?: open(), block)
        } finally {
            if (permit) permits.release()
        }
    }

    override fun close() {
        closed = true
        closeIdle()
    }

    private suspend fun <T> lend(
        resource: R,
        block: suspend (R) -> T,
    ): T {
        var reusable = false
        try {
            return block(resource).also { reusable = true }
        } finally {
            if (reusable) giveBack(resource) else discard(resource)
        }
    }

    private fun giveBack(resource: R) {
        idle.addFirst(resource)
        if (closed) closeIdle() // close() may have run just before the resource was added
    }

    private fun takeIdle(): R? {
        while (true) {
            val resource = idle.pollFirst() ?: return null
            if (usable(resource)) return resource
            discard(resource)
        }
    }

    private fun usable(resource: R): Boolean =
        try {
            isUsable(resource)
        } catch (_: Exception) {
            false
        }

    private fun closeIdle() {
        while (true) discard(idle.pollFirst() ?: return)
    }

    private fun discard(resource: R) {
        try {
            closeResource(resource)
        } catch (e: Exception) {
            onCloseFailure(e)
        }
    }

    private fun checkOpen() = check(!closed) { "Pool is closed" }
}

internal suspend fun acquireWithin(
    limit: Duration,
    acquire: suspend () -> Unit,
    onAcquired: () -> Unit,
) {
    withTimeoutOrNull(limit) {
        acquire()
        onAcquired()
    }
}
```

**Code:** [BoundedPool.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/resources/BoundedPool.kt) with tests. For learning only, use HikariCP for database connections.

**The rules behind it**

| Rule | Without it |
|---|---|
| Fixed upper limit | Under load the pool brings down the database |
| Limited waiting time, shorter than that of the caller | Requests queue up, nobody gets an answer |
| Give back in `finally`, or better only through `use` | Each error costs one connection until none is left |
| Check before lending | The first request after a network interruption fails |
| Discard after an error | An open transaction or changed session setting reaches the next user |
| Close idle resources at the end, those in use when they come back | Connections stay open after a restart until the database gives up on them |
| Report failures while closing, but do not throw them | They hide the real failure of the work |
| Never take a second one while holding the first | See below |

**Why `onAcquired` is called inside the time limit:** the limit can expire in the moment between acquiring and returning. If the block only returned `true`, the result would be lost, the permit would stay taken, and the pool would shrink by one each time (tested with a request that had to wait and an artificial delay at this point).

**One request, two connections.** Four requests each take one connection and then need a second one, for example for an audit entry in its own transaction. With a pool of four all of them wait forever, or until the limit. Tested: with size 4 all four requests failed, with size 5 all succeeded.

```text
minimum size = parallel requests x (connections per request - 1) + 1
```

The formula prevents only the standstill. The better solution is one connection per request.

**Remember**
- More connections do not make a database faster. Beyond a certain number it becomes slower. Start small and measure the waiting time.
- All instances together count: 10 instances with 20 connections each are 200.
- With virtual threads or coroutines the number of threads no longer limits anything. The pool is then the only brake, so the waiting time matters more than before.
- A pool is worth it for expensive resources. For small Java objects the garbage collector is usually faster than a pool.

**Read:** POSA3 ch. 3, Pooling | ReleaseIt ch. 4-5 | [About Pool Sizing](https://github.com/brettwooldridge/HikariCP/wiki/About-Pool-Sizing)

## 21.9 Cache and Evictor

**Pool or cache?** In a pool all resources are equal and lose their identity when given back. In a cache each one has a key. A thing with state, such as an open connection, belongs in a pool even if it has a key.

**A trap in the book:** POSA3 caches connections. Its `acquire` reads from the map but does not remove the entry. Two users then hold the same connection at the same time (rebuilt and tested). For immutable values this is right and wanted, for a connection it mixes two conversations.

**Upper limit with the standard library**

```kotlin
class LruCache<K : Any, V : Any>(private val maxSize: Int) {
    init { require(maxSize > 0) { "Size must be positive: $maxSize" } }

    private val entries = object : LinkedHashMap<K, V>(16, 0.75f, true) { // true: order of access
        override fun removeEldestEntry(eldest: Map.Entry<K, V>): Boolean = size > maxSize
    }

    // Reading changes the order as well, so it needs the lock too
    fun get(key: K): V? = synchronized(entries) { entries[key] }

    fun put(key: K, value: V) {
        synchronized(entries) { entries[key] = value }
    }

    /** Needed as soon as the value changes at its source. */
    fun remove(key: K) {
        synchronized(entries) { entries.remove(key) }
    }
}
```

With expiry, loading once and protection against late writes: [LoadingCache.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/loading/LoadingCache.kt), explained in [23.8](23-workflows-and-events.md#238-cache-aside-and-the-late-write).

**Five questions for every cache**

| Question | If nobody answers it |
|---|---|
| How old may a value be? | A blocked account can still pay for an hour |
| How large may it become? | Memory leak with a friendly name |
| What happens on a miss under load? | A hundred requests load the same value, see [17.6](17-kotlin-solutions.md#176-load-a-value-only-once) |
| Can a slow reader put an old value back? | A change that was removed from the cache returns, see [23.8](23-workflows-and-events.md#238-cache-aside-and-the-late-write) |
| What is shown if the source is down? | Old values without a note, or an error although a value exists |

**Remember**
- POSA3 says it clearly: first make the acquisition itself faster, only then add a cache.
- With several instances each has its own cache. After a change they disagree until the entries expire. For limits, blocks and permissions this decides whether caching is allowed at all.
- Do not cache "not found" and errors for as long as real values.
- `SoftReference` is mentioned in the book as an evictor for Java. It gives you no control over when and what is released. Use a size limit.
- For production use a library such as Caffeine. It adds expiry, statistics and loading only once.

## 21.10 Lease

**Problem:** The holder of a resource crashes. A lease releases the resource after a certain time. The gap: the holder may be alive after all, only slow, and does not know that it has lost the lease. POSA3 states that an expired resource can be released safely. For memory that is true, for writing it is not.

```kotlin
data class Lease(val resource: String, val holder: String, val token: Long, val until: Instant)

class LeaseTable(private val now: () -> Instant) {
    private val current = HashMap<String, Lease>() // protected by this
    private var lastToken = 0L

    @Synchronized
    fun acquire(resource: String, holder: String, duration: Duration): Lease? {
        require(duration.isPositive()) { "Duration must be positive: $duration" }
        val existing = current[resource]
        if (existing != null && existing.until > now()) return null
        return Lease(resource, holder, ++lastToken, now() + duration.toJavaDuration())
            .also { current[resource] = it }
    }

    @Synchronized
    fun renew(lease: Lease, duration: Duration): Lease? {
        require(duration.isPositive()) { "Duration must be positive: $duration" }
        if (current[lease.resource] != lease || lease.until <= now()) return null
        return lease.copy(until = now() + duration.toJavaDuration()).also { current[lease.resource] = it }
    }

    /** Gives the resource back early. A lease that has been replaced in the meantime has no effect. */
    @Synchronized
    fun release(lease: Lease): Boolean = current.remove(lease.resource, lease)
}

class FencedStore {
    private var highest = 0L // protected by this

    @get:Synchronized
    var value: String? = null
        private set

    @Synchronized
    fun write(token: Long, newValue: String): Boolean {
        if (token < highest) return false // someone else holds the lease by now
        highest = token
        value = newValue
        return true
    }
}
```

`Instant` is `java.time.Instant`. In practice the table is a database table and the clock is that of the database, so that all instances use the same one.

**Remember**
- The number is checked where the effect happens. Checking the time before writing is not enough, because the pause can come between the check and the write.
- Renew after about a third of the time. If renewing fails, stop working at once.
- A short lease means quick takeover and many renewals, a long one the opposite.
- Often no lease is needed: `SELECT ... FOR UPDATE SKIP LOCKED` lets several instances share a table of jobs. If one crashes, the database releases its rows.

**See:** [19.7](19-threads-and-coroutines.md#197-distributed-deadlocks) for distributed locks

## 21.11 Several participants, one result

**Gist:** POSA3 describes the Coordinator: first ask everyone whether they can (prepare), then tell everyone to do it (commit). The book promises that either all or none complete.

**What the promise leaves out** (by reading)

| Gap | Consequence |
|---|---|
| The coordinator crashes between the two phases | Those who are prepared may neither commit nor give up. They keep their locks until it returns. The description of the pattern does not mention this case |
| The variant "three-phase commit" undoes what has already been committed | Others may have seen and used the data in the meantime. This is compensation, not atomicity. It is also not the protocol usually known by that name |
| The number of participants | Presented as scalable. But each one adds waiting time and a possible failure, and all hold locks until the slowest is ready |

**Choosing**

| Situation | Use |
|---|---|
| Everything in one database | One local transaction. Always the first choice |
| Database and message | Outbox, see [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once) |
| Several services | Saga with stored state, see [23.2](23-workflows-and-events.md#232-a-saga-that-survives-a-crash) |
| Two systems that must not disagree even for a moment, both support it | Two-phase commit with a transaction manager that writes a log. Clarify who resolves open cases in operation |

**Remember:** Before choosing a protocol, ask whether the two pieces of data belong in one place. Then the problem disappears.

**Read:** DDIA ch. 8, 10 | HardParts ch. 9, 12

## 21.12 Checklist for reviews

- [ ] Does every layer translate errors, and does the cause survive?
- [ ] What happens to a bad record in the middle of a file? Where does a restart continue?
- [ ] Can two extensions feel responsible for the same input?
- [ ] Does every pool have an upper limit and a waiting time?
- [ ] Can a request hold one connection and wait for another?
- [ ] Is a resource discarded after an error?
- [ ] Is it written down how old and how large each cache may become?
- [ ] Are mutable or stateful objects shared through a cache?
- [ ] Does the storage check the number of the lease?
- [ ] Which failures show at start, which only with the first customer?

---

[Project](../README.md) | [Overview](README.md)
