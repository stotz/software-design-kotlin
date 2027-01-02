# Specification: Outbox, duplicate messages and repeated requests

[Project](../README.md) | [Overview](README.md)

- Status: Implemented. Approved and built on 2027-01-02
- Repositories: `software-design-kotlin`, new module `integration` (first step)

## Goal

Two rules exist only as text so far: publish events without losing them ([17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once), [23.4](23-workflows-and-events.md#234-publishing-without-losing-events)), and execute a repeated message or request only once ([8.3](08-integration-and-messaging.md#83-idempotency), [25.2](25-secure-and-reliable-apis.md#252-the-same-request-twice)). Both depend on transactions. A test with a map in memory cannot show whether they work, so this module uses a real database.

The example: a payment is booked, an event goes out, and a second service keeps a statement. The rules apply to any service that changes data and informs others, for example orders, user accounts or documents.

A prototype with H2 2.6.260 has confirmed the core of each solution before the approval.

## Non-goals

- no real broker. An interface with a fake, which can fail at every position
- no Spring, no ORM, no connection pool, no migration tool. Plain JDBC, so that the transaction stays visible
- no coroutines. JDBC blocks. With many calls, virtual threads are the simple answer ([19](19-threads-and-coroutines.md))
- no saga, no versions with `ETag`. Both are the next step of this module
- no reading of the database log (change data capture). It is named as an alternative
- no scheduler. Who calls the publisher regularly is up to the application
- no PostgreSQL in the build. The SQL is chosen to fit both. The tests were run once with PostgreSQL 16, see [11.8](11-testing-and-tdd.md#118-mutation-tests)

## Acceptance criteria

**Transaction**

- **AC-1:** When the work succeeds, then it is committed. When it throws, also an `Error`, then everything is rolled back and the exception reaches the caller.
- **AC-2:** When rolling back fails as well, then the first exception reaches the caller, and the second is attached to it.
- **AC-3:** The connection is closed in every case. The isolation level is set to read committed and does not depend on the default of the database.

**Booking with outbox**

- **AC-4:** Given a booking, then balance and event are stored together. When anything fails in between, then neither is stored.
- **AC-5:** Given a booking that is not covered, then the result says so, and there is no event.
- **AC-6:** Given the unsafe version that publishes after the commit, when it crashes in between, then the booking exists and the event is lost.

**Publisher**

- **AC-7:** Given unsent events, then each is sent and marked as sent.
- **AC-8:** When it crashes before sending, then the event is sent at the next run.
- **AC-9:** When it crashes after sending and before marking, then the event is sent twice with the same message ID.
- **AC-10:** Given simultaneous bookings in several threads and two publishers, then each event is sent once, and the events of one account arrive in the order of their bookings.
- **AC-11:** While one publisher is working, a second one ends at once without waiting. When the first one loses its connection, then the second can take over.
- **AC-12:** When the broker cannot be reached, then the run ends with this failure, nothing is marked, and the next run continues with the same event.
- **AC-13:** When the broker rejects an event for good, then it is put aside with the reason. Later events of the same key wait, other keys continue.
- **AC-14:** When an event that was put aside is released, then it and the waiting ones are sent in the original order.
- **AC-15:** The time of the oldest unsent event and the number of those put aside can be read, for monitoring.
- **AC-16:** Sent events older than a given time can be deleted. Unsent ones and those put aside are never deleted.
- **AC-17:** Given the unsafe version that remembers the last number it has read, when a transaction with a smaller number commits later, then its event is never sent.

**Receiver**

- **AC-18:** Given a message that arrives twice, then the effect happens once. The second call returns "duplicate".
- **AC-19:** Given 20 simultaneous deliveries of the same message, then the effect happens once.
- **AC-20:** When the effect fails, then the message counts as not received, and the next delivery is processed.
- **AC-21:** Given two receivers with a common table, then each processes the message.
- **AC-22:** Given the unsafe version that looks up first and stores later, without a primary key, when two deliveries arrive at the same time, then the effect happens twice.

**Repeated requests**

- **AC-23:** Given the same client, request ID and content, then the action runs once, and the second call returns the stored answer, marked as repeated.
- **AC-24:** Given the same ID with different content, then the action does not run, and the result says so.
- **AC-25:** Given two clients with the same ID, then both are executed.
- **AC-26:** Given 20 simultaneous attempts, then the action runs once, and all receive the same answer.
- **AC-27:** When the action fails, then the ID is free again.
- **AC-28:** When the first attempt takes longer than the lock timeout, then the second receives `StillRunning` and not an unknown SQL exception.
- **AC-29:** An ID that is too short or too long is rejected before the database is asked.

**As a whole**

- **AC-30:** Given a repeated request for a booking, a crash at each position of the publisher and every message delivered twice, then the account is debited once, and the statement contains the booking once.

**General**

- **AC-31:** The KDoc names the protected state, the behavior with several threads, and the section of the documentation. Each SQL statement whose order matters says why.
- **AC-32:** Production code depends only on `domain` and the JDK. H2 is a test dependency.
- **AC-33:** `./gradlew build` completes without errors and without new warnings.

## Solution

```mermaid
flowchart TB
    request["Request with ID"]:::start --> once["OnceOnly"]:::step
    subgraph sender["One transaction"]
        once --> booking["BookingService"]:::step
        booking --> tables[("account, request, outbox")]:::data
    end
    tables --> publisher["OutboxPublisher"]:::step
    publisher --> broker["Broker<br/>interface"]:::external
    broker --> inbox
    subgraph receiver["One transaction"]
        inbox["Inbox"]:::step --> statement[("inbox, statement")]:::data
    end
    style sender fill:none,stroke:#64748b,stroke-dasharray:4 3
    style receiver fill:none,stroke:#64748b,stroke-dasharray:4 3

    classDef start fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef step fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef data fill:#fef9c3,stroke:#ca8a04,color:#713f12
    classDef external fill:#ede9fe,stroke:#7c3aed,color:#4c1d95
```

```text
ch.typedef.design.integration.jdbc       Transactions, Sql (internal)
ch.typedef.design.integration.outbox     Outbox, OutboxPublisher, Broker, OutboxMessage
ch.typedef.design.integration.inbox      Inbox
ch.typedef.design.integration.request    OnceOnly, RequestKey, Outcome
ch.typedef.design.integration.booking    BookingService, PaymentBooked, StatementReceiver
```

| File | Mistake next to it |
|---|---|
| `BookingService.kt` | `UnsafeBookingService`: commits, then publishes |
| `OutboxPublisher.kt` | `UnsafeOutboxReader`: remembers the last number |
| `Inbox.kt` | `UnsafeInbox`: looks up, then stores |

The tables are in one file, `schema.sql`, with a comment for every key and index.

**Decisions**

- **One transaction, passed on visibly.** Every function that takes part receives the `Connection`. Whoever reads the code sees what belongs together. Frameworks hide this in an annotation.
- **Insert first, then decide.** `INSERT ... ON CONFLICT DO NOTHING` returns 0 or 1. If another transaction is inserting the same key, the database waits until it is decided: after a commit the result is 0, after a rollback 1 (tested).
- **No catching of the duplicate key error.** H2 continues in the same transaction afterwards (tested). PostgreSQL does not, it rejects every further statement until the rollback (tested with PostgreSQL 16). Such code passes every test with H2 and fails in production.
- **One publisher at a time.** It locks one row in the table `publisher` with `FOR UPDATE SKIP LOCKED`. The lock ends with the connection, so nobody has to clean up after a crash. Any number of instances may run, one of them works.
- **One transaction per event.** After a crash at most one event is sent twice. With a whole batch per transaction it would be the whole batch.
- **Update the business row first, then write the event.** The lock on the account row puts the bookings of one account in order, and the numbers in the outbox follow. The other way round, the numbers can be in the wrong order (tested).
- **Three answers of the broker:** accepted, `BrokerUnavailable` (temporary, the run ends), `MessageRejected` (permanent, the event is put aside). Every other exception counts as unknown, and the event is sent again later.
- **Put aside per key.** One bad event must not stop everything. But overtaking it would break the order for its key.

**Rejected alternatives**

- Several publishers that share the work with `SKIP LOCKED` on the events: faster, but the order per key is lost. Possible later with a fixed division of the keys.
- Reading the outbox by the last number: loses events, see AC-17.
- Sending outside the transaction with a reservation that expires: does not hold a connection while sending. But it needs a time limit, and a slow sender can lose its reservation without noticing. Worth it if sending takes long.
- Change data capture, for example Debezium: no polling, but an additional system to operate.
- PostgreSQL with Testcontainers: closer to production, but needs Docker. The tests are written so that only the `DataSource` has to be exchanged.

**New dependency, only for tests**

| Library | Version | Reason |
|---|---|---|
| `com.h2database:h2` | 2.6.260 | Transactions and locks without Docker. Needs Java 11 or later |

Not older: this version fixes lock waits that never ended and a deadlock in which both transactions failed.

H2 runs in memory with `MODE=PostgreSQL`, one database per test, and a lock timeout set by the test.

## Test plan

- A crash is a fake broker that throws before or after accepting. No hooks for tests in the production code
- Simultaneous work uses real threads, a common start and an upper limit of ten seconds
- AC-10: 8 threads with 50 bookings each on two accounts, so 400 events. The event contains the new balance, so a wrong order is visible
- AC-11: the connection of the first publisher is closed without a commit
- AC-28: lock timeout of 200 ms, the first attempt waits for a signal of the test
- After the tests pass, the code is broken on purpose, among others: entry written before the account row, no lock for the publisher, key missing in the condition for waiting events, effect outside the transaction. Result in [11.8](11-testing-and-tdd.md#118-mutation-tests)

**Where the criteria are tested**

| Criterion | Test |
|---|---|
| AC-1 | `TransactionsTest`: successful work, exception and error, failed commit |
| AC-2 | `TransactionsTest`: failure while rolling back does not replace the first one |
| AC-3 | `TransactionsTest`: connection is closed, auto-commit is off before the first statement, isolation level does not depend on the default |
| AC-4 | `BookingServiceTest`: stored together, failure after the booking, event that cannot be stored |
| AC-5 | `BookingServiceTest`: whole balance can be used but not more |
| AC-6 | `BookingServiceTest`: unsafe version loses the event in a crash |
| AC-7 | `OutboxPublisherTest`: messages are sent once and completely |
| AC-8 | `OutboxPublisherTest`: crash before sending delays the message |
| AC-9 | `OutboxPublisherTest`: crash after sending repeats the message with the same id |
| AC-10 | `OutboxPublisherTest`: simultaneous bookings and publishers keep the order of each account |
| AC-11 | `OutboxPublisherTest`: second publisher does not wait, lost connection frees its place |
| AC-12 | `OutboxPublisherTest`: unavailable broker ends the run and loses nothing |
| AC-13 | `OutboxPublisherTest`: rejected message stops its own key only |
| AC-14 | `OutboxPublisherTest`: released message and the waiting ones keep their order |
| AC-15 | `OutboxPublisherTest`: status shows the age of the oldest unsent message, rejected message |
| AC-16 | `OutboxPublisherTest`: only messages sent before the limit are deleted |
| AC-17 | `OutboxPublisherTest`: reader that remembers the last number loses a late message |
| AC-18 | `InboxTest`: second delivery has no effect |
| AC-19 | `InboxTest`: simultaneous deliveries take effect once |
| AC-20 | `InboxTest`: failed effect counts as not received |
| AC-21 | `InboxTest`: two receivers with a common table both process the message |
| AC-22 | `InboxTest`: unsafe version takes effect twice |
| AC-23 | `OnceOnlyTest`: repeated request receives the stored answer |
| AC-24 | `OnceOnlyTest`: same id with different content is not executed |
| AC-25 | `OnceOnlyTest`: two clients can use the same id |
| AC-26 | `OnceOnlyTest`: simultaneous attempts run once and receive the same answer |
| AC-27 | `OnceOnlyTest`: failed action leaves the id free |
| AC-28 | `OnceOnlyTest`: attempt that waits too long learns that the first is still running |
| AC-29 | `OnceOnlyTest`: length of client and id is limited |
| AC-30 | `EndToEndTest` |
| AC-31 | Review of KDoc and SQL |
| AC-32 | `integration/build.gradle.kts` |
| AC-33 | Build run |

## Impact

- New module `integration` in `settings.gradle.kts`, H2 in the version catalog
- Documentation: 8.3, 8.4, 17.12, 23.4 and 25.2 link to the code. [Architecture](architecture.md): the statement "no database" is limited to production code. [18.2](18-example-project.md#182-modules) and the changelog are extended
- Existing code: unchanged

## Risks and open questions

- **H2 is not PostgreSQL.** The mode adapts the syntax, not the behavior. One difference is known and avoided, see above. Before using the code in production, the same tests should run against the real database.
- The publisher holds a connection while it sends. The broker therefore needs a short time limit of its own.
- An event that was put aside stops its key until somebody acts. Without an alarm nobody notices, hence AC-15.
- The inbox grows. Its entries can be deleted after the longest time in which the broker may deliver again.
- Effects outside the database, such as an email, are still not exactly once.

---

[Project](../README.md) | [Overview](README.md)
