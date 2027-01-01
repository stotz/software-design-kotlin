# Specification: Parallel work and bounded pool

[Project](../README.md) | [Overview](README.md)

- Status: Implemented. Approved on 2026-12-31. AC-26 confirmed on 2026-12-31 by a build on Windows
- Repositories: `software-design-kotlin`, module `concurrency` (second step after [spec_concurrency](spec_concurrency.md))

## Goal

Four solutions that exist only as text become tested code: failures with `async` ([17.22](17-kotlin-solutions.md#1722-failures-with-async)), fan-out and fan-in ([17.23](17-kotlin-solutions.md#1723-pipeline-fan-out-and-fan-in)), first answer wins ([17.24](17-kotlin-solutions.md#1724-first-answer-wins)) and the bounded pool ([21.8](21-architecture-and-resource-patterns.md#218-pool)). Where a typical mistake exists, it stands next to the solution.

## Non-goals

- no retry, single flight, callback flow or cache. They follow in a third step
- no replacement for HikariCP or Caffeine. The pool shows the rules, it is not meant for production
- no expiry of idle resources, no minimum number of open resources, no statistics in the pool
- no order of results and no distribution by key in the parallel processing
- no new dependency

## Acceptance criteria

**Required and optional results**

- **AC-1:** Given a balance and an exchange rate that are loaded in parallel, when the rate fails, then the page contains the balance and no rate.
- **AC-2:** Given the same page, when the balance fails, then the page fails with this error and loading the rate is cancelled.
- **AC-3:** Given two loads of 200 ms each, then the page is ready after 200 ms and not after 400 ms.
- **AC-4:** Given a rate that exceeds its own time limit, then this counts as "no rate". If the caller is cancelled instead, then the page is cancelled and no result is delivered.
- **AC-5:** Given the unsafe version with `await` inside `try`, when the rate fails, then the page fails although the exception seems to be caught.

**Parallel processing**

- **AC-6:** Given 100 items of 10 ms each and 10 workers, then all 100 results arrive after 100 ms, and never more than 10 items are processed at the same time.
- **AC-7:** When one item fails, then the collector receives this error and the remaining work is cancelled.
- **AC-8:** When the collector stops after 3 results, then an endless source is cancelled.
- **AC-9:** Given an empty source, then the result is empty. Zero or fewer workers are rejected.
- **AC-10:** Given the unsafe version with a result channel that nobody closes, then all results arrive, but the call does not end.

**First answer wins**

- **AC-11:** Given sources that answer after 10 ms and after 1,000 ms, then the first answer is returned after 10 ms and the slower source is cancelled.
- **AC-12:** When the fastest source fails, then the answer of the next one counts.
- **AC-13:** When all sources fail, then the first failure is thrown and contains the others as suppressed exceptions.
- **AC-14:** Without any source the call is rejected.
- **AC-15:** Given the unsafe version with `select`, then the answer is returned only when the slower source has ended.

**Bounded pool**

- **AC-16:** Given a pool of 3 and 200 users in several threads, then never more than 3 resources are open, and no resource has two users at the same time.
- **AC-17:** Given a pool without a free resource, when the waiting time ends, then the caller receives `PoolExhausted`. The pool is usable again afterwards.
- **AC-18:** Given a resource that is given back normally, then the next user receives the same one.
- **AC-19:** When the work with a resource fails or is cancelled, then the resource is closed and not lent again.
- **AC-20:** Given an idle resource that has become unusable, then it is closed and replaced before lending.
- **AC-21:** When opening a resource fails, then the caller receives the error and the permit is free again.
- **AC-22:** When the time limit expires exactly between receiving the permit and continuing, then no permit is lost.
- **AC-23:** Given 4 requests that need 2 resources each, then with size 4 none succeeds, and with size 5 all succeed.
- **AC-24:** After `close`, idle resources are closed, resources in use are closed when they are given back, and new requests are rejected.
- **AC-27:** When closing a resource fails, then this is reported separately and does not replace the result or the failure of the work.

**General**

- **AC-25:** The KDoc of every solution names the protected state or says that there is none, the behavior with several threads, and the section of the documentation.
- **AC-26:** `./gradlew build` completes without errors and without new warnings.

## Solution

```text
ch.typedef.design.concurrency.parallel    Page with required and optional part, mapParallel, firstSuccess
ch.typedef.design.concurrency.resources   BoundedPool, PoolExhausted
```

| File | Public | Mistake |
|---|---|---|
| `AccountPage.kt` | `AccountPage`, `loadPage` | `unsafeLoadPage` |
| `ParallelMap.kt` | `Flow<T>.mapParallel` | `unsafeMapParallel` |
| `FirstSuccess.kt` | `firstSuccess` | `unsafeFirst` |
| `BoundedPool.kt` | `BoundedPool`, `PoolExhausted`. Internal: the acquiring step | - |
| `Attempt.kt` | internal: `attempt` | - |

- **`attempt`:** runs a suspending block and returns `Result`. It passes on the cancellation of the caller, but treats a time limit inside the block as a failure. Used by `loadPage` and `firstSuccess`, so the rule exists once.
- **Pool:** `Semaphore` for the upper limit, a concurrent deque for idle resources, access only through `use`. `close` is new compared with the text in 21.8, because a pool without an end leaks its resources in every test.
- **Failures while closing:** the pool requires a function that receives them. Without it they would either be silent or hide the real failure.
- **Missing rate:** `loadPage` can report the reason, because `null` alone hides it.
- **Domain:** `Money` for the balance.
- **Pool has no mistake class:** the typical mistakes are wrong size and nested use. AC-23 shows both with the correct class.

Rejected alternatives:

- `flatMapMerge` instead of `mapParallel`: shorter, but marked as experimental in the version tested, and it hides how the channels are closed.
- `Channel` with a fixed number of resources as the pool: compact, but opens everything at start and needs a rule for replacing broken resources.
- Pool for blocking code with `java.util.concurrent.Semaphore`: the rules are the same. `ParallelLimit` shows the blocking form already.
- One specification for all steps: the first one is implemented and approved, so it stays unchanged.

## Test plan

- AC-1 to AC-15, AC-17 to AC-21, AC-23, AC-24 and AC-27: `runTest` with virtual time, therefore exact times and no waiting
- AC-10: "does not end" is checked with a time limit in virtual time
- AC-16: several real threads (`Dispatchers.Default`), upper limit of ten seconds. A passing test shows no error, it does not prove correctness
- AC-22: the acquiring step is an internal function that receives the acquisition as a parameter. The test passes one that waits, succeeds, and then lets the time limit expire before it returns. A trial has shown that the simple form without the flag loses the permit in this case
- Expected values are calculated by hand, for example 100 items x 10 ms / 10 workers = 100 ms, or 4 x (2 - 1) + 1 = 5
- After the tests pass, the code is broken on purpose to check that a test fails

**Where the criteria are tested**

| Criterion | Test |
|---|---|
| AC-1 | `AccountPageTest`: failing rate leaves the balance |
| AC-2 | `AccountPageTest`: failing balance fails the page, and cancels loading the rate |
| AC-3 | `AccountPageTest`: both parts are loaded at the same time |
| AC-4 | `AccountPageTest`: time limit of the rate counts as missing rate, cancelled caller gets no page |
| AC-5 | `AccountPageTest`: unsafe version fails although the failure seems to be caught |
| AC-6 | `ParallelMapTest`: every item once, workers share the time, never more items than workers |
| AC-7 | `ParallelMapTest`: failure of one item reaches the collector, and cancels the others |
| AC-8 | `ParallelMapTest`: collector that stops early ends an endless source |
| AC-9 | `ParallelMapTest`: empty source, at least one worker is needed |
| AC-10 | `ParallelMapTest`: unsafe version delivers all results but does not end |
| AC-11 | `FirstSuccessTest`: fastest answer wins, does not wait for the slower source |
| AC-12 | `FirstSuccessTest`: failing source does not win |
| AC-13 | `FirstSuccessTest`: all failures are reported, same exception from two sources |
| AC-14 | `FirstSuccessTest`: at least one source is needed |
| AC-15 | `FirstSuccessTest`: unsafe version waits for the slower source |
| AC-16 | `BoundedPoolTest`: never more resources open than allowed and never two users of one |
| AC-17 | `BoundedPoolTest`: waiting ends at the limit, pool is usable after somebody waited in vain |
| AC-18 | `BoundedPoolTest`: resource is used again |
| AC-19 | `BoundedPoolTest`: resource is closed after a failure, and after a cancellation |
| AC-20 | `BoundedPoolTest`: unusable resource is closed and replaced |
| AC-21 | `BoundedPoolTest`: failure while opening returns the permit |
| AC-22 | `BoundedPoolTest`: permit is not lost when the limit expires at the last moment |
| AC-23 | `BoundedPoolTest`: requests with two resources need a larger pool |
| AC-24 | `BoundedPoolTest`: section End, six tests |
| AC-25 | Review of the KDoc |
| AC-26 | Build run |
| AC-27 | `BoundedPoolTest`: failure while closing does not hide the failure of the work |

## Impact

- Documentation: 17.22 to 17.24 and 21.8 link to the code. 21.8 gets `close`. Contents in [18](18-example-project.md), [architecture](architecture.md) and the changelog are extended
- Example code in 21.9 and 21.10 is completed as well: removing from the cache, giving back a lease early, checked arguments
- Existing code: unchanged
- Becomes obsolete: nothing

## Risks and open questions

- **AC-22 cannot be forced through the public interface.** Two trials with an own dispatcher did not reach the critical point. The acquiring step is therefore testable as an internal function. The price is one more function in the production code.
- `BoundedPool` could be mistaken for a production pool. The first line of the KDoc therefore points to HikariCP.
- A resource whose `close` blocks delays the caller that gives it back. The documentation says so, there is no separate time limit.

---

[Project](../README.md) | [Overview](README.md)
