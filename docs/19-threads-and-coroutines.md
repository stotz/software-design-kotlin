# 19. Threads, virtual threads and coroutines

[Project](../README.md) | [Overview](README.md)

Which form of concurrency fits, how to use locks, and how deadlocks arise inside one process and between several. Basics are in [section 10](10-concurrency.md), solutions with code in [section 17](17-kotlin-solutions.md).

"Tested" means: run by us with Kotlin 2.5, coroutines 1.8 and JDK 21 on two cores. The numbers show orders of magnitude, not a benchmark.

## 19.1 The three forms

**Gist:** A platform thread is a scarce resource of the operating system. A virtual thread is a cheap thread for code that blocks. A coroutine is a cheap task with an owner, a time limit and cancellation.

| | Platform thread | Virtual thread | Coroutine |
|---|---|---|---|
| Good for | CPU work, native code | Many blocking calls: JDBC, files, existing libraries | Asynchronous calls, streams, related subtasks, time limits |
| Waiting costs | One thread of the operating system | Very little | Very little, if the call suspends |
| Code style | Blocking | Blocking, no change needed | `suspend`, spreads to all callers |
| Cancellation | Interrupt | Interrupt | Built in, goes down to all children |
| Owner of subtasks | None | None. `StructuredTaskScope` is a preview up to JDK 27 and final in JDK 28 | The scope |
| How many | About one per core for CPU work | One per task, never pooled | One per task |
| Limit the load with | Pool size | `Semaphore` or the connection pool | `limitedParallelism`, `Semaphore`, `Channel` |
| Biggest risk | Exhausted pool | Overloads the systems behind it. Deadlocks are not reported, see [19.6](#196-finding-the-problem) | A blocking call in the wrong dispatcher |

**Measured** (tested)

| Work | Platform threads | Virtual threads | Coroutines |
|---|---|---|---|
| 10,000 tasks that wait 100 ms | 5.1 s with a pool of 200 | 0.2 s | 0.35 s with `delay` |
| 400 calculations | 0.7 s with one thread per core | 0.7 s | 0.7 s |

Waiting becomes cheap, calculating does not become faster.

## 19.2 Choosing

```mermaid
flowchart TB
    q0(["Concurrent work"]):::start --> q1{"Mostly<br/>calculating?"}:::decision
    q1 -- yes --> cpu["One thread per core,<br/>or Dispatchers.Default"]:::step
    q1 -- no --> q2{"Streams, time limits or<br/>related subtasks?"}:::decision
    q2 -- yes --> q3{"Do the calls suspend?"}:::decision
    q3 -- yes --> cor["Coroutines"]:::step
    q3 -- no --> mix["Coroutines, blocking calls<br/>in Dispatchers.IO"]:::step
    q2 -- no --> q4{"Many blocking calls<br/>at the same time?"}:::decision
    q4 -- yes --> virt["Virtual threads,<br/>limited by a semaphore"]:::step
    q4 -- no --> plain["Plain sequential code"]:::step

    classDef start fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef step fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef decision fill:#fef9c3,stroke:#ca8a04,color:#713f12
```

**Remember**
- The most common right answer is no concurrency at all.
- A service that handles one request per thread and calls JDBC gains most from virtual threads. Rewriting it with coroutines gains little.
- Both can be combined: a dispatcher on virtual threads runs blocking calls below a coroutine scope.
- With cheap threads, the limit moves to the next system. Before, the pool of 200 also protected the database.

```kotlin
// java.util.concurrent.Semaphore: at most 10 calls at the same time, however many virtual threads there are
private val permits = Semaphore(10)

fun <T> limited(call: () -> T): T {
    permits.acquire()
    try {
        return call()
    } finally {
        permits.release()
    }
}
```

If a connection pool sets the limit already, a second semaphore is unnecessary.

**Code:** [ParallelLimit.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/limits/ParallelLimit.kt)

**Traps**
- **A time limit does not stop a blocking call.** `withTimeoutOrNull(50)` around `withContext(Dispatchers.IO) { Thread.sleep(500) }` returned after 500 ms. With `runInterruptible(Dispatchers.IO)` it returned after 50 ms (tested). This works only if the library reacts to interrupts. For JDBC and HTTP, set the time limit of the driver as well. Code: [BlockingCalls.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/limits/BlockingCalls.kt).
- **`ThreadLocal` does not follow a coroutine.** After one suspension, more than 990 of 1,000 coroutines read a wrong value. With `asContextElement` none did (tested). This affects logging context, security context and transactions.
- **`ThreadLocal` as a cache is useless with virtual threads,** because every task has a new thread.
- **Pinning:** up to JDK 23, a virtual thread that blocks inside `synchronized` also blocks its platform thread. Since JDK 24 this is solved. Native code and class initialization remain. `ReentrantLock` is therefore no longer needed only for this reason.

**Read:** KtCoroutines "Dispatchers" p. 100, virtual threads p. 113

**Sources:** [Virtual threads, Oracle guide](https://docs.oracle.com/en/java/javase/25/core/virtual-threads.html) | [JEP 491: no pinning in synchronized](https://openjdk.org/jeps/491) | [Structured concurrency final in JDK 28](https://www.infoq.com/news/2026/10/jep-543-jdk-28/)

## 19.3 The POSA patterns today

**Gist:** POSA2 (2000) and POSA4 (2007) describe the building blocks that libraries and the language provide today. The forces and drawbacks are still valid, the implementations mostly not.

**Structure: where threads live**

| Pattern | Idea | Drawback named in the book | Today |
|---|---|---|---|
| Reactor | One loop waits for events and calls handlers | One slow handler stops all others. Hard to debug | Netty, event loops. Write no loop yourself |
| Proactor | Start an operation, handle its completion later | Program flow is torn apart. Cancelling is hard | Suspending function: the same effect with sequential code |
| Half-Sync/Half-Async | Asynchronous layer below, simple blocking layer above, a queue between | Cost of crossing the boundary | Virtual threads do this in the JDK. With coroutines `Channel` and `withContext` |
| Leader/Followers | Threads take turns waiting for events, no queue between | Complex. Requests cannot be reordered or dropped | Only inside servers and middleware |
| Active Object | The call returns immediately, another thread executes | Overhead for small methods. Order hard to follow | Coroutine that owns the state and reads a channel, see [19.4](#194-protecting-state) |
| Monitor Object | One method at a time, waits on a condition | Contention, and nested monitors can block forever | `synchronized`, `ReentrantLock` with `Condition`, or better a ready-made queue |
| Future | A placeholder for a result that comes later | Asking for it at once makes the call synchronous again | `Deferred`, `CompletableFuture` |

**Synchronization: how state is protected**

| Pattern | Idea | Today |
|---|---|---|
| Immutable Value | Nothing changes, so nothing needs a lock | `val` and data classes. First choice |
| Copied Value | Every thread has its own copy | Needed only for mutable types from Java |
| Scoped Locking | The lock is released on every way out | `withLock`. Never call `lock` and `unlock` by hand |
| Thread-Safe Interface | Public functions lock, private ones trust that the lock is held | Still the best structure. Required for `Mutex`, which is not reentrant |
| Guarded Suspension | Wait until a condition holds | `Channel`, `BlockingQueue`, `StateFlow.first { }` |
| Strategized Locking | The kind of lock is a parameter | Rarely worth it. The book warns of too much flexibility too |
| Double-Checked Locking | Check before and after taking the lock | `by lazy`, see [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking) |
| Thread-Specific Storage | Global access, but one value per thread | Coroutine context or parameters. The book itself warns that it hides dependencies |

**Outdated:** For double-checked locking in C++, POSA2 recommends `volatile` against compiler optimizations and memory barriers only for certain processors. This is not sufficient by the standard, see [17.20](17-kotlin-solutions.md#comparison-with-c). POSA4 is more careful and points to the missing memory model of C++ at that time.

**Active Object or Monitor Object?** A monitor runs in the thread of the caller and suits small objects. An active object has its own thread and suits larger components that must order or prioritize requests.

**Read:** POSA4 ch. 15-16 first, it is shorter and more careful | POSA2 ch. 3-5 for consequences and variants

## 19.4 Protecting state

**Gist:** The best lock is the one you do not need. Go through this list from the top and stop at the first point that works.

1. **Share nothing.** Pass results back instead of writing into a common object.
2. **Share only immutable data.** Replace the whole object with one atomic reference, see [17.4](17-kotlin-solutions.md#174-shared-state-that-is-mostly-read).
3. **Use a ready-made structure:** `ConcurrentHashMap`, `AtomicLong`, `BlockingQueue`, `Channel`.
4. **Give the state one owner.** Others send it messages.
5. **Use a lock.**
6. **If several processes are involved, let the database decide.** No lock inside a process helps there.

**One owner** (tested with 100 senders and 100,000 bookings)

```kotlin
class Ledger(scope: CoroutineScope) {
    private sealed interface Command
    private class Book(val amount: Long) : Command
    private class Read(val reply: CompletableDeferred<Long>) : Command

    private val commands = Channel<Command>(64) // limited, so that fast senders have to wait

    private val owner = scope.launch {
        var balance = 0L // only this coroutine touches it
        for (command in commands) when (command) {
            is Book -> balance += command.amount
            is Read -> command.reply.complete(balance)
        }
    }

    init {
        owner.invokeOnCompletion { commands.cancel() } // nobody waits for a place any more
    }

    suspend fun book(amount: Long) = commands.send(Book(amount))

    suspend fun balance(): Long {
        val reply = CompletableDeferred<Long>(parent = owner) // ends together with the owner
        try {
            commands.send(Read(reply))
            return reply.await()
        } finally {
            reply.cancel() // no effect after a reply. Otherwise it would stay attached to the owner
        }
    }
}
```

- The owner must not send to itself, and two owners must not wait for each other: with full channels, both stop.
- **Think about the end of the owner.** Three things are needed (tested): the reply is a child of the owner, the channel is cancelled when the owner ends, and a caller that gives up cancels its reply. Without the first two, callers wait forever. Without the third, each cancelled caller leaves an object behind.
- `book` returns when the command is in the queue, not when it is booked. If the owner is cancelled, waiting commands are lost.
- An exception in the owner ends it for everyone. Check the arguments before sending.

**Code:** the same account in three protected forms with one common test: [synchronized](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/state/SynchronizedAccount.kt) | [Mutex](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/state/MutexAccount.kt) | [one owner](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/state/OwnedAccount.kt). The mistake: [UnsafeAccount.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/state/UnsafeAccount.kt)

## 19.5 Rules for locks and Mutex

| Rule | Reason |
|---|---|
| Say what the lock protects, next to the lock | A lock works only if every access uses it, reading too |
| Hold it as briefly as possible | 50 calls of 20 ms took 1,020 ms with the lock held, and 21 ms with the lock only around the update (tested) |
| Never hold it during a remote call | The slowest system then determines the speed of all callers |
| Call no foreign code while holding it: listeners, callbacks, overridable functions | They may take another lock, or call back |
| Several locks: always in the same order | Prevents circular waiting |
| Public functions lock, private ones do not | Prevents self-deadlock |
| Always `withLock` | Releases the lock after an exception too. By hand it goes wrong easily: with `mutex.lock()` inside the `try`, a coroutine that is cancelled while waiting releases the lock of another one (tested) |
| Waiting should have a limit where a sensible reaction exists | `tryLock` with a time, `withTimeoutOrNull` around `Mutex.withLock` |
| Check conditions in a loop after `wait` or `await` | A thread can wake up although the condition does not hold |

**Which lock**

| Situation | Use |
|---|---|
| Blocking code, simple case | `synchronized` |
| Blocking code with time limit, interruption or several conditions | `ReentrantLock` |
| The protected section suspends | `Mutex` |
| Mostly reading, short | Immutable object in an `AtomicReference`, not a read-write lock |
| Limiting the number, not excluding | `Semaphore` |

- `Mutex` belongs to a coroutine, `ReentrantLock` to a thread. A coroutine may continue on another thread, and only the owning thread may release a `ReentrantLock`. Kotlin 2.5 rejects `delay` inside `ReentrantLock.withLock` (tested).
- `Mutex` is not reentrant. A second `lock` by the same coroutine waits forever (tested).

**Fixed order** (tested with 200,000 transfers in both directions)

```kotlin
class Account(val id: String, var balance: Long) {
    val lock = ReentrantLock() // protects balance
}

/** Returns false if the balance does not cover the amount. */
fun transfer(from: Account, to: Account, amount: Long): Boolean {
    require(from.id != to.id) { "Same account" }
    require(amount > 0) { "Amount must be positive: $amount" } // otherwise the money flows backwards
    val (first, second) = if (from.id < to.id) from to to else to to from
    return first.lock.withLock {
        second.lock.withLock {
            if (from.balance < amount) return false // checked under the lock. withLock releases both
            from.balance -= amount
            to.balance += amount
            true
        }
    }
}
```

With `from.lock` before `to.lock`, two opposite transfers block each other (tested). The same rule applies to rows in the database: update them in the order of their key.

**Code:** [Transfer.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/locks/Transfer.kt) with and without order | [DailyLimit.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/locks/DailyLimit.kt) for self-deadlock with `Mutex`

**Four forms of deadlock in one process**

| Form | Example | Prevention |
|---|---|---|
| Circular waiting | Two locks in different order | Fixed order |
| Self-deadlock | Function with `Mutex` calls another one with the same `Mutex` | Thread-Safe Interface |
| Nested monitor lockout | Waiting for a condition releases the inner lock, but not the outer one. Nobody can reach the code that would fulfil the condition | Never wait while holding another lock |
| Exhausted pool | A task waits for a second task in the same full pool | Separate pools, or do not wait. With one virtual thread per task it did not occur (tested) |

**Read:** JCIP ch. 10 | POSA4 ch. 16 (introduction, Thread-Safe Interface) | POSA2 ch. 5 (Monitor Object, nested monitor lockout)

## 19.6 Finding the problem

**Do not rely on automatic deadlock detection.** The JVM finds only some of them (tested with JDK 21). The first two rows are checked by [UnsafeTransferTest](../concurrency/src/test/kotlin/ch/typedef/design/concurrency/locks/UnsafeTransferTest.kt) for `ReentrantLock` and `findDeadlockedThreads`, and hold for JDK 25 as well:

| Deadlock between | `findDeadlockedThreads` and `jcmd Thread.print` |
|---|---|
| Platform threads with `ReentrantLock` | Reported |
| Virtual threads with `ReentrantLock` or `synchronized` | Not reported. The threads do not even appear in `Thread.print` |
| Coroutines with `Mutex` | Not reported |
| Tasks waiting in an exhausted pool | Not reported |
| Two objects during initialization | Not reported, threads appear as `RUNNABLE` |

| Tool | Shows | Status |
|---|---|---|
| `jcmd <pid> Thread.print` | Platform threads with locks | Tested |
| `jcmd <pid> Thread.dump_to_file <file>` | Virtual threads too. In JDK 21 the stack, but no information about locks | Tested |
| JFR event `jdk.VirtualThreadPinned` | Virtual threads that block their platform thread | From the documentation |
| `DebugProbes` from `kotlinx-coroutines-debug` | Running and waiting coroutines with their creation point | From the documentation |
| `runTest` | Order and time limits with virtual time. No real parallelism | Used in `patterns-gof` |
| Barrier in the test | Forces a certain overlap, see [UnsafeTransferTest](../concurrency/src/test/kotlin/ch/typedef/design/concurrency/locks/UnsafeTransferTest.kt) and [UnprotectedHolderTest](../patterns-gof/src/test/kotlin/ch/typedef/design/patterns/gof/singleton/classic/UnprotectedHolderTest.kt) | Used in `patterns-gof` and `concurrency` |
| [Lincheck](https://kotlinlang.org/docs/lincheck-guide.html) | Goes through possible orders of execution systematically, finds deadlocks too | From the documentation |
| [jcstress](https://github.com/openjdk/jcstress) | Errors in the use of the memory model | From the documentation |

**Remember**
- Take three dumps with a few seconds between them. What does not move is the problem.
- Give threads and coroutines names (`CoroutineName`).
- In operation, a waiting time that grows is the earliest sign. Measure the time spent waiting for a lock, a connection and a pool.
- A test for a deadlock needs an upper time limit itself. Otherwise the build hangs instead of failing.
- A test that passes a thousand times proves nothing. Prefer a design that needs no such test.

## 19.7 Distributed deadlocks

**Gist:** Several processes wait for each other in a circle. Each one looks healthy, and no tool sees the whole circle.

```mermaid
sequenceDiagram
    participant C as Clients
    participant A as Service A, 2 threads
    participant B as Service B
    C->>A: 2 requests, both threads busy
    A->>B: 2 calls, A waits
    B->>A: 2 calls back for a price
    Note over A,B: no free thread in A,<br/>each waits for the other
    C->>A: further requests queue up
```

We rebuilt this with two pools in one process: without a time limit, no request had finished after one second and A answered nothing else. With a limit of 200 ms, A was usable again (tested). The JVM reported nothing in either case.

**Code:** [CircularServices.kt](../concurrency/src/main/kotlin/ch/typedef/design/concurrency/services/CircularServices.kt)

| Form | How it arises | Prevention |
|---|---|---|
| Circular calls | A calls B, B calls A, all threads are busy. Often only under load | No synchronous cycles. Send the required data along, or answer with an event |
| Locks across services | A holds a row and calls B. B needs the same row, or a row held by another request that waits for A | No remote call inside a database transaction |
| Two databases | Two processes change the same records in both, in opposite order. Each database sees only its half | One owner per record. Saga instead of a common transaction, see [8.4](08-integration-and-messaging.md#84-outbox-saga-process-manager) |
| Full queues | A cannot send because the queue to B is full. B cannot, because the queue to A is full | Never stop receiving in order to send. Reject instead of waiting |
| Lost lock | The owner crashes, the lock remains | Lock with an expiry time (lease) |

**Rules**
1. **A time limit for every remote call, every wait for a connection and every database lock.** This does not prevent the circle, but it breaks it.
2. **The inner limit is shorter than the outer one.** Better still, pass the remaining time along. Otherwise B continues to work although A has given up.
3. **After a time limit the result is unknown,** not failed, see [17.21](17-kotlin-solutions.md#1721-patterns-with-coroutines). The repetition needs idempotency, see [8.3](08-integration-and-messaging.md#83-idempotency).
4. **Retry with a limit and a random delay,** see [17.9](17-kotlin-solutions.md#179-retry-with-a-limit). Without randomness, both sides collide again.
5. **Draw the call graph.** Every circle of synchronous calls is a possible deadlock.
6. **Separate limits per target system** (bulkhead), so that a slow B does not use up all resources of A.

**Distributed locks: only if nothing else works**

- An expiry time is necessary, but not sufficient. A process can be paused for longer than the lease, for example by garbage collection, and then continue to write without knowing that it has lost the lock.
- The storage therefore has to check too: every lock comes with an increasing number (fencing token), and the storage rejects writes with an older number.
- In a database, a version column does the same without a lock service:

```sql
UPDATE payment_order
SET status = 'RELEASED', version = version + 1
WHERE id = :id AND version = :version
```

If no row was changed, someone else was faster. Read again and decide again.

**Read:** ReleaseIt ch. 5 (timeouts, bulkheads) | [Kleppmann: How to do distributed locking](https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html)

## 19.8 Checklist for reviews

- [ ] Is concurrency necessary here?
- [ ] Who owns each piece of mutable state?
- [ ] Does each lock say what it protects?
- [ ] Does a remote call, a callback or a suspension happen while a lock is held?
- [ ] Is there a fixed order where several locks are needed?
- [ ] Does every wait have a limit, and is the reaction to it correct?
- [ ] Does every blocking call run in `Dispatchers.IO` or in a virtual thread?
- [ ] Is every queue limited, and what happens when it is full?
- [ ] Who ends the task when the caller no longer needs it?
- [ ] Can this service be called back by a system that it is waiting for?

To practise: [review exercises](20-review-exercises.md)

---

[Project](../README.md) | [Overview](README.md)
