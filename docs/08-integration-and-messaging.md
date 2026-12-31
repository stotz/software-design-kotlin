# 8. Integration and messaging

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

**Read:** EIP ch. 10 | DDIA ch. 12-13

## 8.4 Outbox, saga, process manager

**Gist**
- **Outbox:** store state and outgoing event in one transaction, publish afterwards
- **Saga:** sequence of local transactions with compensating actions
- **Process manager:** central component controlling a complex flow

**Remember:** Compensation is a business decision, not a technical rollback.

**Read:** LDDD ch. 9 | HardParts ch. 11-12

**Kotlin solution:** see [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once)

---

[Overview](README.md)
