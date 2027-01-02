# Architecture

[Project](../README.md) | [Overview](README.md)

How the example code is structured and why. The topics themselves are in the [overview](README.md).

## Context

The project is a collection of examples, not an application. It has no network and no users of its API. Only the tests of `integration` use a database, in memory. All data is synthetic.

## Modules

| Module | Contains | Depends on |
|---|---|---|
| `domain` | Value objects shared by the examples | Only the standard library |
| `patterns-gof` | GoF patterns, one package per pattern | `domain`, `kotlinx-coroutines-core` |
| `di` | Payment service, its ports and adapters, composition root | `domain` |
| `concurrency` | Protected state, locks, limits, deadlocks, parallel work, a bounded pool, retry, cache and callbacks, one package per topic | `domain`, `kotlinx-coroutines-core` |
| `integration` | Transactions, outbox, duplicate check for messages and requests, booking as the example, one package per topic | `domain`. Tests: H2 |

In `patterns-gof`, each pattern package has one subpackage per solution: `classic`, `kotlin`, `coroutines`. Types used by several solutions are in the pattern package itself.

## Payment service in `di`

```mermaid
flowchart LR
    root["CompositionRoot"]:::infra -. creates .-> service["PaymentService"]:::app
    root -. creates .-> memory["InMemoryPaymentStore"]:::data
    service --> store["PaymentStore<br/>interface"]:::app
    service --> clock["Clock"]:::external
    memory -- implements --> store

    classDef infra fill:#ccfbf1,stroke:#0d9488,color:#134e4a
    classDef app fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef data fill:#fef9c3,stroke:#ca8a04,color:#713f12
    classDef external fill:#ede9fe,stroke:#7c3aed,color:#4c1d95
```

The service knows only the interface. Only the composition root knows the implementation.

**Submitting a payment**

1. The amount must be positive.
2. The clock and the cutoff time determine the value date.
3. The store saves the payment if its id is new, in one atomic step.
4. The result is `Accepted` or `Duplicate`.

## Booking in `integration`

1. `OnceOnly` stores the request ID. A repeated request receives the stored answer.
2. `BookingService` debits the account and writes the event to the outbox, in the same transaction.
3. `OutboxPublisher` sends the events, one transaction per event, one active instance.
4. `StatementReceiver` enters the event in the statement. `Inbox` skips duplicates.

Every function that takes part in a transaction receives the `Connection` as a parameter. Diagram and criteria: [specification](spec_integration_outbox.md)

## Concurrency

- Value objects, strategies, decorators and the service have no mutable state.
- Whether a payment id is new is decided by the store in one step, not by the service.
- Classes that are not thread-safe say so in their KDoc: `PaymentOrder` (classic) and `UnprotectedHolder`.
- In `concurrency` and `integration`, names that start with `Unsafe` or `unsafe` show a mistake and must not be used.

## Decisions

| Date | Decision | Reason |
|---|---|---|
| 2026-12-31 | Expected failures are results, programming errors are exceptions | A rejected payment is a normal case. Mixed currencies are a mistake in the calling code |
| 2026-12-31 | `Money` never rounds silently | `of` rejects too many decimals, `rounded` requires an explicit rule |
| 2026-12-31 | Coroutines only in `patterns-gof` and `concurrency` | The other modules contain nothing that waits |
| 2026-12-31 | No DI container and no mocking framework | Constructors and in-memory adapters are enough and show the principle |
| 2026-12-31 | Contract tests as abstract classes | Solutions with the same behavior must pass the same test |
| 2026-12-31 | PIT only in `domain`, on request and without a threshold | Few and useful mutations there. For coroutines it mostly changes generated code |
| 2026-12-31 | `BoundedPool` is an example, not a library | It shows the rules for sizing and reviewing. In production HikariCP is used |
| 2027-01-02 | A time limit inside parallel work is a failure (`WorkCancelled`), not a cancellation | Otherwise a worker ends without a message and its result is missing |
| 2027-01-02 | `LoadingCache` is an example, not a library | It shows late writes, loading once and expiry. In production Caffeine is used |
| 2027-01-02 | JDBC without framework in `integration` | The boundary of a transaction stays visible in the code |
| 2027-01-02 | H2 in PostgreSQL mode for tests | Real transactions and locks without Docker. Duplicate key errors are never caught, because PostgreSQL behaves differently there. A wrapper makes the tests as strict |
| 2026-12-31 | Mistakes are part of the production code in `concurrency` and `integration` | Readers find them next to the solution, and tests show their effect |

---

[Project](../README.md) | [Overview](README.md)
