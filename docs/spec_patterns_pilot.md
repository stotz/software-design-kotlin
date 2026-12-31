# Specification: Pilot with GoF patterns and dependency injection

[Project](../README.md) | [Overview](README.md)

- Status: Implemented. Approved on 2026-12-31. AC-8 stays open until `./gradlew build` has run with JDK 25
- Repositories: `software-design-kotlin`, modules `domain`, `patterns-gof` and `di`

## Goal

Six examples show the form and depth of the project. Afterwards it is decided whether the other modules follow the same model.

For each pattern, readers see the problem, the classic solution and the Kotlin solution, with advantages and disadvantages. Where coroutines give a better solution, it is shown as well. GoF is the starting point, not the standard: improved solutions are part of the project.

## Non-goals

- no further patterns in the pilot. The patterns beyond GoF follow afterwards, see [6.7](06-patterns.md#67-patterns-beyond-gof)
- no modules beyond the three named above
- no database, no network, no DI framework
- no coroutines where nothing waits: `Money`, fee rules and state transitions stay free of `suspend`
- no code from books
- no real customer or business data

## Acceptance criteria

- **AC-1:** Given a pattern in `patterns-gof`, when the tests run, then all solutions with the same behavior pass the same contract test. Intended differences have a test of their own.
- **AC-2 (Strategy):** Given an amount and a fee rule, then the fee is fixed, a percentage with a minimum, or zero. The result has the scale of the currency and is rounded with `HALF_UP`.
- **AC-3 (Decorator):** Given a payment sender with a preceding limit check and logging, when the amount exceeds the limit, then nothing is sent and the rejection is logged. An amount exactly at the limit is sent.
- **AC-3b (Decorator):** Given a batch, when a single amount exceeds the limit, then the limit check applies there too. With `by` it would be bypassed unless the batch function is overridden.
- **AC-4 (State):** Given a payment order, then only these transitions are possible: entered to released, released to executed, entered or released to cancelled. In the classic solution, a forbidden transition throws an exception.
- **AC-5 (State):** In the Kotlin solution, a forbidden transition does not compile, because the function exists only on the matching state type.
- **AC-5b (Observer, classic):** Given two listeners, when the first one fails, then the test shows the effect on the second listener and on the caller.
- **AC-5c (Observer, coroutines):** Given two collectors of a `StateFlow`, when one fails, then the other one and the caller are not affected. A slow collector receives the latest state, and the test shows that intermediate states can be skipped.
- **AC-5d (Decorator, coroutines):** Given a suspending sender with a time limit, when the limit is exceeded, then the result is "unknown" and not "failed". A cancellation of the caller is passed on.
- **AC-5e (Singleton, unsafe):** Given the lazy creation without protection, when a barrier lets two threads pass the check together, then two instances exist.
- **AC-5f (Singleton, safe):** Given `object`, `by lazy` and double-checked locking with `@Volatile`, when 32 threads start at the same time, then exactly one instance is created.
- **AC-5g (Concurrency):** The KDoc of every pattern states how it behaves with several threads.
- **AC-6 (DI):** Given the payment service, then it receives all dependencies including `Clock` through the constructor. Services and adapters are created only in the composition root.
- **AC-7 (DI):** Given a test with a fixed `Clock` and in-memory storage, then the service runs without a mocking framework.
- **AC-8:** `./gradlew build` completes without errors and without warnings from our own code. Two deprecation warnings of Kover 0.9.11 are allowed until its next release: `Configuration.setVisible` and `Task.getAnt`.

## Solution

Packages:

```text
ch.typedef.design.patterns.gof.strategy.{classic,kotlin}
ch.typedef.design.patterns.gof.decorator.{classic,kotlin,coroutines}
ch.typedef.design.patterns.gof.state.{classic,kotlin}
ch.typedef.design.patterns.gof.observer.{classic,coroutines}
ch.typedef.design.patterns.gof.singleton.{classic,kotlin}
ch.typedef.design.di
ch.typedef.design.domain
```

- **Strategy:** classic with an interface and classes, in Kotlin a function type with factory functions.
- **Decorator:** classic with explicit forwarding, in Kotlin with `by`.
- **State:** classic with state objects behind an interface, in Kotlin a `sealed` hierarchy with transitions per type.
- **Singleton:** classic with unprotected creation, in Kotlin `object`, `by lazy` and double-checked locking. The recommended form is the instance from the composition root in `di`. See [section 17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking).
- **Observer:** classic with a listener list, with coroutines as `StateFlow`. See [section 17.21](17-kotlin-solutions.md#1721-patterns-with-coroutines).
- **Background:** GoF Strategy p. 315, Observer p. 293, Decorator p. 175, State p. 305, in each case "Applicability" and "Consequences". Short forms in [section 17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form).
- **DI:** `PaymentService`, ports as interfaces, in-memory adapters, `CompositionRoot`.
- **Domain types:** `Money` as in [section 17.1](17-kotlin-solutions.md#171-money-type), `PaymentId` as a value class. Both are in the module `domain`.
- **Documentation:** Each pattern has a short KDoc at the entry type: problem, advantages, disadvantages, better alternative, when the classic form is right, book and chapter.
- **New dependencies:** `kotlinx-coroutines-core` and `kotlinx-coroutines-test`, only in `patterns-gof`.

Rejected alternatives:

- DI container in the pilot: hides what the composition root does.
- One module per pattern: too many modules without dependencies of their own.

## Test plan

- AC-1: abstract contract test per pattern, one subclass per solution
- AC-2: parameterized test, expected values calculated by hand, including the minimum and the rounding boundary
- AC-3: limit minus 0.01, limit, limit plus 0.01
- AC-3b: batch with one amount above the limit, for both solutions
- AC-4: all pairs of state and action
- AC-5: not possible as a runtime test, described in the KDoc and checked in the review
- AC-5b, AC-5c, AC-5d: tests with virtual time (`runTest`), no real waiting
- AC-5e: barrier in the constructor argument, so the result does not depend on chance
- AC-5f: start signal for all threads, count the creations. A passing test shows no error, it does not prove correctness
- AC-6, AC-7: unit test of the service and a test that builds the composition root
- AC-8: build run
- `Money`: too many decimals, different currencies, equality of `1.0` and `1.00`

**Where the criteria are tested**

| Criterion | Test |
|---|---|
| AC-1 | `FeeContractTest`, `SenderContractTest`, `OrderContractTest`, `HolderContractTest`, `SafeHolderContractTest`, each with one subclass per solution |
| AC-2 | `FeeContractTest`: percentage is rounded half up and has a minimum |
| AC-3 | `SenderContractTest`: payment up to the limit is sent, payment above the limit is not sent, rejection is logged |
| AC-3b | `SenderContractTest`: limit check alone applies to each payment of a batch. `SenderDecoratorsTest` (Kotlin): without the override of sendAll a batch bypasses the limit |
| AC-4 | `OrderContractTest`: only the specified transitions are possible. `PaymentOrderTest` (classic): forbidden transition names action and state |
| AC-5 | No test. Checked with the compiler: `execute` on `Entered`, `release` on `Cancelled` and `cancel` on `Executed` are unresolved references |
| AC-5b | `ObservableStatusTest`: failing listener stops the following ones, failing listener hits the caller |
| AC-5c | `StatusFlowTest`: failing observer affects neither the other one nor the caller, slow observer skips intermediate values |
| AC-5d | `SuspendingSenderTest`: missing answer is unknown and not rejected, cancellation of the caller is passed on |
| AC-5e | `UnprotectedHolderTest`: two threads that pass the check together get two instances |
| AC-5f | `SafeHolderContractTest`: threads that start together get the same single instance. `RequestCounterTest`: object is created once |
| AC-5g | Review of the KDoc |
| AC-6, AC-7 | `PaymentServiceTest`, `CompositionRootTest` |
| AC-8 | Build run |

## Impact

- Public API and compatibility: no users, free to change
- Documentation: `README.md`, topic sections link to the code
- Becomes obsolete: `Greeter` and `GreeterTest` in all three modules, generated by gradleInit only to prove that the build works

## Decisions

- `domain` is part of the pilot and contains only `Money` and `PaymentId`, because both other modules need them.
- The Kover minimum is 90 % instead of the 50 % of the template.
- The sender returns a result (`Sent`, `Rejected`, `Unknown`) instead of throwing, because a rejection is an expected case.
- `InMemoryPaymentStore` is `internal`, so other modules can reach it only through the composition root.
- Coroutines are used where they improve the solution: Observer and the decorator around a remote call.
- The two Kover warnings are accepted for now. They are fixed on the main branch of Kover (commits `421851f` and `bf2ab8a`), but not released yet.

## Risks and open questions

- None open. A move to Gradle 10 has to wait for the next Kover release, because `Task.getAnt` is removed there.

---

[Project](../README.md) | [Overview](README.md)
