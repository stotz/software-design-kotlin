# 10. Concurrency

[Project](../README.md) | [Overview](README.md)

## 10.1 Thread safety

**Gist:** Problems arise from shared mutable state. Do not share it, do not mutate it, or synchronize access.

**Remember:** Synchronization ensures visibility as well as atomicity. A field without it may show stale values.

**Read:** JCIP ch. 2-4, 16

> **Kotlin:** Immutable collections in a `var` do not solve visibility. If only the writes are locked, the property also needs `@Volatile`.

**Kotlin solution:** see [17.4](17-kotlin-solutions.md#174-shared-state-that-is-mostly-read), [17.5](17-kotlin-solutions.md#175-check-and-update-across-a-suspension)

## 10.2 Practical building blocks

| Topic | Read |
|---|---|
| Concurrent collections, queues, latches, caches | JCIP ch. 5 |
| Executors and thread pools | JCIP ch. 6, 8 |
| Cancellation and shutdown | JCIP ch. 7 |
| Deadlocks | JCIP ch. 10, see [19.5](19-threads-and-coroutines.md#195-rules-for-locks-and-mutex) |
| Performance and scalability | JCIP ch. 11 |
| Testing concurrent code | JCIP ch. 12 |

> **Kotlin:** `getOrPut` on a `ConcurrentHashMap` may run the factory more than once under contention. For expensive or closeable objects use `computeIfAbsent` or a cache library.

**Kotlin solution:** see [17.6](17-kotlin-solutions.md#176-load-a-value-only-once)

## 10.3 Architecture of concurrent systems

**Gist:** Decide where threads live and where data is handed over.

**Read:** POSA4 ch. 15-16 | POSA2 ch. 3, 5 | PragProg ch. 6

**Details:** choice between threads, virtual threads and coroutines, rules for locks and deadlocks in [section 19](19-threads-and-coroutines.md)

## 10.4 Coroutines and structured concurrency

**Gist:** A coroutine suspends instead of blocking a thread. Structured concurrency ties every coroutine to a scope: the parent waits for its children, cancellation goes down, failures go up.

**Structure and scopes**
- Prefer a suspending function with `coroutineScope` over launching on an external scope. The caller then waits for the work, sees its failures and can cancel it.
- Work that must outlive the caller belongs on an injected background scope with a `SupervisorJob`, a dispatcher and an exception handler. Avoid `GlobalScope`.
- `Job()` or `SupervisorJob()` passed to `launch` or `withContext` detaches the coroutine from its parent. For independent children use `supervisorScope`.

**Cancellation and exceptions**
- Cancellation is cooperative. Long loops without suspension need `ensureActive()` or `yield()`.
- Never swallow `CancellationException`. A generic `catch (e: Exception)` and the standard `runCatching` both do this around suspending code.
- A time limit inside `launch` is a `CancellationException` too. The coroutine ends without a message, and its work is missing in the result. Turn it into a normal failure, see [17.7](17-kotlin-solutions.md#177-catching-errors-in-suspending-code).
- `async` reports a failure to `await` and to its scope. In a `supervisorScope` it disappears if nobody calls `await`, see [17.22](17-kotlin-solutions.md#1722-failures-with-async).
- `try`/`catch` around `launch` catches nothing from inside the coroutine. Catch inside it or around `coroutineScope`.
- Suspending cleanup in `finally` needs `withContext(NonCancellable)`.

**Dispatchers and shared state**
- `Dispatchers.Default` is for CPU work, `Dispatchers.IO` only for blocking calls. The function that blocks sets the dispatcher itself.
- The thread limit of `Dispatchers.IO` is shared by the whole application. Give heavy blocking services their own limit with `Dispatchers.IO.limitedParallelism(n)`.
- Coroutines do not remove race conditions. The simplest protection is a dispatcher limited to one thread.
- That dispatcher protects only the code between two suspension points. If a check and the following update are separated by a suspending call, other coroutines run in between. Use `Mutex` for such a sequence.
- `Mutex` is not reentrant and can deadlock on itself.

**Flow and channels**
- Use `Flow` for streams requested on demand, `StateFlow` for current state, `Channel` for handing work over. `SharedFlow` without replay drops events when nobody is subscribed.
- `trySend` does not wait. If the result is ignored, a full buffer loses elements silently.
- In `callbackFlow`, report errors with `close(cause)`. `cancel(CancellationException(...))` can make the failure look like a normal cancellation.
- Channels and flows live in memory. Work that must survive a restart needs a persistent queue or an outbox (see section [8](08-integration-and-messaging.md)).
- `retry` without a limit repeats forever. Set a maximum and an increasing delay with jitter.
- A function that returns `Flow` should not be suspending. For a single value, use a suspending function instead.

| Topic | Read in KtCoroutines |
|---|---|
| How suspension works | "How does suspension work?" p. 25, "Coroutines under the hood" p. 41 |
| Structured concurrency | "Starting coroutines" p. 62 |
| Dispatchers, virtual threads | "Dispatchers" p. 100, virtual threads p. 113 |
| Cancellation | "Cancellation" p. 140 |
| Exceptions, supervision | "Exception handling" p. 166 |
| Building scopes | "Constructing a coroutine scope" p. 179 |
| Shared mutable state | "Synchronizing access to mutable state" p. 189, comparison p. 211 |
| Testing with virtual time | "Testing Kotlin Coroutines" p. 219, "Testing flow" p. 390 |
| Channels and select | "Channel" p. 258, "Select" p. 279 |
| Flow basics | "Hot and cold data sources" p. 285, "Flow introduction" p. 292, "Understanding Flow" p. 303 |
| Flow in use | "Flow building" p. 314, lifecycle and `retry` p. 327, processing p. 341 |
| SharedFlow, StateFlow | p. 375 |
| Patterns per layer | "Common use cases" p. 408 |
| Calling from Java | "Using coroutines from other languages" p. 431 |
| Scope or suspending function? | p. 443 |
| Checklist for code reviews | "Best practices" p. 447 |

> **Note:** JCIP is from 2006. The memory model and the reasoning remain valid, for new Kotlin code KtCoroutines is the practical guide. It covers virtual threads (Java 21+) only as a dispatcher for unavoidable blocking calls.

**Kotlin solution:** see [17.5](17-kotlin-solutions.md#175-check-and-update-across-a-suspension) to [17.11](17-kotlin-solutions.md#1711-external-processes), and [17.21](17-kotlin-solutions.md#1721-patterns-with-coroutines) to [17.25](17-kotlin-solutions.md#1725-events-that-must-arrive)

**Practice:** [review exercises](20-review-exercises.md)

---

[Project](../README.md) | [Overview](README.md)
