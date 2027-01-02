# Specification: Stored saga and versions

[Project](../README.md) | [Overview](README.md)

- Status: Draft, waiting for approval
- Repositories: `software-design-kotlin`, module `integration` (second step after [spec_integration_outbox](spec_integration_outbox.md))

## Goal

Two more rules become tested code with a database:

- **Saga:** a sequence of steps in several services, which survives a crash and is undone after a definite "no" ([23.2](23-workflows-and-events.md#232-a-saga-that-survives-a-crash), [23.3](23-workflows-and-events.md#233-undo-the-change-do-not-restore-the-old-value))
- **Versions:** a change is rejected if somebody else was faster ([25.3](25-secure-and-reliable-apis.md#253-changes-that-overwrite-others))

Example for the saga: a transfer between accounts in two services with a database each. Example for the versions: a shared document, because there the operation "add 5" does not help. Both rules apply elsewhere: an order with stock and delivery, a booking of flight and hotel, settings, master data.

A prototype has confirmed the core of both, with H2 2.6.260 and once with PostgreSQL 16.

## Non-goals

- no workflow engine: no branches, no parallel steps, no waiting for people, no deadlines
- no HTTP. The services are called directly, each with its own database
- no conversion of `ETag` and `If-Match`. Section 25.3 explains it
- no merging of two changes to a document
- no new dependency

## Acceptance criteria

**Saga, normal case**

- **AC-1:** Given three steps that succeed, then they run in order, and the saga is completed.
- **AC-2:** Given the same saga ID twice, then there is one saga.
- **AC-3:** The data of the saga is stored at the start and passed to every step. It does not change afterwards.
- **AC-4:** Given a definite "no" from a step, then the finished steps are undone backwards, and the saga is undone. The rejected step itself is not undone. The reason is stored.
- **AC-5:** Given a "no" from the first step, then nothing is undone.

**Saga, trouble**

- **AC-6:** Given a crash after the effect of each step in turn, before the progress is stored, when another instance continues, then each effect exists exactly once. The same while undoing.
- **AC-7:** When a step throws, then the result is unclear. The same step is repeated later with the same key, and nothing is undone.
- **AC-8:** The time until the repetition grows with each failure, up to a limit.
- **AC-9:** After the permitted number of failures the saga stops and waits for a person. It appears in a list with the reason. After `retry` it continues with the same step.
- **AC-10:** Given several instances and many sagas, then each saga is completed, and each effect exists exactly once.
- **AC-11:** While an instance works on a saga, others do not take it, and they do not wait. They take a different one.
- **AC-12:** When an instance needs longer than its reservation, then a second one may run the same step. Only one result is stored, and the effect exists once.
- **AC-13:** Given a saga of an unknown type, for example after a change of its steps, then the runner does not touch it, and it appears in the list.
- **AC-14:** Two steps with the same name, no steps, or limits that are not positive are rejected at the start.

**Services that take part**

- **AC-15:** Given a request that was rejected, when a late copy of it arrives after the cause has gone, then it is still rejected.
- **AC-16:** Given the unsafe service that remembers only successes, then the late copy is executed, and nobody undoes it.
- **AC-17:** Undoing is the opposite booking. Money that arrived in the meantime remains.

**Versions**

- **AC-18:** Given two people with the same version, when both save, then the first succeeds. The second learns that the document has changed, and nothing is overwritten.
- **AC-19:** Given 16 simultaneous savers with the same version, then exactly one succeeds.
- **AC-20:** Given a document that was deleted, or deleted and created again, when an old request arrives, then it changes nothing.
- **AC-21:** Deleting also requires the version.
- **AC-22:** Creating a document that exists is reported and changes nothing.
- **AC-23:** Given a save whose answer was lost, when the client repeats it through `OnceOnly` with the same ID, then it receives the first answer. Without `OnceOnly` it learns "changed", although the change was its own.
- **AC-24:** Given the unsafe version that loads, checks and then writes without a condition, when two save at the same time, then one change is lost.

**General**

- **AC-25:** The KDoc names the protected state, the behavior with several threads, and the section of the documentation.
- **AC-26:** `./gradlew build` completes without errors and without new warnings.

## Solution

```mermaid
flowchart TB
    due[("saga table:<br/>due entries")]:::data --> claim["Reserve one<br/>short transaction"]:::step
    claim --> run["Run or undo one step<br/>no transaction open"]:::external
    run --> result{"Answer"}:::decision
    result -- done --> store["Store progress<br/>only with the same version"]:::step
    result -- "definite no" --> undo["Switch to undoing"]:::step
    result -- "exception: unclear" --> later["Same step later,<br/>after the last failure a person decides"]:::fallback
    undo --> store
    later --> store
    store --> due

    classDef data fill:#fef9c3,stroke:#ca8a04,color:#713f12
    classDef step fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef external fill:#ede9fe,stroke:#7c3aed,color:#4c1d95
    classDef decision fill:#fef9c3,stroke:#ca8a04,color:#713f12
    classDef fallback fill:#ffedd5,stroke:#ea580c,color:#7c2d12
```

```text
ch.typedef.design.integration.saga        SagaStep, StepResult, SagaDefinition, SagaStore, SagaRunner
ch.typedef.design.integration.transfer    TransferSaga, AccountService
ch.typedef.design.integration.document    Documents
```

| File | Mistake next to it |
|---|---|
| `AccountService.kt` | `UnsafeAccountService`: remembers only successes |
| `Documents.kt` | `UnsafeDocuments`: checks and writes in two steps |

**Decisions**

- **No open transaction during a step.** A step calls another service and can take long. The runner reserves the saga for a limited time in a short transaction, runs the step, and stores the result in a second one. The outbox decides differently, because there one short call per event is enough.
- **The version protects the result, the key protects the effect.** If a reservation expires, two instances may run the same step. The version lets one of them store its result, and the service recognizes the key. In the prototype with a reservation of zero seconds, about 100 results were discarded, and all balances were correct.
- **A "no" is stored like a "yes".** The services use the existing `OnceOnly`, which does this. Otherwise a request that was delayed on its way can still take effect after the saga was undone (found by the prototype, now also in 23.2).
- **The type contains a version**, for example `transfer-1`. If steps are added, renamed or reordered, it becomes `transfer-2`. Old sagas continue with the old definition until none is left.
- **The key contains saga, step and direction.** Running and undoing are two different requests.
- **Numbers of versions come from one sequence** for all documents. A number never returns, also not after deleting and creating again.
- **Check and write in one statement:** `UPDATE ... WHERE id = ? AND version = ?`. The number of rows decides.
- **Time** comes from a `Clock`. Tests do not wait.

**Rejected alternatives**

- Lock on the saga row during the step, as in the outbox: simpler, but holds a connection for the duration of a remote call.
- Saga through events only, without a central runner: fewer calls, but nobody knows the state of the whole. See [23.1](23-workflows-and-events.md#231-who-directs-the-workflow).
- Time of the change or hash of the content as a version: two changes can have the same time, and a hash returns with the old content.
- Locking a document while somebody edits it: needs a rule for people who go to lunch.

## Test plan

- General rules of the saga with steps that record their calls, in memory. The transfer with two databases
- AC-6: a crash after every single effect, in both directions, for three steps
- AC-10: 4 instances and 40 sagas with real threads
- AC-12: reservation that has expired at once, so that steps really run twice
- AC-15 and AC-16: account not covered, then money arrives, then the late copy
- Not covered by the prototype: AC-8, AC-9 apart from stopping, AC-11, AC-13, AC-17, AC-24
- After the tests pass, the code is broken on purpose, among others: undo forwards, undo the rejected step, key without direction, result stored without checking the version, version per document starting at 1

## Impact

- New tables `saga` and `document` and a sequence in `schema.sql`
- Documentation: 23.2, 23.3 and 25.3 link to the code, 18.2, architecture, README and changelog are extended
- Existing code: unchanged
- Becomes obsolete: nothing. The short form in 23.2 remains as an introduction

## Risks and open questions

- `SagaRunner` could be mistaken for a workflow engine. The first line of the KDoc therefore names the limits.
- A reservation that is much too short causes needless repetitions, one that is much too long delays the continuation after a crash.
- Between the steps others see intermediate states, here money that has left one account and not arrived at the other.
- A saga that waits for a person is easily forgotten. Without an alarm on the list, AC-9 does not help.

---

[Project](../README.md) | [Overview](README.md)
