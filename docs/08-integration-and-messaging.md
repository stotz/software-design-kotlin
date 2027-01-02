# 8. Integration and messaging

[Project](../README.md) | [Overview](README.md)

## 8.1 Integration styles

**Gist:** File transfer, shared database, remote procedure call, messaging. Each has its place, messaging decouples most in time.

**Read:** EIP ch. 2

## 8.2 Messaging building blocks

| Topic | Read |
|---|---|
| Channels, dead letter, guaranteed delivery | EIP ch. 4 |
| Message structure, correlation ID, expiration | EIP ch. 5 |
| Routing, splitter, aggregator | EIP ch. 7 |
| Transformation, canonical data model | EIP ch. 8 |
| Endpoints, idempotent receiver | EIP ch. 10 |
| Monitoring and tracing | EIP ch. 11 |

## 8.3 Idempotency

**Gist:** Processing the same message twice has the same effect as processing it once. Retries make this mandatory, because "exactly once" delivery across systems cannot be assumed.

**Remember:** Use a business key or message ID, and store it in the same transaction as the effect.

Idempotent does not mean harmless: a repeated `PUT` can bring back something that was deleted in the meantime, see [25.3](25-secure-and-reliable-apis.md#253-changes-that-overwrite-others). For requests with an ID and a comparison of the content see [25.2](25-secure-and-reliable-apis.md#252-the-same-request-twice).

A duplicate check without an outbox can lose events, see [23.4](23-workflows-and-events.md#234-publishing-without-losing-events).

**Code:** [Inbox.kt](../integration/src/main/kotlin/ch/typedef/design/integration/inbox/Inbox.kt) for messages, with the mistake next to it | [OnceOnly.kt](../integration/src/main/kotlin/ch/typedef/design/integration/request/OnceOnly.kt) for requests

**Read:** EIP ch. 10 | DDIA ch. 12-13

## 8.4 Outbox, saga, process manager

**Gist**
- **Outbox:** store state and outgoing event in one transaction, publish afterwards
- **Saga:** sequence of local transactions with compensating actions
- **Process manager:** central component controlling a complex flow

```mermaid
flowchart TB
    subgraph sender["Sender: one transaction"]
        change["Change business data"]:::step --> entry[("Outbox entry")]:::data
    end
    entry --> job["Job reads the outbox"]:::step --> send["Send message"]:::step --> mark["Mark as sent"]:::step
    subgraph receiver["Receiver: one transaction"]
        known{"Message ID<br/>already known?"}:::decision
        known -- no --> effect["Store ID and effect"]:::step
        known -- yes --> skip["Skip duplicate"]:::done
    end
    send --> known
    send -. "crash before marking:<br/>sent again" .-> job
    style sender fill:none,stroke:#64748b,stroke-dasharray:4 3
    style receiver fill:none,stroke:#64748b,stroke-dasharray:4 3

    classDef data fill:#fef9c3,stroke:#ca8a04,color:#713f12
    classDef step fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef decision fill:#fef9c3,stroke:#ca8a04,color:#713f12
    classDef done fill:#f1f5f9,stroke:#475569,color:#0f172a
```

**Remember**
- Compensation is a business decision, not a technical rollback.
- A saga needs stored state. A library that keeps the steps only in memory compensates after an exception, but not after a crash.
- Between the steps others see intermediate states. Decide which of them are acceptable, for example a reserved amount.

**Read:** LDDD ch. 9 | HardParts ch. 11-12

**Kotlin solution:** outbox in [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once), code in [OutboxPublisher.kt](../integration/src/main/kotlin/ch/typedef/design/integration/outbox/OutboxPublisher.kt), saga with restart in [23.2](23-workflows-and-events.md#232-a-saga-that-survives-a-crash)

## 8.5 In depth

Directing a workflow, order per key, content of events, repairing messages and event sourcing: [23. Workflows and events between services](23-workflows-and-events.md)

---

[Project](../README.md) | [Overview](README.md)
