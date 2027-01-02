# 13. Errors, stability and security

[Project](../README.md) | [Overview](README.md)

## 13.1 Error handling

**Gist:** Separate expected domain errors from technical failures and from bugs. Domain errors belong in the return type, bugs should fail fast.

**Remember**
- The best error is one that cannot occur. Design the interface accordingly.
- Handle errors where a decision is possible, not everywhere.

**Read:** DMMF ch. 10 | APoSD ch. 10 | SecDesign ch. 9 | EffKotlin ch. 1 (Items 5-7)

## 13.2 Stability in production

**Gist:** Integration points are the main risk. Failures spread through blocked threads and exhausted pools.

| Pattern | Effect |
|---|---|
| Timeout | No endless waiting |
| Circuit breaker | Stops calls to a failing service |
| Bulkhead | Isolates resources so that one failure does not take down everything |
| Fail fast | Rejects early instead of queuing |
| Back pressure | Slows down the producer |

**Remember**
- Retries without limit and backoff make an outage worse.
- A pool needs an upper limit and a waiting time, see [21.8](21-architecture-and-resource-patterns.md#218-pool).

**Read:** ReleaseIt ch. 4-5 | ReleaseIt ch. 17 (chaos engineering)

## 13.3 Security through design

**Gist:** Strict domain types reject invalid input before it can do harm. Security becomes a property of the design rather than an extra check.

**Remember**
- Validate in this order: origin, size, lexical content, syntax, semantics.
- Do not put business data into technical exceptions or logs.
- Decide for every check what happens if it is not available, see [24.5](24-security-and-recovery.md#245-open-or-closed-on-failure).

**Read:** SecDesign ch. 1, 4-7, 9 | SecDesign ch. 12 (legacy code) | ReleaseIt ch. 11

## 13.4 Permissions, traces and the way back

**Gist:** Small permissions, a second person for risky changes, an audit log, and a tested way back protect against mistakes and against attacks.

**See:** [24. Security and recovery](24-security-and-recovery.md), with Kotlin for approvals, audit log and rollback

**Read:** BSRS ch. 5, 9, 14

## 13.5 Security of APIs

**Gist:** An API is called by programs you do not control. It has to recognize the caller, check the permission for exactly this object, and survive repeated, forged and expensive requests.

**See:** [25. Secure and reliable APIs](25-secure-and-reliable-apis.md), with Kotlin for request IDs, versions, tokens, links, webhooks and foreign addresses

**Read:** ApiSec ch. 3, 5-9

---

[Project](../README.md) | [Overview](README.md)
