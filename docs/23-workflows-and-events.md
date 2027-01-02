# 23. Workflows and events between services

[Project](../README.md) | [Overview](README.md)

What goes wrong between services, and what helps. The starting point was SAPAP. Where the book leaves a gap, the gap is named, rebuilt with a small program and closed with code of our own.

"Tested" means run by us with Kotlin 2.5, coroutines 1.8 and JDK 21. Everything else is stated from reading.

**Contents:** [Who directs](#231-who-directs-the-workflow) | [Saga](#232-a-saga-that-survives-a-crash) | [Undoing](#233-undo-the-change-do-not-restore-the-old-value) | [Publishing](#234-publishing-without-losing-events) | [Order](#235-keeping-the-order-per-key) | [Content](#236-what-belongs-in-an-event) | [Repair](#237-repairing-failed-messages) | [Cache](#238-cache-aside-and-the-late-write) | [Event sourcing](#239-event-sourcing-questions-before-the-start) | [Warning signs](#2310-warning-signs-in-an-architecture) | [Checklist](#2311-checklist)

## 23.1 Who directs the workflow

| | Orchestration | Choreography |
|---|---|---|
| Who knows the whole process | One component | Nobody |
| Error cases | In one place | Spread over all services |
| State of one case | Can be looked up | Must be collected from events |
| Adding a step at the end | Change the orchestrator | Add a listener |
| Load | The orchestrator can become a bottleneck | Spread |
| Good for | Few cases with many errors, money, deadlines | Many independent reactions to one event |

**Remember**
- Count the error paths, not the steps. A process with three steps and eight error paths wants an orchestrator.
- One question decides most cases: can operations answer "where is payment 4711 right now" in one query? If not, and if someone will ask, choose orchestration.
- SAPAP adds two ways to get the state in a choreography: services report it on a channel of its own (explicit), or a listener derives it from the normal events (implicit). The implicit one breaks silently when a service changes its events.
- Both can be mixed: orchestration inside a domain, events between domains.

**Read:** SAPAP ch. 9, 17, 22, 27 | HardParts ch. 11

## 23.2 A saga that survives a crash

**Problem:** SAPAP ch. 11 shows the saga as a loop in memory. Four things are missing there:

| Gap | Consequence |
|---|---|
| The list of handled services is never filled in Example 11-3 (p. 172) | No step is ever undone (tested) |
| No stored progress. Neither ch. 11 nor ch. 27 mentions a crash of the orchestrator | After a restart nobody knows which steps to undo |
| Only success and error as results | After a timeout the step may have happened or not. Treating it as an error leaves a booked step that nobody undoes |
| Undoing in the order of execution | A later step may depend on an earlier one. Undo backwards |

**Solution:** Store the progress after every step. Repeat an unclear step with the same key until the answer is clear.

```kotlin
enum class SagaPhase { FORWARD, UNDOING, COMPLETED, UNDONE }

/** [next] is the number of steps whose effect is in place and known. */
data class SagaState(val id: String, val next: Int, val phase: SagaPhase, val failures: Int, val version: Long)

interface SagaStore {
    fun load(id: String): SagaState?

    /** Writes only if the stored version is still [expected], null meaning "not stored yet". */
    fun save(state: SagaState, expected: Long?): Boolean
}

sealed interface StepResult {
    data object Done : StepResult

    /** A definite no. The step has changed nothing, and answers the same for this key from now on. */
    data class Rejected(val reason: String) : StepResult
}

interface SagaStep {
    val name: String

    /** Called again with the same [key] after a crash or an exception. Must have its effect only once. */
    fun run(key: String): StepResult

    /** Same rule. Only called for steps that were [StepResult.Done]. */
    fun undo(key: String)
}

class Saga(
    private val steps: List<SagaStep>,
    private val store: SagaStore,
    private val maxFailures: Int,
    private val report: (SagaState, Exception) -> Unit,
) {
    init {
        require(steps.isNotEmpty()) { "A saga needs at least one step" }
        require(maxFailures > 0) { "Number of failures must be positive: $maxFailures" }
    }

    fun start(id: String): SagaState {
        val fresh = SagaState(id, next = 0, SagaPhase.FORWARD, failures = 0, version = 0)
        return if (store.save(fresh, expected = null)) fresh else load(id)
    }

    fun isFinished(state: SagaState) = state.phase == SagaPhase.COMPLETED || state.phase == SagaPhase.UNDONE

    /** True if a person has to decide. [advance] does nothing until [retry] is called. */
    fun isStuck(state: SagaState) = state.failures >= maxFailures

    /** Takes one step and stores the result. Called by a job until the saga is finished or stuck. */
    fun advance(id: String): SagaState {
        val state = load(id)
        if (isFinished(state) || isStuck(state)) return state
        val changed = try {
            if (state.phase == SagaPhase.FORWARD) forward(state) else undoOne(state)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw e // shutting down, the step is repeated after the restart
        } catch (e: Exception) {
            report(state, e)
            state.copy(failures = state.failures + 1) // unclear, so the same step again
        }
        return replace(state, changed)
    }

    /** After a person has solved the cause. */
    fun retry(id: String): SagaState {
        val state = load(id)
        return if (isStuck(state)) replace(state, state.copy(failures = 0)) else state
    }

    private fun forward(state: SagaState): SagaState {
        val step = steps[state.next]
        return when (step.run("${state.id}:${step.name}")) {
            StepResult.Done -> {
                val next = state.next + 1
                val phase = if (next == steps.size) SagaPhase.COMPLETED else SagaPhase.FORWARD
                state.copy(next = next, phase = phase, failures = 0)
            }
            is StepResult.Rejected -> state.copy(phase = undoPhase(state.next), failures = 0)
        }
    }

    private fun undoOne(state: SagaState): SagaState {
        val step = steps[state.next - 1]
        step.undo("${state.id}:${step.name}")
        return state.copy(next = state.next - 1, phase = undoPhase(state.next - 1), failures = 0)
    }

    private fun undoPhase(remaining: Int) = if (remaining == 0) SagaPhase.UNDONE else SagaPhase.UNDOING

    private fun replace(old: SagaState, new: SagaState): SagaState {
        val stored = new.copy(version = old.version + 1)
        return if (store.save(stored, expected = old.version)) stored else load(old.id) // another instance was faster
    }

    private fun load(id: String): SagaState = checkNotNull(store.load(id)) { "Unknown saga: $id" }
}
```

**Tested:** A crash after the effect of every single step, before the progress was stored, both forwards and while undoing. After the restart each effect exists exactly once or is undone exactly once. An exception after the effect has the same result.

**Remember**
- **The service must remember a "no" as well, not only its successes.** A first attempt is stuck on its way, the second is rejected because the account is not covered, and the saga is undone. Then money arrives, and after it the first attempt. If the "no" was not stored under the key, the step is executed now, and nobody undoes it (tested). [OnceOnly.kt](../integration/src/main/kotlin/ch/typedef/design/integration/request/OnceOnly.kt) stores every answer.
- The step names become part of the key. They must be unique within a saga, and must not change while sagas are running.
- A failed step is not undone automatically after the last attempt. Its state is unknown, and undoing something that never happened can be as wrong as leaving it. This is where a person decides, with a list of open cases and an alarm.
- Several instances may advance the same saga. The version lets only one of them store its result. The keys make the repeated call harmless.
- Put steps that cannot be undone at the end: sending the payment to the outside, sending a letter.
- Before writing this yourself, look at a workflow engine. It pays off as soon as there are deadlines, waiting for people, or many kinds of sagas.

**Read:** SAPAP ch. 11 | HardParts ch. 12 | LDDD ch. 9 | [8.4](08-integration-and-messaging.md#84-outbox-saga-process-manager)

## 23.3 Undo the change, do not restore the old value

**Problem:** SAPAP suggests that the service or the orchestrator remembers the old value and writes it back (p. 169), and a check that the data is as before (p. 177). Between step and undoing, others have been at work:

| Step | Balance | After restoring the old value | After the opposite booking |
|---|---|---|---|
| Start | 100 | | |
| Saga debits 30 | 70 | | |
| Somebody else pays in 50 | 120 | | |
| Saga is undone | | **100**, the 50 are lost | **150**, correct |

**Remember**
- Undo with the opposite operation: credit instead of debit, release instead of reserve, cancel instead of delete.
- The result is a second entry, not an untouched history. In bookkeeping this is required anyway.
- Check the effect of the saga, not the total: debit and credit with the same key cancel each other out. "Everything as before" is wrong as soon as anybody else may write.
- If the old value really has to come back, for example for a setting, write it only if the version is still the one the saga created. Otherwise a person decides.
- Better than undoing: reserve first, confirm at the end. Others then see "reserved" and not a booking that disappears again.

## 23.4 Publishing without losing events

**Problem:** A service receives a message, changes its database and publishes an event of its own. Three systems, no common transaction. SAPAP ch. 6 recommends: commit, acknowledge the message, publish, and keep the event for later if publishing fails. A crash after acknowledging is not covered by this, although the same chapter names it as a way to lose events (p. 85-86).

**Tested:** every order with a crash at every position

| Order | Without duplicate check | With duplicate check at the start |
|---|---|---|
| Commit, acknowledge, publish | Event lost if it crashes after acknowledging. Effect twice if it crashes after the commit | Event lost in **both** cases |
| Commit, publish, acknowledge | Effect twice | Event lost if it crashes after the commit |
| Effect, message ID and outbox entry in one commit, then acknowledge. A job publishes | Effect twice, event twice | Effect exactly once, event never lost, sometimes sent twice |

The right column is the surprise. The duplicate check is good advice, but on its own it makes things worse: after the restart the message counts as done, and the step that is still missing is skipped with it.

**Remember**
- Duplicate check and outbox belong together, in the same transaction. One without the other leaves a gap.
- Only keep "persistent queue, acknowledge at the end, wait for the broker's confirmation" from the chapter. That part is right, and the outbox job needs it too.
- **The job must not remember the last number it has read.** Numbers are given when an entry is written, not when it is committed. If number 2 is committed before number 1, a job that continues after 2 never sees 1 (tested with H2). Mark each entry as sent instead.
- **Change the business row first, then write the entry.** The lock on the row puts changes to the same account or document in order, and the numbers follow. The other way round, the older state can be published last (tested).
- The outbox needs care: delete or archive sent entries, watch the age of the oldest unsent one, and sound an alarm.
- The receiver still has to expect duplicates. This cannot be avoided, see [8.3](08-integration-and-messaging.md#83-idempotency).

- **One publisher at a time keeps the order.** It locks one row with `FOR UPDATE SKIP LOCKED`. Other instances find nothing to lock and return. After a crash the lock ends with the connection.
- **One bad message must not stop everything.** Put it aside with the reason, let other keys continue, and hold back the later messages with the same key.
- Switch off auto-commit before the first statement, and roll back explicitly after every failure, also after an `Error`. One without the other is not enough, see [17.26](17-kotlin-solutions.md#1726-rollback-unless-committed-c-and-kotlin).

**Code:** [Outbox.kt](../integration/src/main/kotlin/ch/typedef/design/integration/outbox/Outbox.kt) | [OutboxPublisher.kt](../integration/src/main/kotlin/ch/typedef/design/integration/outbox/OutboxPublisher.kt) | [Transactions.kt](../integration/src/main/kotlin/ch/typedef/design/integration/jdbc/Transactions.kt) | tables in [schema.sql](../integration/src/main/resources/ch/typedef/design/integration/schema.sql)

**Read:** SAPAP ch. 6 for the places where messages get lost, p. 158 for the outbox | [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once) for the receiver

## 23.5 Keeping the order per key

**Problem:** "Place order" and "cancel order" must not overtake each other. One consumer for everything is too slow, several consumers break the order.

**Idea:** Order matters only within one key, such as the account. SAPAP ch. 34 (Thread Delegate) assigns keys to threads through three maps. Its code reads a counter and writes it back from two threads, without protection. With equal numbers of additions and subtractions the counter ended at 141,304 instead of 0 (tested). If the count is wrong, a key moves to another thread while its messages are still waiting.

**Simpler:** compute the worker from the key. No map, no counter, nothing to protect.

```kotlin
/** Handles elements with the same key one after the other, different keys in parallel. */
suspend fun <T, K : Any> Flow<T>.handleInOrder(
    workers: Int,
    waitingPerWorker: Int,
    key: (T) -> K,
    handle: suspend (T) -> Unit,
) {
    require(workers > 0) { "Number of workers must be positive: $workers" }
    require(waitingPerWorker >= 0) { "Number of waiting elements must not be negative: $waitingPerWorker" }
    coroutineScope {
        val lanes = List(workers) { Channel<T>(waitingPerWorker) }
        lanes.forEach { lane -> launch { for (element in lane) attempt { handle(element) }.getOrThrow() } }
        collect { element -> lanes[Math.floorMod(key(element).hashCode(), workers)].send(element) }
        lanes.forEach { it.close() }
    }
}
```

An exception in `handle` ends all workers and the collecting, and reaches the caller. So does a time limit inside `handle`, thanks to `attempt` from [17.7](17-kotlin-solutions.md#177-catching-errors-in-suspending-code). Without it the worker ended silently, and its lane was never emptied again. A full lane slows down the source.

**Tested:** 200 keys with 50 elements each on 8 workers with random delays, every key in order. Failure of one worker with full lanes, ends without hanging.

**Drawbacks:** One busy key slows down the others in its lane. The number of workers cannot change while running.

**Remember**
- Several instances need the same rule in the broker: Kafka keeps the order within a partition, chosen by the message key. Other brokers offer message groups or sessions.
- Acknowledge in the right way: with a log such as Kafka, confirm only up to the oldest element that is still in work. Otherwise a crash loses it.
- After an error the following messages with the same key must wait. Parking one message and continuing with the next is exactly the overtaking that was to be avoided. Park the key.
- Order on arrival is not order of creation. If two senders write for the same key, only a version number from the owner helps, see [23.6](#236-what-belongs-in-an-event).

**Read:** SAPAP ch. 34 | [17.10](17-kotlin-solutions.md#1710-bounded-processing)

## 23.6 What belongs in an event

The choice between all data and only the key is compared in [21.5](21-architecture-and-resource-patterns.md#215-smaller-patterns-from-posa1). SAPAP devotes two chapters to it (14 and 23) and adds speed and bandwidth. Two aspects are missing or weak there.

**Version number.** The book describes that receivers may work with an old and a new state at the same time (p. 204-205) but offers no solution. It is small:

```kotlin
data class AccountChanged(val accountId: String, val version: Long, val status: String)

/** Receiver's copy. Older events that arrive late have no effect. */
class AccountCopies {
    private val latest = ConcurrentHashMap<String, AccountChanged>()

    fun apply(event: AccountChanged) {
        latest.merge(event.accountId, event) { known, new -> if (new.version > known.version) new else known }
    }

    fun statusOf(accountId: String): String? = latest[accountId]?.status
}
```

In a database the same rule is a condition in the update: `WHERE version < :version`. It works for events with the **complete** state. For events with only the difference, a gap in the numbers means waiting or loading again.

**Sensitive data.** The example event in the book contains card number, expiry date and card verification code, encrypted, and goes to all receivers (p. 201, also in the reduced form on p. 203). Encryption does not solve this: PCI DSS does not allow the verification code to be kept after authorization, not even encrypted, and a persistent queue keeps it. An event for everybody contains only what everybody may see.

| Content | In the event? |
|---|---|
| Keys, type, time, version | Always |
| Data that most receivers need and may see | Yes |
| Data only one receiver needs | No. It asks the owner, and the owner checks the permission |
| Secrets, verification codes, complete documents | Never. At most a reference |

**Read:** SAPAP ch. 14, 23, 31 | API ch. 8 for changes to the format

## 23.7 Repairing failed messages

**Gist:** SAPAP ch. 35 (Workflow Event): do not leave failed messages in a dead letter queue that nobody reads. A separate component tries to repair them and sends them again. What it cannot repair goes to a person with a screen.

**What to add when money or personal data is involved**

| In the book | Question | Better |
|---|---|---|
| The component fills in missing values from earlier messages, or asks an AI agent (p. 498-499) | Who is responsible for the changed payment? | Automatic repair only for the envelope: format, routing, a missing technical field. Amount, account and recipient only by a person, and released by a second one, see [24.3](24-security-and-recovery.md#243-four-eyes) |
| The repaired message is sent again | With the same ID the duplicate check may drop it. With a new ID the original may still be processed as well | New ID, reference to the original, and the original marked as replaced in the same transaction |
| Order is lost (named in the book) | May later messages with the same key continue? | Park the key, see [23.5](#235-keeping-the-order-per-key) |
| It tries until it gives up | How often? | Fixed maximum, counted in the message |

**Remember:** Sort by cause first. A source that is briefly unavailable needs waiting, a broken message needs repair, a bug needs a new version. Only the second belongs here.

**Read:** SAPAP ch. 35 | EIP ch. 4 (Invalid Message Channel, Dead Letter Channel)

## 23.8 Cache aside and the late write

**Problem:** Read from the cache, load on a miss, store. On change, write to the database and remove the entry. SAPAP ch. 8 describes it this way and speaks of consistency between both (p. 121). There is a gap between two threads:

```text
Reader: not in the cache, loads "active"
Writer:                                   stores "blocked", removes the entry
Reader:                                                                       puts "active" into the cache
```

From then on the blocked account counts as active until the entry expires (tested).

**Solution:** The entry in the cache is the load itself, running or finished. Removing takes it out of the map. A late load then finishes for those who already wait for it, but has no place to store its value.

```kotlin
class LoadingCache<K : Any, V : Any>(
    private val scope: CoroutineScope, // with SupervisorJob
    private val maxSize: Int,
    private val validFor: Duration,
    private val clock: TimeSource = TimeSource.Monotonic,
    private val load: suspend (K) -> V,
) {
    init { require(maxSize > 0 && validFor.isPositive()) { "Wrong limits: $maxSize, $validFor" } }

    private class Entry<V>(val value: Deferred<V>, val started: TimeMark)

    private val lock = Any()
    private val entries = object : LinkedHashMap<K, Entry<V>>(16, 0.75f, true) { // protected by lock
        override fun removeEldestEntry(eldest: Map.Entry<K, Entry<V>>): Boolean = size > maxSize
    }

    suspend fun get(key: K): V {
        val entry = synchronized(lock) {
            entries[key]?.takeIf { !it.value.isCompleted || it.started.elapsedNow() < validFor }
                ?: Entry(scope.async(start = CoroutineStart.LAZY) { load(key) }, clock.markNow())
                    .also { entries[key] = it }
        }
        entry.value.invokeOnCompletion { failure -> // a failure is not kept
            if (failure != null) synchronized(lock) { entries.remove(key, entry) }
        }
        return attempt { entry.value.await() }.getOrThrow() // see 17.7
    }

    /** Call after the change has been committed. */
    fun remove(key: K) {
        synchronized(lock) { entries.remove(key) }
    }
}
```

**Code:** [LoadingCache.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/loading/LoadingCache.kt) with the mistake next to it

- The same entry also solves the second problem of every cache: many requests for a missing value cause one load.
- The age counts from the start of loading, since the value may be that old.
- A running load is shared even if it takes longer than a value is valid. Otherwise a slow source gets more and more requests.
- For production use Caffeine. The questions in [21.9](21-architecture-and-resource-patterns.md#219-cache-and-evictor) remain the same.

**What remains:** The reader above still returns "active" once, because it asked before the change. Between commit and removal the old value is visible briefly. If the process crashes exactly there, it stays. With several instances only the local one is cleared. So the expiry time is always needed, and for blocks and permissions the question whether caching is allowed at all, see [21.9](21-architecture-and-resource-patterns.md#219-cache-and-evictor).

**Two more corrections to the chapter**
- After a failed write the next read is said to hit the cache (p. 121). That is only true if the value was there before.
- If loading goes to a replica of the database, the old value can come back even after the removal. Load from the primary after a change.

**Read:** SAPAP ch. 8 for topologies (local, remote, replicated), ch. 29 for caches that load by themselves

## 23.9 Event sourcing: questions before the start

**Gist:** Store what happened instead of the current state. Strong for audit and for questions about the past. SAPAP ch. 16 is among the best chapters of the book and honest about the price.

| Question | Why |
|---|---|
| Does anybody need the past, or only a log of changes? | A history table or an audit log costs a fraction |
| How are personal data deleted? | Events are never changed. Keep personal data outside and only refer to it, or encrypt per person and delete the key. Whether that is enough is a legal question. The book only mentions the topic (p. 240-241) |
| What happens when events are replayed? | Replaying must not send e-mails or payments. Keep calculation of the state free of effects. The chapter does not mention it |
| How are old events read in five years? | Convert on reading, step by step from version to version. Keep a stored example of every version as a test |
| Who may repeat a command after a conflict? | See below |

**Repeating after a conflict:** The book lets the handler load the new state and try the command again (p. 236). For "delete line 2" this is fine. For "approve the invoice" it is not: the person approved the version they saw, and not the line someone added a second later.

| Command | After a conflict |
|---|---|
| Independent of the rest, for example adding a comment | Repeat automatically |
| Rule can be checked again, for example debit if covered | Repeat, with the rule checked on the new state |
| A person decided on the basis of what they saw | Do not repeat. Show the new state and ask again |

**Read:** SAPAP ch. 16 | LDDD ch. 7 | DDIA ch. 12

## 23.10 Warning signs in an architecture

| Name in SAPAP | How to notice | What helps |
|---|---|---|
| Architecture Sinkhole (ch. 5) | Most methods of a layer only call the next one | Allow skipping this layer, or split by domain |
| Grains of Sand (ch. 21) | One request needs a chain of services. They are always released together | Merge what changes together |
| Microservice All the Things (ch. 24) | The reason for a service is "we do microservices" | One deployment with clear modules, split out with a reason |
| Stamp Coupling (ch. 31) | Receivers depend on a large structure and use three fields | Smaller contract, or receivers that ignore unknown fields |
| Overcentralization (ch. 28) | A shared component for business terms, and every change affects many systems | Share what is stable and technical. Keep business data local and exchange messages |
| Stovepipe (ch. 32) | New parts are attached wherever it is quickest, nobody checks whether load and availability still fit | Measure the important attributes continuously while the system grows |
| Architecture by Implication (ch. 4) | There is an architecture, but nobody chose it | Name the attributes that matter and write down the decision, see [5.7](05-architecture.md#57-decisions-and-documentation) |

**About the stars:** The ratings in the book are estimates by the authors and described as such (p. 508). They show a direction. Do not add them up, and do not compare them between chapters: the baseline "without the pattern" is a different one each time. The comparison for Architecture Sinkhole rates the antipattern higher in six of eight rows (p. 77), which shows how little a count says. For a decision of your own: list the two or three attributes that matter, and measure those you can measure.

**Read:** SAPAP ch. 36 for making your own comparison

## 23.11 Checklist

- [ ] Can operations see where a single case stands?
- [ ] Is the progress of a saga stored after every step, and is the restart tested?
- [ ] What happens after a timeout: is the step repeated with the same key?
- [ ] Does undoing use the opposite operation instead of an old value?
- [ ] Are effect, message ID and outgoing event stored in one transaction?
- [ ] Is the age of the oldest outbox entry monitored?
- [ ] For which key does the order matter, and does it survive errors?
- [ ] Does every event with state carry a version?
- [ ] Which receivers and logs see the content of an event?
- [ ] Who reads the dead letter queue, and who may change a message?
- [ ] Can a slow reader put an old value back into the cache?
- [ ] Which commands must not be repeated automatically?

---

[Project](../README.md) | [Overview](README.md)
