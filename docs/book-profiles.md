# Book profiles

[Project](../README.md) | [Overview](README.md)

Strengths and weaknesses after a complete reading, or after the parts named under Basis. Page numbers are the printed ones. "Tested" means reproduced with a small program of our own (Kotlin 2.2, JVM 21; for KtAdvanced, SAPAP, BSRS and ApiSec Kotlin 2.5, for ApiPatterns and TDS JavaScript).

## EffKotlin - Effective Kotlin (3rd, Dec 2026)

**In short:** The best single book on idiomatic Kotlin for experienced developers. Strong on language and class design, thin on testing, DI and library evolution.

**Strengths**
- Explains rules through counterexamples and names their price, for example for abstraction (Item 26) and for DRY versus single responsibility (Item 19).
- Covers the contracts of `equals`, `hashCode` and `compareTo` thoroughly (Items 42-44).
- Current: explicit backing fields (p. 26), `copy` visibility (p. 250), name-based destructuring (p. 253), JDK 21 pitfall (p. 407).

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Item 1, p. 13 | Bank balance as `Double`. The book itself recommends `BigDecimal` on p. 94 | Money type, see [17.1](17-kotlin-solutions.md#171-money-type) |
| Item 2, p. 39 | Locks only the writes. Readers may see stale values | `AtomicReference` or `@Volatile`, see [17.4](17-kotlin-solutions.md#174-shared-state-that-is-mostly-read) |
| Item 7, p. 72 | Recommends `runCatching` without mentioning `CancellationException`, which does not occur in the whole book | See [17.7](17-kotlin-solutions.md#177-catching-errors-in-suspending-code), KtFunctional p. 214 |
| Item 44, p. 303 | `compareTo` uses only the surname, against the contract stated on p. 301 | See [17.3](17-kotlin-solutions.md#173-ordering-that-matches-equality) |
| Item 49, p. 331-333 | `getOrPut` can load several times (tested). Recommends soft references, the Caffeine documentation prefers a maximum size | See [17.6](17-kotlin-solutions.md#176-load-a-value-only-once) |
| Item 52 | Generic type arguments are missing among the boxing cases | See [16.2](16-kotlin-in-practice.md#162-language-features-that-replace-patterns) |
| Item 60, p. 411 | Sorted set ordered by date only, loses articles with the same date (tested) | See [17.3](17-kotlin-solutions.md#173-ordering-that-matches-equality) |
| Items 33, 37 | Nothing on binary compatibility of default arguments and data classes | See [17.14](17-kotlin-solutions.md#1714-extending-a-public-function) |

- Some benchmarks are old, for example on a 2013 laptop (p. 381). Take the direction from them, not the numbers.
- Many examples come from Android. The rules transfer, the scenarios often do not match a backend.

**Read first:** Items 1, 3, 7, 14, 19, 26-28, 32, 37, 39, 42-44, 52, 54

**Skim or skip:** Items 4, 18, 24, 50, 57 | Item 9 (tests, use UnitTest) | Item 35 (DI, use DI-PPP) | Item 2 (concurrency, use JCIP and KtCoroutines)

## KtCoroutines - Kotlin Coroutines: Deep Dive (4th, Dec 2026)

**In short:** The reference for understanding coroutines, cancellation and testing. For a backend with money or messages, reliability must come from other books.

**Strengths**
- Builds a sound mental model: suspension (p. 25), structured concurrency (p. 67), and Flow derived step by step from a lambda (p. 303).
- Cancellation and exceptions are explained through typical mistakes, with exercises and solutions (p. 140-178, p. 474).
- Very good chapter on testing with virtual time (p. 219), including flows (p. 390).
- Compares the synchronization tools and measures them (p. 211, p. 494).

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| p. 323, p. 415 | API error reported with `cancel(CancellationException(...))`. Tested: a collector started with `launch` ends without the exception handler being called | `close(cause)`, see [17.8](17-kotlin-solutions.md#178-callback-api-as-flow) |
| p. 273, p. 324 | Result of `trySend` ignored. Tested: with a slow collector most elements are lost | `trySendBlocking`, see [17.8](17-kotlin-solutions.md#178-callback-api-as-flow) |
| p. 435 | Callback is called inside the `try`. Tested: if it throws, it is called a second time with a failure | Call it outside the `try`, see [17.7](17-kotlin-solutions.md#177-catching-errors-in-suspending-code) |
| p. 413 | `exec` returns before the process ends, so the dispatcher limit does not limit processes. Arguments are concatenated into one command string | `ProcessBuilder` and waiting for the end, see [17.11](17-kotlin-solutions.md#1711-external-processes) |
| p. 482 | Solution calls blocking storage without a dispatcher, against the rule on p. 474, and retries recursively without limit | Dispatcher for the blocking calls, retry as in 17.9 |
| p. 484, p. 497, p. 498 | Shared fields without `@Volatile` that are read outside the protection. The solution on p. 487 does it correctly | See [17.4](17-kotlin-solutions.md#174-shared-state-that-is-mostly-read) |
| p. 133, p. 241 | Order, invoice and delivery started in parallel. Notifications sent first, marked later, so they can be sent twice | Outbox and message ID, see [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once) |
| p. 274-275 | Text explains a bounded buffer, the code uses `UNLIMITED` | Bounded channel, see [17.10](17-kotlin-solutions.md#1710-bounded-processing) |
| p. 335-336 | Retries without a maximum | See [17.9](17-kotlin-solutions.md#179-retry-with-a-limit), background in ReleaseIt |
| p. 361 | Suspending function that returns `Flow`, against the best practice on p. 457 | See [10.4](10-concurrency.md#104-coroutines-and-structured-concurrency) |
| p. 418 | Suggests a rate limiter for limiting concurrent calls. A rate limiter limits calls per period | `Semaphore` (p. 419) or bulkhead, see [17.10](17-kotlin-solutions.md#1710-bounded-processing) |

- **Missing:** database transactions with coroutines, orderly shutdown of background scopes, debugging and monitoring in production.
- Android dominates the examples. Spring and Ktor appear briefly (p. 81, p. 182, p. 422).

**Read first:** p. 25-40, 62-76, 100-121, 140-212, 219-251, 443-460

**Skim or skip:** Under the hood p. 41 (interesting, rarely needed) | Select p. 279 | Android parts p. 183, p. 245 | Other platforms p. 431 (only for Java callers)

## KtAdvanced - Advanced Kotlin (2nd, Dec 2026)

**In short:** A reference for selected topics, not a book to read from cover to cover. For a JVM backend, the chapters on Java interoperability, variance and delegation pay off most.

**Strengths**
- Java interoperability is very practical: annotation targets including the Kotlin 2.4 rules (p. 113-117), `@JvmStatic`, `@JvmOverloads`, functional interfaces for Java callers (p. 119-133), value classes (p. 108-110).
- Derives variance from the in and out positions instead of listing rules (p. 9-33). Useful pattern for partial updates (p. 22-23).
- Shows what the compiler generates for delegated properties, so `lazy` and custom delegates lose their magic (p. 51-91).
- Good explanation of incremental builds and multiple rounds in KSP (p. 265-272).

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| p. 77 | The setter shown as a replacement for `observable` assigns first and then passes the new value as the old one (tested) | Save the old value first, see [17.17](17-kotlin-solutions.md#1717-change-listeners-and-contracts) |
| p. 77-78 | Credits `observable` with better synchronization. The standard library neither locks nor marks the value as volatile (tested) | See [17.17](17-kotlin-solutions.md#1717-change-listeners-and-contracts) |
| p. 92 | Contracts only in top-level functions. Member functions compile as well (tested) | Kotlin documentation |
| p. 96 | Example whose contract does not fully match the behaviour, which the book admits | See [17.17](17-kotlin-solutions.md#1717-change-listeners-and-contracts) |
| p. 113-117 | Explains the annotation rules, but not the consequence for validation and persistence frameworks | See [17.15](17-kotlin-solutions.md#1715-annotations-and-nullability-at-the-java-boundary) |
| p. 128-130 | `@JvmOverloads` without a note on binary compatibility | See [17.14](17-kotlin-solutions.md#1714-extending-a-public-function) |
| p. 325-326 | The XML solution does not escape special characters, without saying so. For JSON the book mentions it (p. 212) | XML writer or generated classes, see [17.16](17-kotlin-solutions.md#1716-writing-xml) |
| p. 271-272 | Text and example contradict each other on which class is generated first | The explanation on p. 271 is correct |
| p. 299-307 | detekt setup and rule API of version 1. Version 2 has a new plugin ID and a new analysis API for rules | [detekt migration guide](https://detekt.dev/docs/next/introduction/migration) |

- **Missing:** JSpecify, GraalVM native image, limits of reflection in the Java module system, architecture tests with ArchUnit or Konsist. For JSpecify see [17.15](17-kotlin-solutions.md#1715-annotations-and-nullability-at-the-java-boundary), for architecture tests [17.18](17-kotlin-solutions.md#1718-enforcing-the-rules-in-the-build).
- Kotlin Multiplatform and JavaScript take up about 45 pages (p. 143-188).

**Read first:** p. 9-36, 37-50, 63-73, 103-142

**When needed:** Reflection p. 189 | KSP p. 253-273 | Static analysis p. 290-302

**Skim or skip:** Multiplatform and JavaScript p. 143-188 | Annotation processing p. 236 (kapt is in maintenance mode) | Compiler plugins p. 277 (good for understanding only)

## KtPatterns - Kotlin Design Patterns and Best Practices (3rd, 2024)

**Basis:** chapters 2 to 12 in full, chapter 1 (language basics) skimmed. **Page numbers are those of the PDF edition with 632 pages**, not the printed ones. Points marked "tested" were rebuilt in small programs with Kotlin 2.5, coroutines 1.8 and JVM 21. The Arrow, Ktor, Exposed and Vert.x parts were only read, not run.

**In short:** A friendly tour from the GoF patterns to coroutines, Arrow and two web frameworks. Good for an overview and for names. The concurrency chapters contain mistakes that should not reach production, so check every example before using it.

**Strengths**
- Shows for each GoF pattern what Kotlin turns into a language feature, short and entertaining (ch. 2-4). Faster to read than GoF itself.
- Chapter 8 collects concurrency patterns under common names: Deferred Value, Barrier, Scheduler, Pipeline, Fan-Out, Fan-In, Racing, Mutex, Sidekick. Few Kotlin books do that.
- Explains the fixed lock order as a remedy for deadlocks, directly after the Mutex.
- Good introduction to typed errors with Arrow, together with resources, retry schedules and circuit breaker (ch. 10).
- Builds the same service with Ktor and with Vert.x, which makes the two styles comparable (ch. 11-12).

**Weaknesses: concurrency**

| Where | Problem | Better |
|---|---|---|
| p. 390-391, p. 327 | Function returns a `Deferred` from `coroutineScope`. Text says "almost instantaneously", but the scope waits first. Three such calls run one after the other (tested) | [20.3](20-review-exercises.md#203-three-calls-in-parallel) |
| p. 327 | Says that a child failing in `coroutineScope` leaves its siblings alone. It cancels them (tested). The answers at the end of the book have it right | [17.22](17-kotlin-solutions.md#1722-failures-with-async) |
| p. 312 | `awaitTermination` before `shutdown` always waits for the full limit (tested). The 20 seconds in the text are the limit, not the time of the work, which needs about 10 | [20.7](20-review-exercises.md#207-a-nightly-run-with-a-thread-pool) |
| p. 323 | `withContext(Dispatchers.IO)` around a function that starts `async` on its own scope. The work stays on the dispatcher of that scope (tested) | Set the dispatcher in the function that blocks, see [10.4](10-concurrency.md#104-coroutines-and-structured-concurrency) |
| p. 362 | Says that a cold flow waits until every subscriber has received the value. Each collector has its own run, a slow one does not hold up the others (tested) | [10.4](10-concurrency.md#104-coroutines-and-structured-concurrency) |
| p. 376 | `offer` in `callbackFlow`. Does not compile with coroutines 1.8 (tested) | [17.8](17-kotlin-solutions.md#178-callback-api-as-flow) |
| p. 405 | Fan-in: nobody closes the result channel, the program does not end (tested) | [17.23](17-kotlin-solutions.md#1723-pipeline-fan-out-and-fan-in) |
| p. 408-409 | Racing with `select`: the loser is not cancelled and keeps the scope open, and a quick failure defeats a slower answer (tested) | [17.24](17-kotlin-solutions.md#1724-first-answer-wins) |
| p. 410 | Recommends racing for load balancing. It multiplies the load | One request to one instance, or a hedged request |
| p. 413 | `lock` inside the `try`. If the waiting coroutine is cancelled, `finally` releases a lock that **another** coroutine holds (tested). The book then shows `withLock`, which is right | [19.5](19-threads-and-coroutines.md#195-rules-for-locks-and-mutex) |
| p. 479 | Presents `CyclicBarrier` as a means to limit concurrency. All calls start at once, only the end is synchronized (tested with the one of the JDK: 24 of 24 in parallel) | `Semaphore`, see [17.10](17-kotlin-solutions.md#1710-bounded-processing) |
| p. 482-483 | Transactional variable around a mutable list that is changed in place. A rollback or a retry cannot undo that (by reading) | Immutable content, see [20.9](20-review-exercises.md#209-open-payments-on-a-screen) |
| p. 510-536 | Blocking JDBC transactions directly in Ktor handlers. The warning about blocking the event loop comes only in the Vert.x chapter, p. 560 (by reading) | `withContext(Dispatchers.IO)` or a suspending transaction |

**Weaknesses: other parts**

| Where | Problem | Better |
|---|---|---|
| p. 209-210, p. 579 | Sealed types: first "different modules or files", then "same file". Correct is: same module and same package, any file (files tested) | Kotlin documentation |
| p. 211 | Explains `internal` as visible in the package. It is the module | [3](03-boundaries-and-coupling.md) |
| p. 147-148, p. 470, p. 475 | Limits off by one: 15 characters are rejected although allowed, and a full box takes one more (comparison tested) | [20.1](20-review-exercises.md#201-a-batch-with-a-limit) |
| p. 147 | Decorator with `by` without the trap of functions that slip past it | [20.4](20-review-exercises.md#204-counting-with-a-decorator) |
| p. 455-460, p. 470 | Context receivers. Removed from the language, in Kotlin 2.5 the option has no effect and the code does not compile (tested) | Context parameters, see [16.5](16-kotlin-in-practice.md#165-context-parameters) |
| p. 474 | Calls the type of Arrow `Optional` and shows the methods of the Java class. In Arrow it is `Option`, while `Optional` belongs to the optics | Arrow documentation |
| p. 490-492 | Saga within one process. After a crash nobody runs the compensation, and other transactions see the intermediate states (by reading) | Stored state of the saga, see [8.4](08-integration-and-messaging.md#84-outbox-saga-process-manager) |
| p. 531 | Route for one ID returns all entries (by reading) | - |

- **Versions:** coroutines 1.7.3, Arrow 1.2.1, Ktor 2.3.9, Vert.x 4.5.6. Newer major versions exist for the last three, so take the ideas and not the code.
- **Missing:** testing of concurrent code, idempotency, outbox, virtual threads as an alternative.

**Read first:** ch. 8 for the names and pictures, then ch. 10 for typed errors

**Skim or skip:** ch. 1 | ch. 2-4 if GoF is known | ch. 6-7 (use KtCoroutines) | ch. 11-12 (use the documentation of the current versions)

## GoF - Design Patterns (1994)

**Basis:** chapter 1, the sections Applicability, Consequences, Implementation and Related Patterns of all 23 patterns, and the discussions in chapters 3 to 6. Not read: the case study in chapter 2 and the sample code.

**In short:** Still the best source for the reasons and costs behind the patterns. The implementations are out of date.

**Strengths**
- Consequences and variants of each pattern are discussed honestly, including the disadvantages.
- The discussions at the end of chapters 3, 4 and 5 separate similar patterns clearly.
- Two ways to find a pattern: by cause of redesign (from p. 24) and by what should vary (Table 1.2).
- Already states that language features make some patterns unnecessary, with Visitor as example (1.1).

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Singleton p. 127 | Lists only benefits. Global state, hidden dependencies and tests are not discussed. Destruction and shutdown order are missing too | One instance in the composition root, see [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking) |
| Singleton p. 127 | The lazy creation shown is not safe with several threads (tested) | See [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking) |
| Several patterns | Recommends Singleton for factories, facades and state objects | Pass the instance in, see [4.3](04-solid-ioc-di.md#43-di-patterns) |
| Observer p. 293 | Nothing on threads, failing observers or slow observers | `StateFlow`, `SharedFlow`, see [10.4](10-concurrency.md#104-coroutines-and-structured-concurrency) |
| Proxy p. 207 | Hiding the remote location is presented as a benefit | Make remote calls visible: timeout, error result, see [17.9](17-kotlin-solutions.md#179-retry-with-a-limit) |
| Factory Method p. 107, Template Method p. 325 | Variation through inheritance | Function parameters, see [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) |
| Command p. 233 | Replaying logged commands, without duplicates as a topic | Idempotency, see [8.3](08-integration-and-messaging.md#83-idempotency) and [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once) |
| Composite p. 163 | Prefers uniform treatment to type safety: `Add` also on leaves, failing at run time | Sealed type, children only in the group, see [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) |
| Sample code | C++ and Smalltalk before modern standards | 17.19 and the module `patterns-gof` |

**Missing:** concurrency and distribution (the book says so in chapter 1), see POSA2 and POSA4.

**Read first:** 1.6-1.8, then the discussions in chapters 3, 4 and 5

**When needed:** the individual pattern, starting with Applicability and Consequences

**Skim or skip:** sample code, Flyweight, Interpreter, appendices

## POSA1 - A System of Patterns (1996)

**Basis:** consequences of the patterns in chapters 2 and 3, the implementation of Layers, Pipes and Filters (in parts), error handling of Broker, and Publisher-Subscriber in full. Not read: most implementation sections and examples, chapter 4 beyond its introduction, chapters 5 to 8.

**In short:** The book that made architecture patterns a topic. Worth reading for the reasons and drawbacks, not for the code. For choosing a style today FundArch is better.

**Strengths**
- Names the price of every pattern, often more openly than newer books. Error handling in Pipes and Filters (p. 53) and the limits of parallel stages are examples.
- Rules for layers that still help: handle errors low, translate them on the way up, keep lower layers slim (p. 31).
- Explains push and pull for events, and a buffer with one reading position per consumer (p. 339). Both are current again.
- Compares neighbouring patterns, for example Broker with Forwarder-Receiver and Client-Dispatcher-Server.

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Layers, p. 31 | Technical layers for the whole system. Splitting by domain does not appear | [5.3](05-architecture.md#53-dependency-rule-clean-hexagonal-onion), [21.1](21-architecture-and-resource-patterns.md#211-architecture-patterns-today) |
| Broker, p. 99 | Suggests repeating requests and mentions "at most once" only briefly | Idempotency, see [8.3](08-integration-and-messaging.md#83-idempotency) |
| Model-View-Controller, p. 125, Presentation-Abstraction-Control, p. 145 | Written for desktop interfaces of the time | One-way data flow with immutable state |
| Reflection, p. 193 | Presents changing a running system as easy, before the drawbacks follow | Sealed types, configuration, generated code |
| Consequences in general | Efficiency is measured in indirections. Operation, monitoring and security hardly appear | ReleaseIt, SecDesign |

**Read first:** Layers, Pipes and Filters, Publisher-Subscriber, each Problem and Consequences

**Skim or skip:** Presentation-Abstraction-Control, View Handler, Blackboard unless you have exactly this problem | code examples in C++ and Smalltalk

## POSA2 - Patterns for Concurrent and Networked Objects (2000)

**Basis:** problem, solution, consequences and parts of the variants of the 13 patterns in chapters 3 to 5. Not read: implementation sections, chapters 1, 2, 6 to 8.

**In short:** Still useful for the reasons and costs behind concurrency designs. The code is C++ from before the memory model.

**Strengths**
- Every pattern lists its drawbacks openly, for example hard debugging with Reactor and Proactor.
- Explains nested monitor lockout with a short example that is still valid today.
- Separates who runs the code (Active Object, Monitor Object) from how access is protected (chapter 4).

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Double-Checked Locking, ch. 4 | Relies on `volatile` and on memory barriers for single processors | [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking), POSA4 ch. 16 |
| Active Object, ch. 5 | Six participants for something a coroutine with a channel does today | [19.4](19-threads-and-coroutines.md#194-protecting-state) |
| Proactor, ch. 3 | Completion handlers split the program flow | Suspending functions |
| All of ch. 3 | Written for people who build servers and middleware | Use the pattern to understand Netty, do not implement it |

**Missing:** structured concurrency, cancellation of subtasks, virtual threads, deadlocks across services

**Read first:** consequences of Monitor Object, Active Object and Half-Sync/Half-Async, then Thread-Safe Interface

**Skim or skip:** implementation sections, Leader/Followers and Asynchronous Completion Token unless you build middleware

## POSA3 - Patterns for Resource Management (2004)

**Basis:** consequences of all ten patterns, problem and solution of most of them, implementation sections except Lookup and Partial Acquisition, chapter 5. Not read: the case studies in chapters 6 and 7, chapters 8 and 9.

**In short:** Short, and the only volume about a topic that everyone meets: connections, caches, memory. The order acquire, keep, release is excellent. The code is too simple and leaves out the difficult part.

**Strengths**
- Gives a common vocabulary for decisions that are otherwise made by accident: early or late, pool or cache, who releases.
- Separates pool and cache by one clear question: does it matter which one you get?
- Advises to improve the acquisition itself before adding a cache.
- The patterns refer to each other, for example a cache with an evictor, a pool that is filled early.

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Pooling, ch. 3 | The text demands a maximum, the code opens a new connection every time. Nothing on waiting, exhaustion or checking connections (by reading) | [21.8](21-architecture-and-resource-patterns.md#218-pool) |
| Caching, ch. 3 | The entry stays in the map while it is in use. Two users get the same connection (rebuilt and tested). Map without protection | [21.9](21-architecture-and-resource-patterns.md#219-cache-and-evictor) |
| Lazy Acquisition, ch. 2 | Flag checked without a lock. The remark on several threads appears only under Known Uses | [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking) |
| Leasing, ch. 4 | No word on a holder that continues after its lease has expired, although it calls the release safe | [21.10](21-architecture-and-resource-patterns.md#2110-lease) |
| Coordinator, ch. 3 | Promises that all or none complete. A crash of the coordinator is missing, and "three-phase commit" means undoing after the commit | [21.11](21-architecture-and-resource-patterns.md#2111-several-participants-one-result) |
| Resource Lifecycle Manager, ch. 3 | Recommends Singleton if there is only one | Composition root, see [4.3](04-solid-ioc-di.md#43-di-patterns) |

**Missing:** behavior under overload, idempotency, sizes and measured values

**Read first:** Pooling, Caching, Leasing, then chapter 5 with its four steps

**Skim or skip:** Lookup (task of the platform today), case studies on mobile networks

## POSA4 - A Pattern Language for Distributed Computing (2007)

**Basis:** chapters 15 and 16 in full. The other chapters have not been read yet, so this is not a judgement of the whole book.

**In short:** For concurrency the better entry than POSA2: about 45 pages, one to three per pattern, and more careful.

**Strengths**
- Begins with avoiding locks: immutable and copied values stand next to the lock patterns as equals.
- The introduction to chapter 16 explains lock scope, reentrancy and lock order in a few pages.
- Diagrams show which pattern leads to which.

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| All patterns | Too short to implement from | POSA2 for details, JCIP for Java |
| Copied Value, ch. 16 | Mostly a topic for C++. In Kotlin immutable values are enough | [19.4](19-threads-and-coroutines.md#194-protecting-state) |
| Ch. 15 | States itself that it is not a general guide to concurrency models | [19.2](19-threads-and-coroutines.md#192-choosing), KtCoroutines |

**Read first:** introduction to chapter 16, then Immutable Value, Thread-Safe Interface and Future

## SAPAP - Software Architecture Patterns, Antipatterns, and Pitfalls (2026)

**Basis:** chapters 6, 8, 11, 16, 34 and 35 in full, chapters 5, 14, 31 and 36 for the most part, of the others the problem or the trade-offs. Searched for single terms in the chapters concerned before something was called missing. The diagrams were not seen.

**In short:** A good reference for decisions between services. Every pattern has the same structure with advantages, disadvantages and a way to check it in operation. As instructions for building it has gaps exactly where messages and money get lost.

**Strengths**
- Same structure everywhere. Two patterns can be compared in minutes.
- Names the price of each pattern and the influences that change the judgement.
- Antipatterns and pitfalls are treated as seriously as patterns (ch. 4, 5, 20, 21, 24, 28, 31, 32).
- "How to govern": how to notice later that a decision is no longer kept. Rare in books on patterns.
- Chapter 6 lists all places where messages get lost. Chapter 16 is honest about the cost of event sourcing.

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Ch. 11, p. 172 | Example 11-3 never fills the list of handled services, so nothing is undone (tested). In Example 11-2 the message is added instead of the service | [23.2](23-workflows-and-events.md#232-a-saga-that-survives-a-crash) |
| Ch. 11, 27 | Nothing on a crash of the orchestrator, on timeouts or on repeated calls | [23.2](23-workflows-and-events.md#232-a-saga-that-survives-a-crash) |
| Ch. 11, p. 169, 177 | Restoring the old value loses what others changed in between (calculated) | [23.3](23-workflows-and-events.md#233-undo-the-change-do-not-restore-the-old-value) |
| Ch. 6, p. 90 | Event is lost in a crash after acknowledging (tested), although the chapter promises the opposite. The outbox appears only in ch. 10 (p. 158) | [23.4](23-workflows-and-events.md#234-publishing-without-losing-events) |
| Ch. 8, p. 120-121 | A slow reader puts the old value back into the cache (tested). Not mentioned | [23.8](23-workflows-and-events.md#238-cache-aside-and-the-late-write) |
| Ch. 34, p. 486-489 | Counters changed by two threads without protection (tested). The processing loop also runs at full speed while waiting | [23.5](23-workflows-and-events.md#235-keeping-the-order-per-key) |
| Ch. 14, p. 201-203 | Card verification code in an event for all receivers | [23.6](23-workflows-and-events.md#236-what-belongs-in-an-event) |
| Ch. 16, p. 228-229 | Totals in the example do not match its events: 3,600 for the first invoice, shown are 2,000. The second has no items but a total of 1,600 | Calculate it yourself |
| Ch. 16, p. 236 | Commands repeated after a conflict, without distinguishing decisions made by people | [23.9](23-workflows-and-events.md#239-event-sourcing-questions-before-the-start) |
| Ch. 35, p. 498-499 | Automatic repair of the content, if necessary by an AI agent, without approval | [23.7](23-workflows-and-events.md#237-repairing-failed-messages) |

- The stars are estimates, as the authors say themselves (p. 508). See [23.10](23-workflows-and-events.md#2310-warning-signs-in-an-architecture) for how to use them.
- The examples are pseudocode. The authors suggest letting an AI turn it into code (p. 87). The gaps above would then come along.

**Read first:** ch. 9 with 27, 14 with 23, 6, 16, 36

**Skim or skip:** ch. 7 (Backend for Frontend) without user interfaces of your own | ch. 25, 30, 33 unless load is the problem | ch. 37 (definitions) if you know FundArch

## BSRS - Building Secure and Reliable Systems (2020)

**Basis:** chapters 5, 9 and 14 in full, chapter 13 up to p. 282, longer passages from 4, 6, 8, 12 and 15. The chapters on people, crisis and recovery from attacks (2, 16-21) were not read.

**In short:** The best book in this list on permissions, deployment and recovery. It explains reasons and side effects instead of listing measures. Much is built for Google. The ideas are not.

**Strengths**
- Treats reliability and security together and shows where they contradict each other, for example failing open or closed (p. 158-159) and rollback after a fix (p. 192-200).
- Chapter 5: least privilege with a worked example that compares four ways to distribute a configuration (p. 74-78).
- Chapter 9: recovery as part of the design. The minimum security version is a small idea with a large effect.
- Chapter 14: begins with the threats and assigns measures to them, with their limits (p. 312, 330).
- Considers people: pressure from superiors, tiring approvals, habits in an emergency.
- Free online.

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Ch. 5, p. 81-82 | Four eyes without implementation. Binding to the content is only hinted at | [24.3](24-security-and-recovery.md#243-four-eyes) |
| Ch. 5, p. 67 | Emergency access bypasses authorization completely | Relax it, but keep login and log, see [24.4](24-security-and-recovery.md#244-emergency-access) |
| Ch. 9, p. 196 | Nothing prevents a release whose minimum is higher than its own level | Check when creating it, see [24.8](24-security-and-recovery.md#248-rollback-and-its-limit) |
| Ch. 15, p. 352 | Logs should be unchangeable, but how changes become visible is not shown. Data protection is explicitly not a focus | [24.6](24-security-and-recovery.md#246-audit-log) |
| Ch. 14 | State of 2020: before SLSA and Sigstore | Their current documentation, see [24.7](24-security-and-recovery.md#247-does-production-run-what-was-reviewed) |
| Ch. 12, 13 | Examples in Go, C++ and Java, much about memory errors, which the JVM does not have | SecDesign for the JVM |
| Everywhere | One repository, one build system, teams of their own for each topic | Take the idea, start with the smallest step |

**Read first:** ch. 5, 9, 14, then 8

**Skim or skip:** ch. 10 (denial of service), 11 (certificate authority) unless you run such a service | ch. 18-19 without a security team

## ApiSec - API Security in Action (2020)

**Basis:** longer passages from chapters 3 to 11 and 13. Not read: the chapters on the Internet of Things (12 and most of 13) and the build-up of the sample application in between.

**In short:** The most useful of the API books here. It develops one application step by step, attacks it and repairs it. The reasons stay valid, the state of the standards is that of 2020.

**Strengths**
- Shows the attack first and then the protection, for example with JWT algorithms (p. 188-189) and foreign addresses (p. 361-368).
- Compares ways to pass on the user between services, with their weak points (p. 428-435).
- Separates scope from permission clearly (p. 223-224).
- Ch. 9 on access to single things is rare in other books.
- Java, so easy to transfer to Kotlin.

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Ch. 10, p. 364 | Check for private IPv6 addresses recognizes only those starting with `fd00` (tested) | [25.13](25-secure-and-reliable-apis.md#2513-fetching-foreign-addresses) |
| Ch. 13, p. 507-509 | Header is called `If-Matches`. Correct is `If-Match` | [25.3](25-secure-and-reliable-apis.md#253-changes-that-overwrite-others) |
| Ch. 7 | OAuth as of 2020, before RFC 9700 | [25.9](25-secure-and-reliable-apis.md#259-oauth-2) |
| Ch. 8, p. 282-285 | The example permits whatever no rule forbids. Reasoned, because roles are checked before, but dangerous as soon as the rules stand alone | Deny if no rule applies |
| Ch. 11, p. 410 | DPoP still a proposal. It is RFC 9449 by now | [25.9](25-secure-and-reliable-apis.md#259-oauth-2) |

**Read first:** ch. 3, 5, 6, 7, then 9 and 10 without the Kubernetes setup

**Skim or skip:** ch. 12-13 without devices of your own | the installation instructions

## ApiPatterns - API Design Patterns (2021)

**Basis:** chapters 10, 26, 28, 29 and 30 in full, longer passages from 5, 18, 21, 24 and 27.

**In short:** Good questions, clear trade-offs, weak code. Shaped by the style of the Google APIs. Take the patterns and write the code yourself.

**Strengths**
- Each pattern begins with the motivation and ends with what it costs.
- Ch. 24 does not claim that there is one right answer on compatibility, and explains on whom it depends.
- Ch. 10 on long operations covers waiting, asking, cancelling and expiry completely.
- Ch. 27: a request that is only checked and not executed. Useful for forms and for infrastructure changes.

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Ch. 26, p. 379 | Two attempts at the same time are both executed (tested) | [25.2](25-secure-and-reliable-apis.md#252-the-same-request-twice) |
| Ch. 26, p. 378-380 | ID without the client, fingerprint from the object instead of the bytes, kept for five minutes | [25.2](25-secure-and-reliable-apis.md#252-the-same-request-twice) |
| Ch. 29, p. 410-414 | An asynchronous call is never repeated, a synchronous one gives five calls with a limit of three repetitions (tested) | [17.9](17-kotlin-solutions.md#179-retry-with-a-limit) |
| Ch. 29, p. 413 | `Retry-After` with a date becomes "not a number" (tested), although the text mentions this format | [25.15](25-secure-and-reliable-apis.md#2515-limits) |
| Ch. 30, p. 427-428 | Reading damages the signature, and the sender decides what has to be signed (tested) | [25.14](25-secure-and-reliable-apis.md#2514-webhooks-and-signed-requests) |
| Ch. 28, p. 393 | The alphabet for IDs contains T twice and 7 not at all | Use UUIDs |
| Ch. 10 | Nothing on who may see which operation | [25.4](25-secure-and-reliable-apis.md#254-operations-that-take-long) |
| Ch. 18, p. 256-257 | Batches are always all or nothing. Unsuitable for 10,000 independent records | [21.3](21-architecture-and-resource-patterns.md#213-pipeline-with-bad-records) |

**Read first:** ch. 10, 21, 24, 26

**Skim or skip:** ch. 30, use RFC 9421 instead | the code in ch. 26 and 29

## TDS - Think Distributed Systems (2025)

**Basis:** chapters 4, 5 and 12 in full, 11 nearly, 3 and 6 in parts. The chapters on replication and consensus were not read.

**In short:** Short and precise about concepts. Gives words for discussions that otherwise go in circles. Few instructions for the daily work.

**Strengths**
- Divides failures into transient, intermittent and permanent (p. 48-50). This decides whether repeating makes sense.
- Explains why the sender cannot know after a timeout what happened (p. 59), and why detecting duplicates and the effect belong in one transaction (p. 61-64).
- Shows in a few pages why two-phase commit can block (p. 86-88).

**Weaknesses**

| Where | Problem | Better |
|---|---|---|
| Ch. 11, p. 154 | The example repeats the first step forever because a result is not assigned (tested) | [23.2](23-workflows-and-events.md#232-a-saga-that-survives-a-crash) |
| Ch. 11 | Presents durable execution, for which the author sells a product. Hardly any disadvantages | Ask about versions of running workflows, and about code that must behave the same at every run |
| Everywhere | Models instead of technology. Nothing on operation | DDIA, ReleaseIt |

**Read first:** ch. 3, 4, 5

**Skim or skip:** ch. 11, if you do not plan to use such a product

---

[Project](../README.md) | [Overview](README.md)
