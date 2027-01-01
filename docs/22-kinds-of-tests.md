# 22. Kinds of tests and hard-to-test code

[Project](../README.md) | [Overview](README.md)

Section [11](11-testing-and-tdd.md) explains the principles and TDD. This page answers three practical questions: which kind of test for which question, how the techniques look in code, and how to test patterns that resist.

"Tested" means: run by us with Kotlin 2.5 and JDK 21. Imports are omitted. The tools named are examples, not dependencies of this project.

**Kinds:** [overview](#221-which-test-for-which-question) | [test doubles](#222-test-doubles) | [golden master](#223-golden-master) | [properties and fuzzing](#224-properties-and-fuzzing) | [old against new](#225-old-against-new)

**Hard to test:** [causes](#226-what-makes-code-hard-to-test) | [patterns](#227-patterns-and-their-testability) | [singleton](#228-testing-a-singleton) | [architecture](#229-architecture-patterns-and-their-testability)

**Practice:** [TDD styles](#2210-tdd-styles) | [smells](#2211-test-smells) | [checklist](#2212-checklist)

## 22.1 Which test for which question

One kind does not replace another. Each answers a different question.

**Functional tests, by scope**

| Kind | Question | Weak point | In this project, or tool |
|---|---|---|---|
| Unit | Does this piece of logic calculate correctly? | Says nothing about the interaction | [MoneyTest](../domain/src/test/kotlin/ch/typedef/design/domain/MoneyTest.kt) |
| Integration | Does my code work with the real database, queue or file? | Slower, needs setup | Testcontainers |
| Contract, same interface | Do all implementations behave the same? | Only as good as the shared test | [AccountContractTest](../concurrency/src/test/kotlin/ch/typedef/design/concurrency/state/AccountContractTest.kt), [SenderContractTest](../patterns-gof/src/test/kotlin/ch/typedef/design/patterns/gof/decorator/SenderContractTest.kt) |
| Contract, between services | Does the provider still deliver what its consumers use? | Both teams must take part | Pact |
| Component | Does one service work as a whole, with its neighbours replaced? | Replacements can be wrong | HTTP test client with fakes |
| End-to-end | Does the most important path work through all systems? | Slow, fails for many reasons. Keep few | Playwright, test environment |
| Acceptance | Is it what the business wanted? | Wording needs maintenance | Given, when, then in the test name. Cucumber only if the business really reads it |
| Smoke | Does the deployed version start and answer? | Very shallow | One call after the deployment |

**Techniques, usable at several levels**

| Technique | Question | Weak point | In this project, or tool |
|---|---|---|---|
| Example-based | Is the result right for this input? | Only the cases you thought of | Most tests here |
| Parameterized | The same for many inputs | Unreadable if the rows differ in meaning | [PaymentServiceTest](../di/src/test/kotlin/ch/typedef/design/di/PaymentServiceTest.kt) |
| Golden master, snapshot, approval | Has any output changed? | Does not know what is right | [22.3](#223-golden-master), ApprovalTests |
| Characterization | What does the old code really do? | Also records its mistakes | [22.3](#223-golden-master) |
| Property-based | Does a rule hold for all inputs? | Finding good rules | [22.4](#224-properties-and-fuzzing), jqwik, Kotest |
| Fuzzing | Does any input crash it? | Runs long, finds only crashes and broken rules | [22.4](#224-properties-and-fuzzing), Jazzer |
| Differential | Do old and new version agree? | Needs both | [22.5](#225-old-against-new) |
| Mutation | Would my tests notice a mistake? | Slow, needs judgement | [11.8](11-testing-and-tdd.md#118-mutation-tests), PIT |

**Tests of other qualities**

| Kind | Question | Weak point | In this project, or tool |
|---|---|---|---|
| Architecture | Are the dependency rules kept? | Only rules that can be expressed | [17.18](17-kotlin-solutions.md#1718-enforcing-the-rules-in-the-build), ArchUnit, Konsist |
| Concurrency | Is the state correct under simultaneous access? | A passing test proves nothing | [19.6](19-threads-and-coroutines.md#196-finding-the-problem), Lincheck |
| Performance | Is it fast enough, and where is the limit? | Small measurements mislead | JMH for code, Gatling or k6 for services |
| Resilience | What happens if a neighbour is slow or gone? | Careful outside the test environment | Toxiproxy, fault injection |
| Security | Are known weaknesses present? | Finds known patterns only | Dependency scan, static analysis, penetration test |
| Recovery | Can we really restore the backup? | Takes time, is postponed | Regular exercise |

**Regression test** is not a kind but a purpose: every automated test that stays is one. A test for a bug that was fixed has the highest value of all.

**Amount:** many unit tests, fewer integration tests, very few end-to-end tests. If the service mostly moves data and hardly calculates, the weight shifts to integration tests. The shape follows the risk, not a picture of a pyramid.

**Read:** UnitTest ch. 1, 8 | BSRS ch. 13 (p. 271-302) | CD ch. 4, 8

## 22.2 Test doubles

Most people say "mock" for all five. The difference matters, because only one of them checks the calls.

| Double | What it does | Use it for |
|---|---|---|
| Dummy | Nothing, only fills a parameter | A dependency that is not used in this case |
| Stub | Returns prepared answers | Inputs: rate, account, time |
| Fake | Works, but simply, for example a store in memory | Storage. The same contract test must pass for the fake and the real one |
| Spy | Records what was called | Outputs, checked afterwards |
| Mock | Knows in advance what has to be called, and fails otherwise | Outputs that are visible outside the system |

```kotlin
interface Rates { fun chfPer(currency: String): BigDecimal }
interface Notifier { fun send(text: String) }

class Conversion(private val rates: Rates, private val notifier: Notifier) {
    fun toChf(amount: BigDecimal, currency: String): BigDecimal {
        val result = (amount * rates.chfPer(currency)).setScale(2, RoundingMode.HALF_EVEN)
        if (result > LIMIT) notifier.send("Large conversion: $result CHF")
        return result
    }

    private companion object { val LIMIT = BigDecimal("10000.00") }
}

class FixedRates(private val rate: String) : Rates { // stub
    override fun chfPer(currency: String) = BigDecimal(rate)
}

class RecordingNotifier : Notifier { // spy
    val sent = mutableListOf<String>()
    override fun send(text: String) { sent += text }
}

object UnusedNotifier : Notifier { // dummy: fails if it is used after all
    override fun send(text: String) = error("Not expected in this test")
}
```

**Remember**
- **Check results, not calls.** That `chfPer` was called once is an implementation detail. That a message was sent is an effect.
- Doubles written by hand are often shorter than the configuration of a library, and they survive refactoring.
- Do not replace types that you do not own, such as an HTTP client or a JDBC driver. Put your own interface in front, replace that, and test the adapter against the real thing.
- Do not replace values such as `Money`. Use the real ones.
- A test with more than two or three doubles shows that the class has too many dependencies.

**Read:** UnitTest ch. 5 | BSRS p. 274-275

## 22.3 Golden master

**Gist:** Store the complete output once, have a person check it, and compare with it from then on. Good for large outputs: XML files, reports, generated code. The same technique with unknown old code is called a characterization test: it records what the code does today, before you change it.

```kotlin
class GoldenMaster(private val directory: Path, private val accept: Boolean) {

    /** Compares [actual] with the stored file. With `accept`, or if none exists, writes a file for review. */
    fun verify(name: String, actual: String) {
        val approved = directory.resolve("$name.approved.txt")
        val received = directory.resolve("$name.received.txt")
        val text = normalize(actual)
        if (accept) {
            Files.writeString(approved, text)
            Files.deleteIfExists(received)
            return
        }
        val expected = if (Files.exists(approved)) normalize(Files.readString(approved)) else null
        if (expected == text) {
            Files.deleteIfExists(received)
            return
        }
        Files.writeString(received, text)
        throw AssertionError(
            if (expected == null) "No approved file. Review $received" else "Output changed. Compare $received with $approved",
        )
    }

    private fun normalize(text: String) =
        text.replace("\r\n", "\n") // Git can change line endings on Windows
            .replace(Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d+)?Z"""), "<time>")
}
```

**Remember**
- **It detects change, not error.** If the first version was wrong, the test protects the mistake.
- `accept` is switched on by hand, never in the build server. Otherwise every change approves itself.
- The approved file belongs in Git and its difference in the review. A difference that nobody reads makes the test worthless.
- Replace what changes each time: time, identifiers, order of a set. Better: pass in clock and generator, then nothing has to be replaced, and a wrong time is noticed.
- If a small change alters forty files, the unit is too large. Test the part directly.
- For a payment file, additionally validate against the schema. The golden master does not know the standard.

**Read:** Legacy ch. 13 (characterization tests)

## 22.4 Properties and fuzzing

**Gist:** Instead of single examples, describe a rule that holds for all inputs, and let the computer look for a counterexample.

```kotlin
/** Splits an amount in cents into equal parts. The first parts take the remaining cents. */
fun split(cents: Long, parts: Int): List<Long> {
    require(parts > 0) { "At least one part is needed: $parts" }
    val base = cents / parts
    val rest = (cents % parts).toInt()
    return List(parts) { index -> if (index < abs(rest)) base + rest.sign else base }
}

fun forAll(runs: Int = 1_000, seed: Long = System.nanoTime(), check: (Random) -> Unit) {
    repeat(runs) { run ->
        val runSeed = seed + run
        try {
            check(Random(runSeed))
        } catch (e: Throwable) {
            throw AssertionError("Fails with seed $runSeed: ${e.message}", e) // repeat: forAll(1, runSeed) { ... }
        }
    }
}

fun splitKeepsTheSum() = forAll { random ->
    val cents = random.nextLong(-1_000_000, 1_000_000)
    val parts = random.nextInt(1, 50)
    val result = split(cents, parts)

    check(result.sum() == cents) { "$cents in $parts parts gives ${result.sum()}" }
    check(result.max() - result.min() <= 1) { "$cents in $parts parts is uneven: $result" }
}
```

The version with `rest` instead of `abs(rest)` is right for every positive amount and loses cents for negative ones, for example in a reversal. The property found it in the first runs (tested). An example with 100.00 and 3 parts does not.

**Where to find rules**

| Rule | Example |
|---|---|
| There and back | Format an IBAN and read it again |
| Something stays the same | Sum before and after a split or transfer |
| Order does not matter | Sum of bookings |
| Twice is like once | Processing the same message again |
| Comparison with a simple version | Fast algorithm against a slow, obvious one |
| It never crashes | Any text as a payment file: a result or a defined error |

**Fuzzing** takes the last rule and runs for hours. Modern tools observe which code an input reaches and build new inputs from that. It is worth it for everything that reads data from outside.

**Remember**
- Always print the seed. A failure that cannot be repeated helps nobody.
- Every input found becomes a normal test with a name.
- A library adds shrinking: it looks for the smallest input that still fails. The small helper above does not.
- Fuzzing does not belong in every build, because it has no end. Run it at night with a time limit.

**Read:** PragProg ch. 7 (Topic 42) | BSRS p. 280-290

## 22.5 Old against new

**Problem:** A calculation is rewritten or a library replaced. Nobody knows all the rules of the old version.

Run both with the same inputs and compare. Inputs are generated or come from production, made anonymous.

```kotlin
fun <I, O> compare(inputs: Sequence<I>, old: (I) -> O, new: (I) -> O): List<Triple<I, Result<O>, Result<O>>> =
    inputs.map { Triple(it, runCatching { old(it) }, runCatching { new(it) }) }
        .filterNot { (_, before, after) -> sameOutcome(before, after) }
        .toList()

private fun <O> sameOutcome(before: Result<O>, after: Result<O>): Boolean =
    if (before.isSuccess && after.isSuccess) {
        before.getOrThrow() == after.getOrThrow()
    } else {
        // two failures are equal if they have the same type. The text may differ
        before.exceptionOrNull()?.javaClass == after.exceptionOrNull()?.javaClass
    }
```

**Remember**
- Failures are results too: the new version must reject what the old one rejected.
- Each difference needs a decision: mistake in the new version, mistake in the old one, or wanted.
- In production the new version can run alongside without effect, and only differences are logged. This is safe only if it changes nothing and calls no other system.

**Read:** BSRS p. 281 (comparing two libraries by fuzzing) | Legacy ch. 13

## 22.6 What makes code hard to test

| Cause | Symptom | Solution |
|---|---|---|
| Current time | Fails at midnight or at the end of the month | Pass in a `Clock`, see [PaymentService](../di/src/main/kotlin/ch/typedef/design/di/PaymentService.kt) |
| Random numbers, UUID | Result cannot be compared | Pass in the generator, or `Random(seed)` |
| Global state | Result depends on the order of the tests | Instance from the composition root, see [22.8](#228-testing-a-singleton) |
| `new` or a constructor call deep inside | The real thing is always called | Pass it in, or pass in a function `() -> T` |
| Static function with an effect | Cannot be replaced | Small interface in front of it |
| Logic mixed with input and output | Every test needs a database | Separate: read, decide, write. Test the decision without anything |
| Own threads | `Thread.sleep` in the test | Pass in dispatcher or executor. `runTest` with virtual time |
| Work that nobody can wait for | Test ends too early | Return a `Job` or `Future` |
| Large private functions | Wish to test private code | An own class is hidden inside. Take it out |
| Result only in the log | Nothing to check | Return it, or send it as an event |

**The most important rule:** hard to test is a message about the design. Changing visibility or reading private fields by reflection silences the message and keeps the cause.

**If you may not change the code:** look for a seam, a place where behavior can be changed without editing there. Examples: a parameter with a default value, an overridable function, a second constructor. Small steps, first a characterization test, then the change.

**Read:** Legacy ch. 4, 9-10, 25 | UnitTest ch. 6-7

## 22.7 Patterns and their testability

Most patterns make testing easier, because they create a place where something can be replaced. These are the exceptions and the traps.

| Pattern | What is difficult | How to test it | Better design |
|---|---|---|---|
| Strategy, Adapter, Bridge | Little | Each implementation alone, all with the same contract test | - |
| Singleton | State survives the test, hidden dependency | See [22.8](#228-testing-a-singleton) | One instance from the composition root |
| Factory as static function | Cannot be replaced | Through the result only | Function parameter `() -> T` |
| Builder | Many combinations | Missing required fields, one complete object | Named arguments. The compiler checks required ones |
| Template Method | The algorithm cannot run without a subclass | Small subclass in the test that records the steps | Pass the steps as functions |
| Decorator | The chain hides mistakes of a single link | Each decorator alone with a spy, then one test for the order. Call every function of the interface | See the trap in [20.4](20-review-exercises.md#204-counting-with-a-decorator) |
| Proxy | Looks like the real object, but fails differently | Contract test, plus tests for timeout and failure | Make failure visible in the type |
| Composite | Deep structures, cycles | Empty, one, nested. Property: sum of the tree equals sum of the leaves | Sealed type, immutable |
| Facade | Many dependencies behind it | Parts alone, the facade with few integration tests | Keep it without logic |
| Observer | Order, failing observer, unregistering | Recording observer, one that throws, one that unregisters itself | `StateFlow`, see [17.21](17-kotlin-solutions.md#1721-patterns-with-coroutines) |
| State | Forbidden transitions are forgotten | Table of all states times all events | Own type per state: forbidden calls do not compile |
| Command with undo | Undo is rarely complete | Property: execute and undo gives the initial state | Immutable state, undo returns to the old one |
| Chain of Responsibility | Request falls through the end | A request that nobody handles | End of the chain is explicit |
| Mediator | Knows everybody, grows | Each rule alone | Split by use case |
| Visitor | New element without a case | One test per element type | `when` on a sealed type. The compiler finds the gap |
| Interpreter, parser | Endless inputs | Properties and fuzzing | Use a library |
| Flyweight, cache | Correct without the cache too, so mistakes stay hidden | Count the loads, check age and limit with a passed-in clock | - |
| Object pool | Mistakes only under load or after a failure | See [BoundedPoolTest](../concurrency/src/test/kotlin/ch/typedef/design/concurrency/resources/BoundedPoolTest.kt) | Use a library |
| Active Object, Actor | Answer comes later | Wait for the answer, never for a time | Return `Deferred` or suspend |
| Saga | Many partial failures | Let each step fail once and check the compensation, also after a restart | As few steps as possible |

## 22.8 Testing a Singleton

**Problem**

```kotlin
object PaymentNumbers {
    private val last = AtomicInteger()
    fun next(): String = "P-${last.incrementAndGet()}"
}
```

A test that expects `P-1` passes alone. If another test ran before, it receives `P-2` (tested). The failure depends on the order, so it often appears only on the build server. Three more difficulties:

- The signature of a class that uses it does not show the dependency. Nobody knows what a test has to prepare.
- It cannot be replaced, for example by a fixed number.
- If its `init` fails, it stays broken for all following tests in the same JVM.

**Solution 1: one instance, but not global** (default)

```kotlin
fun interface NumberSource { fun next(): String }

class Counter(start: Int = 0) : NumberSource {
    private val last = AtomicInteger(start)
    override fun next(): String = "P-${last.incrementAndGet()}"
}

class Orders(private val numbers: NumberSource) {
    fun create(): String = "order ${numbers.next()}"
}
// composition root: exactly one Counter for the application. Test: Orders { "P-7" }
```

"Only one" is now a decision of the composition root, and each test has its own.

**Solution 2: the singleton must stay**, because much code uses it. Wrap it and move one caller after the other:

```kotlin
class OldOrders(private val next: () -> String = PaymentNumbers::next) { // callers stay unchanged
    fun create(): String = "order ${next()}"
}
```

The default value is the seam. It is a step on the way, because it still hides the dependency from the production code.

**Solution 3: neither caller nor singleton may be changed**

| Means | Price |
|---|---|
| Check differences instead of absolute values: next number is larger than the last | Weak, but honest |
| `resetForTest()` in the singleton | Test code in production. Forbids parallel tests. Somebody forgets to call it |
| Own process per test class (`forkEvery = 1` in Gradle) | Clean state, but much slower |
| Tools that replace static calls | Bind the test to bytecode tricks, and the design stays as it is |

**What to test in the singleton itself:** that simultaneous first access creates one instance ([SafeHolderContractTest](../patterns-gof/src/test/kotlin/ch/typedef/design/patterns/gof/singleton/SafeHolderContractTest.kt)) and that its state survives many threads ([RequestCounterTest](../patterns-gof/src/test/kotlin/ch/typedef/design/patterns/gof/singleton/kotlin/RequestCounterTest.kt)).

**When `object` is no problem:** without state and without effects, for example a collection of pure functions or a case of a sealed type.

**See:** [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking)

## 22.9 Architecture patterns and their testability

| Pattern | Difficulty | How to test it |
|---|---|---|
| Layers, all closed | Easy to replace the layer below. But a test of a layer that only passes calls on proves nothing | Test the logic, skip the empty layer |
| Hexagonal | Little. This is its main advantage | Core with fakes, adapters against the real thing |
| CQRS | Read side is updated later | Each side alone. For both together wait for a condition, with a limit |
| Event sourcing | Old events must stay readable forever | Given events, when command, then new events. Plus stored examples of every old version |
| Orchestration, explicit workflow state | Little: one place knows the state | State table, as with the State pattern |
| Choreography | Nobody knows the whole process | Contract tests per event, and few tests of the complete chain |
| Compensating updates | The compensation can fail as well | Let every step fail, also the compensation |
| Cache aside | Old values are not visible as a mistake | Change the source, check when the change arrives |

SAPAP rates testability for each of its patterns and lists which ones help and which ones hurt (p. 37). One entry deserves a second look: it counts the Architecture Sinkhole, layers that only pass calls on, among those that improve testability, because such layers are easy to mock. Easy to mock is not the same as worth testing.

**Read:** SAPAP p. 37, and "Comparison Chart" in the chapter of each pattern

## 22.10 TDD styles

| Style | Start | Good for | Risk |
|---|---|---|---|
| From the inside (classic) | Domain logic, real objects | Calculations, rules | Parts that do not fit together in the end |
| From the outside (London) | Use case, neighbours as doubles | Services with much interaction | Many mocks, tests tied to the structure |
| Acceptance test first | One failing test for the whole feature, then small ones | Clear requirements | The outer test stays red for a long time |
| Bug first | A test that shows the bug | Every bug fix | None. Always do this |

**When TDD does not help:** while you do not know yet what you want to build. Write a throwaway trial, learn, delete it, and start again with a test. For layout, configuration and glue code a test afterwards, or none, is enough.

**Together with an AI assistant:** the criteria and the expected values come from you, calculated independently. If the same assistant writes code and tests, both can contain the same misunderstanding. Mutation tests show whether the tests check anything.

**See:** [11.5](11-testing-and-tdd.md#115-tdd)

## 22.11 Test smells

| Smell | Why it is bad | Better |
|---|---|---|
| Fails sometimes | People learn to ignore red | Fix it at once or remove it |
| `Thread.sleep` | Too short sometimes, too long always | Wait for a condition with an upper limit, or virtual time |
| Tests depend on each other | Fail alone or in another order | Each one builds its own state |
| Expected value calculated as in the code | Same mistake on both sides | Calculate by hand, source in a comment |
| Loops and conditions in the test | The test needs a test | Parameterized test |
| Several reasons to fail | The message does not say what is broken | One behavior per test |
| Long preparation | Nobody sees what matters | Function with default values, only the relevant one visible |
| Data from production | Personal data in the test environment | Invented or anonymous data |
| `verify` on every call | Every refactoring breaks it | Check the result |
| No assertion | Passes always | Mutation tests find these |
| Commented out | Nobody will ever switch it on again | Delete it. Git remembers |

## 22.12 Checklist

- [ ] Would the test fail if the code were wrong? Have you seen it red?
- [ ] Does it check a behavior that somebody outside notices?
- [ ] Limit value, one below, one above, empty, and failure?
- [ ] Does it pass alone, in any order, and at midnight?
- [ ] Does an independent source give the expected value?
- [ ] Is every double necessary?
- [ ] Does the name say what is broken when it fails?

---

[Project](../README.md) | [Overview](README.md)
