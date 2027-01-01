# 5. Architecture

[Project](../README.md) | [Overview](README.md)

## 5.1 Architectural thinking

**Gist:** Architecture is about decisions that are hard to change. Everything is a trade-off, and the *why* matters more than the *how*.

**Read:** FundArch ch. 2, 21 | HardParts ch. 1, 15

## 5.2 Quality attributes

**Gist:** Availability, performance, security, changeability and others drive the architecture more than features do.

**Remember:** Pick a few that really matter and make them measurable.

**Read:** FundArch ch. 4-7 | DDIA ch. 2

## 5.3 Dependency rule (Clean, Hexagonal, Onion)

**Gist:** Source code dependencies point inward to the business rules. Database, web and frameworks are replaceable details at the edge. Ports are interfaces owned by the core, adapters implement them.

```mermaid
flowchart LR
    web["REST controller<br/>(adapter)"]:::client --> service["Application service"]:::app
    service --> domain["Domain model"]:::app
    service --> port["Port (interface)<br/>PaymentRepository"]:::app
    db["Database adapter"]:::infra -. implements .-> port
    db --> table[("Database")]:::data

    classDef client fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef app fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef infra fill:#ccfbf1,stroke:#0d9488,color:#134e4a
    classDef data fill:#fef9c3,stroke:#ca8a04,color:#713f12
```

**Remember:** Worth the effort for complex domain logic. Overhead for plain CRUD.

**Read:** CleanArch ch. 22, 30-32, 34 | LDDD ch. 8 | DMMF ch. 3

## 5.4 Architecture styles

| Style | Good for | Main cost | Read |
|---|---|---|---|
| Layered | Small systems, simple start | Business changes cross all layers | FundArch ch. 10 |
| Modular monolith | Clear domains, one deployment | Needs discipline at module boundaries | FundArch ch. 11 |
| Pipeline | Step-by-step processing | Weak for interaction | FundArch ch. 12 |
| Microkernel | Products with plug-ins | Stable core API needed | FundArch ch. 13 |
| Service-based | Pragmatic middle ground | Shared database | FundArch ch. 14 |
| Event-driven | Decoupling, high load | Hard to trace, eventual consistency | FundArch ch. 15 |
| Microservices | Independent teams and releases | Operations, distributed data | FundArch ch. 18, LDDD ch. 14 |

**See:** warning signs such as services that are too small: [23.10](23-workflows-and-events.md#2310-warning-signs-in-an-architecture)

**Read:** FundArch ch. 19 (choosing a style) | SAPAP (patterns inside and between the styles) | the classic forms with drawbacks and code: [21.1](21-architecture-and-resource-patterns.md#211-architecture-patterns-today)

## 5.5 Splitting a system

**Gist:** Identify components, check dependencies, separate the data, then extract services step by step.

**Remember:** Data is the hard part. Services that share a database are not independent.

**Read:** HardParts ch. 4-6 | DDTrans ch. 10-13

## 5.6 Evolutionary architecture

**Gist:** Plan for change: small steps, automated checks, reversible decisions.

**Read:** EvoArch ch. 1-3, 7

## 5.7 Decisions and documentation

**Gist:** Architecture decision records (ADR) state context, decision and consequences. Diagrams show different levels for different readers.

**Read:** FundArch ch. 21, 23

---

[Project](../README.md) | [Overview](README.md)
