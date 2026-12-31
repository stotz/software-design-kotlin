# Specification: Module concurrency

[Project](../README.md) | [Overview](README.md)

- Status: Implemented. Approved on 2026-12-31. AC-12 and AC-14 stay open until `./gradlew build` has run with JDK 25
- Repositories: `software-design-kotlin`, new module `concurrency`

## Goal

The rules from [section 19](19-threads-and-coroutines.md) become tested code. For each rule, readers see the mistake, the solution and a test that shows the difference.

## Non-goals

- no retry, single flight, bounded processing or callback flow yet. They follow in a second step, see [17.6](17-kotlin-solutions.md#176-load-a-value-only-once) to [17.10](17-kotlin-solutions.md#1710-bounded-processing)
- no network and no database. Two services are represented by two thread pools
- no benchmarks. The measured values stay in section 19
- no Lincheck and no jcstress
- no own implementation of Reactor, Proactor or Leader/Followers

## Acceptance criteria

**Protecting state**

- **AC-1:** Given an account with a balance of 1,000, when 100 callers debit 100 each at the same time, then exactly 10 succeed and the balance is 0. This holds for three solutions: `synchronized`, `Mutex` and one owner with a channel. All three pass the same contract test.
- **AC-2:** Given an account without protection, when a barrier lets two callers pass the check together, then both succeed although the balance covers only one.
- **AC-3:** Given an account with one owner, when its scope is cancelled, then a waiting caller receives a cancellation and does not wait forever.

**Several locks**

- **AC-4:** Given two accounts and two opposite transfers without a fixed order, when both hold their first lock, then neither finishes. The test ends the threads afterwards.
- **AC-5:** Given a fixed order by account id, when 8 threads transfer in both directions, then all finish and the sum of the balances is unchanged.
- **AC-6:** A transfer to the same account is rejected.
- **AC-7:** Given a class whose public function calls another public function with the same `Mutex`, then the call does not finish within the time limit. With private functions that do not lock, it finishes.

**Limits**

- **AC-8:** Given 100 virtual threads and a limit of 10, then never more than 10 calls run at the same time. A failing call releases its permit.
- **AC-9:** Given a blocking call with a time limit, then `withContext(Dispatchers.IO)` returns only after the call has ended, and `runInterruptible` interrupts it.

**Deadlock between two services**

- **AC-10:** Given two services with two threads each that call each other, when both threads of the first one are busy, then no request finishes without a time limit.
- **AC-11:** With a time limit, every request ends with an answer or with "unknown", and the first service answers new requests again.

**Detection**

- **AC-12:** Given a deadlock between two platform threads, then `findDeadlockedThreads` reports both. Between two virtual threads it reports nothing.

**General**

- **AC-13:** The KDoc of every solution names the protected state, its behavior with several threads and the section of the documentation.
- **AC-14:** `./gradlew build` completes without errors and without new warnings.

## Solution

```text
ch.typedef.design.concurrency.state      Account: unprotected, synchronized, Mutex, one owner
ch.typedef.design.concurrency.locks      Transfer with and without order, self-deadlock
ch.typedef.design.concurrency.limits     Parallel limit, time limit for blocking calls
ch.typedef.design.concurrency.services   Two services with pools
```

- **Amounts:** `Money` and `PaymentId` from `domain`.
- **Mistakes as code:** classes that show a mistake start with `Unsafe` and say in the first line of the KDoc that they must not be used.
- **Locks in the mistakes:** `lockInterruptibly`, so that a test can end blocked threads.
- **Dependencies:** `kotlinx-coroutines-core` and `kotlinx-coroutines-test`. Both are in the catalog already, but new for this module.

Rejected alternatives:

- Lincheck now: it would search the possible orders systematically, but it is a new dependency and needs time to learn. Decide after this step.
- Two real services over HTTP: more code, same effect.

## Test plan

- AC-1: abstract contract test, one subclass per solution. Expected values calculated by hand: 1,000 / 100 = 10
- AC-2, AC-4, AC-10: barriers force the overlap, so the result does not depend on chance
- AC-3, AC-7: `runTest` with virtual time
- AC-4, AC-10: "does not finish" is checked with a short real time limit. All threads are daemon threads or are interrupted at the end
- AC-5: many repetitions. A passing test shows no error, it does not prove correctness
- AC-9: real time, compared with a wide margin, for example a call of 1 s and a limit of 50 ms
- AC-12: observes the JDK, not our code. It has been checked only with JDK 21 so far. If it fails with JDK 25, section 19.6 has to be corrected, not the code
- After the tests pass, the code is broken on purpose to check that a test fails

**Where the criteria are tested**

| Criterion | Test |
|---|---|
| AC-1 | `AccountContractTest`: simultaneous debits never exceed the balance, with one subclass per solution |
| AC-2 | `UnsafeAccountTest`: two callers that pass the check together both succeed |
| AC-3 | `OwnedAccountTest`: all waiting callers are cancelled when the scope ends |
| AC-4 | `UnsafeTransferTest`: opposite transfers block each other |
| AC-5 | `TransferTest`: opposite transfers finish and keep the sum |
| AC-6 | `TransferTest`: transfer to the same account is rejected |
| AC-7 | `DailyLimitTest`: public function that calls another one blocks itself |
| AC-8 | `ParallelLimitTest`: never more calls than allowed run at the same time, failing call returns its permit |
| AC-9 | `BlockingCallsTest`: blocking call is interrupted at the limit, without interruption the caller waits |
| AC-10 | `CircularServicesTest`: without a limit no request finishes |
| AC-11 | `CircularServicesTest`: with a limit every request ends, with a limit the service answers again |
| AC-12 | `UnsafeTransferTest`: JVM reports platform threads, does not report virtual threads |
| AC-13 | Review of the KDoc |
| AC-14 | Build run |

## Impact

- Documentation: sections 17.5, 19.4 to 19.7 link to the code, module table in [18.2](18-example-project.md#182-modules), [architecture](architecture.md), changelog
- Becomes obsolete: `Greeter` and `GreeterTest`, generated with the new module

## Decisions

- Mistakes are part of the production code of the module and not only of the tests, because readers should find them next to the solution.
- `mockk` from the template is removed again, because no test needs mocks.
- `Money` gets `minus`, because debits need it.

## Risks and open questions

- Tests with real time limits can fail on a heavily loaded computer. Limits are therefore wide, and no test expects an exact duration.

---

[Project](../README.md) | [Overview](README.md)
