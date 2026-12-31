# Book profiles

[Project](../README.md) | [Overview](README.md)

Strengths and weaknesses after a complete reading, or after the parts named under Basis. Page numbers are the printed ones. "Tested" means reproduced with a small program of our own (Kotlin 2.2, JVM 21; for KtAdvanced also Kotlin 2.5).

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

---

[Project](../README.md) | [Overview](README.md)
