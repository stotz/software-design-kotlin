# Specification: Retry, loading once, cache and callbacks

[Project](../README.md) | [Overview](README.md)

- Status: Implemented. Approved on 2027-01-02. AC-35 still has to be confirmed by a build
- Repositories: `software-design-kotlin`, module `concurrency` (third step after [spec_concurrency_parallel_work](spec_concurrency_parallel_work.md))

## Goal

Four solutions that exist only as text become tested code: retry with a limit ([17.9](17-kotlin-solutions.md#179-retry-with-a-limit)), loading a value only once ([17.6](17-kotlin-solutions.md#176-load-a-value-only-once)), a cache that keeps no old values ([23.8](23-workflows-and-events.md#238-cache-aside-and-the-late-write)) and a callback interface as `Flow` ([17.8](17-kotlin-solutions.md#178-callback-api-as-flow)). The typical mistake stands next to each solution.

A prototype has shown before the approval that the core of each solution works.

## Non-goals

- no replacement for Resilience4j or Caffeine. The code shows the rules
- no circuit breaker, no limit of calls per period
- no reading of HTTP headers. Retry receives the waiting time as a `Duration`. Converting `Retry-After` belongs in the module `integration`
- no total time limit inside retry. The caller sets it with `withTimeout`
- no old value from the cache when the source is down, no refreshing ahead, no statistics
- no clearing of caches in other instances
- no persistent queue behind the callback
- no new dependency

## Acceptance criteria

**Retry**

- **AC-1:** Given a call that fails three times, with delays starting at 200 ms and without jitter, then the fourth attempt returns the value after 200 + 400 + 800 = 1,400 ms.
- **AC-2:** When all attempts fail, then the last failure reaches the caller.
- **AC-3:** Given a permanent failure, then there is no second attempt and no waiting.
- **AC-4:** Given eight attempts, then the delays stop growing at the configured maximum of 5 s.
- **AC-5:** Given a random value, then the delay is between half and the full value. The source of random numbers can be passed in.
- **AC-6:** Given a failure that names a waiting time of 30 s, then the next attempt starts after this time plus jitter, never before.
- **AC-7:** Given a failure that names a longer waiting time than permitted, then the failure reaches the caller at once. Trying earlier would ignore the wish of the service.
- **AC-8:** When the caller is cancelled during an attempt or while waiting, then there is no further attempt and no message about one.
- **AC-9:** Given an attempt with its own time limit, then exceeding it can be retried. If it was the last attempt, then the caller receives `WorkCancelled` and not a cancellation.
- **AC-10:** Every retry is reported with number, failure and waiting time.
- **AC-11:** Zero attempts, or delays that are not positive or contradict each other, are rejected.
- **AC-12:** Given the unsafe version, when the first attempt exceeds its time limit, then there is no second one, and a surrounding `launch` ends without a message.

**Loading once**

- **AC-13:** Given 50 simultaneous requests for one key, then the value is loaded once and all receive it.
- **AC-14:** Given requests for different keys, then they do not wait for each other.
- **AC-15:** After loading, nothing is kept. The next request loads again, also after a failure.
- **AC-16:** When one of two callers is cancelled, then the other one still receives the value.
- **AC-17:** When the scope of the loads has ended, then callers receive `WorkCancelled`, and no entry remains.
- **AC-18:** Given a load that began before a change, when `forget` was called after the change, then a new request receives the new value.
- **AC-19:** Given the unsafe version, when two requests arrive at the same time, then the value is loaded twice.

**Cache**

- **AC-20:** Given a stored value, then it is returned without loading until its time has expired. The time counts from the start of loading, because the value may be that old.
- **AC-21:** Given simultaneous requests for a missing value, then it is loaded once. This also holds if loading takes longer than the value is valid.
- **AC-22:** Given a load that began before a change, when `remove` was called after the change, then the old value is never stored. Requests after `remove` receive the new value.
- **AC-23:** Given a full cache, then the entry that was not used for the longest time leaves.
- **AC-24:** A failure is not stored.
- **AC-25:** When the scope of the loads has ended, then callers receive `WorkCancelled`, and the failed entry does not remain.
- **AC-26:** Given several real threads that read and remove, then the cache never exceeds its size, and after the last `remove` no old value is returned.
- **AC-27:** Given the unsafe version, when a slow reader and a change overlap, then the old value stays in the cache.
- **AC-28:** Size and validity must be positive.

**Callback as Flow**

- **AC-29:** Given 500 values and a slow collector, then all values arrive in order. This also holds if the source delivers them during the registration.
- **AC-30:** When the source reports a failure, then the collector receives the values sent before and then this failure.
- **AC-31:** When the source reports its end, then the flow ends normally.
- **AC-32:** When the collector stops early, then the listener is removed exactly once, and a callback thread that is waiting is released.
- **AC-33:** Given the unsafe version with `trySend`, when the collector is slow, then values are missing without a message.

**General**

- **AC-34:** The KDoc of every solution names the protected state or says that there is none, the behavior with several threads, and the section of the documentation.
- **AC-35:** `./gradlew build` completes without errors and without new warnings.

## Solution

```text
ch.typedef.design.concurrency.retry      RetryPolicy, Verdict, retrying
ch.typedef.design.concurrency.loading    SingleFlight, LoadingCache
ch.typedef.design.concurrency.events     PaymentFeed, paymentEvents
```

| File | Public | Mistake |
|---|---|---|
| `Retry.kt` | `RetryPolicy`, `Verdict`, `retrying` | `unsafeRetrying`: passes on every cancellation |
| `SingleFlight.kt` | `SingleFlight` | `UnsafeSingleFlight`: looks up and stores in two steps |
| `LoadingCache.kt` | `LoadingCache` | `UnsafeCache`: stores a value although it was removed in the meantime |
| `PaymentFeed.kt` | `PaymentFeed`, `PaymentListener`, `paymentEvents` | `unsafePaymentEvents`: `trySend` |

- **`Verdict`:** the caller decides for each failure: `GiveUp`, or `Again` with an optional earliest time. A `Boolean` cannot carry the waiting time.
- **Cancellation:** all four use the existing `attempt` and `WorkCancelled`. The rule stays in one place.
- **Cache entry:** the entry is the running or finished load itself (`Deferred`). `remove` takes it out of the map. A late load then finishes for those who already wait, but has no place to store its value. This replaces the counter in 23.8, which also prevented storing other keys.
- **Running loads are always shared**, even if older than the validity. Otherwise a slow source would receive more and more loads.
- **Clock:** `TimeSource` from the standard library as a parameter. Tests use virtual time.
- **Scope:** `SingleFlight` and `LoadingCache` receive the scope in which they load. It must contain a `SupervisorJob`, otherwise one failed load ends all others. The constructor cannot check this reliably, so the KDoc says it.
- **Callback:** own thread for the registration, so that waiting for a slow collector does not block the collector itself. The dispatcher can be passed in.
- **Domain:** synthetic payment data. The rules apply to any other source as well.

Rejected alternatives:

- Retry as `Flow.retryWhen`: fits streams, but not a single call.
- One counter for all keys as in 23.8: simple, but under frequent changes nearly nothing is stored.
- `SingleFlight` inside `LoadingCache`: then two maps have to agree when something is removed. One map with the running load needs no agreement.
- `LoadingCache` only, without `SingleFlight`: shorter, but merging requests without storing is a need of its own, for example for account balances.
- Ending a load when its last caller leaves: saves work, but needs counting of callers. The value is mostly needed again soon.
- Unlimited buffer for the callback: loses nothing, but moves the overload into memory.

## Test plan

- Retry, loading once and cache: `runTest` with virtual time, therefore exact times and no waiting
- AC-5: a fixed random source that returns the limits, in addition to one with a seed
- AC-26 and AC-29 to AC-33: real threads, upper limit of ten seconds. A passing test shows no error, it does not prove correctness
- AC-32: 100,000 values, so the callback thread is certainly waiting when the collector stops after three
- AC-33: only "fewer than 500" is checked. The exact number depends on the buffer of the library
- Expected values are calculated by hand, for example 200 + 400 + 800 = 1,400 ms
- After the tests pass, the code is broken on purpose to check that a test fails. 23 faults were set, and all are detected. One needed an additional test, see [11.8](11-testing-and-tdd.md#118-mutation-tests)

**Where the criteria are tested**

| Criterion | Test |
|---|---|
| AC-1 | `RetryTest`: delay doubles until an attempt succeeds |
| AC-2 | `RetryTest`: last failure reaches the caller |
| AC-3 | `RetryTest`: permanent failure is not repeated |
| AC-4 | `RetryTest`: delay stops growing at the maximum |
| AC-5 | `RetryTest`: lowest delay is half of the value, delays are spread |
| AC-6 | `RetryTest`: waiting time of the service is respected |
| AC-7 | `RetryTest`: gives up when the service asks for too much time, waiting time up to the limit is accepted |
| AC-8 | `RetryTest`: cancelled during an attempt, and while waiting |
| AC-9 | `RetryTest`: time limit of an attempt can be repeated, and of the last attempt is a failure |
| AC-10 | `RetryTest`: every retry is reported |
| AC-11 | `RetryTest`: contradicting settings are rejected |
| AC-12 | `RetryTest`: unsafe version ends silently at the first time limit |
| AC-13 | `SingleFlightTest`: simultaneous requests share one load |
| AC-14 | `SingleFlightTest`: different keys do not wait for each other |
| AC-15 | `SingleFlightTest`: value is not kept, failure is not kept |
| AC-16 | `SingleFlightTest`: cancelled caller does not take the value away from the others |
| AC-17 | `SingleFlightTest`: ended scope is a failure and leaves no entry |
| AC-18 | `SingleFlightTest`: request after forget does not join an older load |
| AC-19 | `SingleFlightTest`: unsafe version loads twice |
| AC-20 | `LoadingCacheTest`: value is loaded once until it expires |
| AC-21 | `LoadingCacheTest`: simultaneous requests share one load, also a slow one |
| AC-22 | `LoadingCacheTest`: late load does not bring back the old value |
| AC-23 | `LoadingCacheTest`: entry that was not used for the longest time leaves |
| AC-24 | `LoadingCacheTest`: failure is not stored |
| AC-25 | `LoadingCacheTest`: ended scope is a failure and leaves no entry |
| AC-26 | `LoadingCacheTest`: no old value after removing with several threads |
| AC-27 | `LoadingCacheTest`: unsafe version keeps the old value |
| AC-28 | `LoadingCacheTest`: size and validity must be positive |
| AC-29 | `PaymentFeedTest`: slow collector receives everything in order, registration does not block a collector with a single thread |
| AC-30 | `PaymentFeedTest`: failure arrives after the values before it |
| AC-31 | `PaymentFeedTest`: feed without messages ends |
| AC-32 | `PaymentFeedTest`: collector that stops early releases the waiting callback |
| AC-33 | `PaymentFeedTest`: unsafe version loses messages |
| AC-34 | Review of the KDoc |
| AC-35 | Build run |

## Impact

- Documentation: 17.6, 17.8, 17.9, 21.9 and 23.8 link to the code. 17.9 gets `Verdict`, 23.8 the new form of the cache. Contents in [18](18-example-project.md), [architecture](architecture.md) and the changelog are extended
- [18.2](18-example-project.md#182-modules): retry moves from `integration` to `concurrency`, because it needs no technology
- Existing code: unchanged
- Becomes obsolete: `AsideCache` in 23.8

## Risks and open questions

- `LoadingCache` could be mistaken for a production cache. The first line of the KDoc therefore points to Caffeine.
- A reader that asked before the change still receives the old value once. No cache can prevent this.
- Between the change at the source and `remove` the old value is visible. The validity limits the damage if `remove` is missed.
- A waiting callback blocks a thread of the source. Some sources end the connection in that case. Then a persistent queue is needed.

---

[Project](../README.md) | [Overview](README.md)
