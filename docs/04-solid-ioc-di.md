# 4. Principles: SOLID, IoC, DI

[Project](../README.md) | [Overview](README.md)

## 4.1 SOLID

| Principle | Core statement | Chapter |
|---|---|---|
| Single responsibility | A module answers to one group of stakeholders only. It does not mean "does one thing". | CleanArch ch. 7 |
| Open-closed | Extend behavior without changing existing code, at known variation points. | CleanArch ch. 8 |
| Liskov substitution | A subtype honors the contract of its base type, not only the signature. | CleanArch ch. 9 |
| Interface segregation | Do not depend on what you do not use. | CleanArch ch. 10 |
| Dependency inversion | Policy does not depend on details. Both depend on abstractions. | CleanArch ch. 11 |

**Remember:** Use SOLID as review questions, not as laws. Applied mechanically it produces many shallow classes. APoSD ch. 4 is the counterweight.

## 4.2 IoC, DIP, DI and containers

These terms are often mixed up:

| Term | Meaning |
|---|---|
| **IoC** (inversion of control) | General principle: the framework calls your code, not the other way round |
| **DIP** (dependency inversion) | Design rule about the direction of source code dependencies |
| **DI** (dependency injection) | Technique: dependencies are passed in instead of created inside |
| **DI container** | Tool that wires objects, for example Spring or Koin. Optional |

```mermaid
flowchart TB
    root["Composition root<br/>creates and connects everything"]:::client
    root --> service["PaymentService"]:::app
    root --> repository["InMemoryPayments"]:::infra
    root --> clock["Clock"]:::infra
    repository -. passed in .-> service
    clock -. passed in .-> service

    classDef client fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef app fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef infra fill:#ccfbf1,stroke:#0d9488,color:#134e4a
```

Only the composition root knows the concrete classes. The service knows interfaces.

**Remember**
- DI works without a container ("Pure DI"). The container is a convenience, not the principle.
- Inject volatile dependencies: database, clock, network, random values. Stable ones, such as standard library types, can be created directly.
- An interface with a single implementation needs a reason, such as a boundary or a test seam.

**Read:** DI-PPP ch. 1, 3 | CleanArch ch. 11 (DIP)

## 4.3 DI patterns

| Pattern | Use | Note |
|---|---|---|
| Composition root | Always | One place near the entry point where all objects are wired. Only this place knows the container |
| Constructor injection | Default | Dependencies are visible, objects are always complete |
| Method injection | Dependency differs per call | For example the current user or a request context |
| Property injection | Rarely | Only for optional dependencies with a good local default |

**Read:** DI-PPP ch. 4, 7 | CleanArch ch. 26 | EffKotlin ch. 5 (Item 35, also clock and ID generation as dependencies)

**Code:** [PaymentService.kt](../di/src/main/kotlin/ch/typedef/design/di/PaymentService.kt) | [CompositionRoot.kt](../di/src/main/kotlin/ch/typedef/design/di/CompositionRoot.kt)

## 4.4 DI anti-patterns and smells

| Problem | Why it hurts |
|---|---|
| Control freak | A class creates its volatile dependencies itself and cannot be decoupled or tested |
| Service locator | Hides dependencies, errors appear only at runtime |
| Ambient context | Global access to a dependency, hidden and hard to test |
| Constrained construction | Forces all implementations to have the same constructor signature |
| Constructor over-injection | Too many parameters, usually a sign of too many responsibilities |
| Cyclic dependencies | Usually a sign of a wrong cut |

**Remember:** Constructor over-injection is a useful warning. Fix the design, do not hide the parameters in a container or locator.

**Read:** DI-PPP ch. 5 (anti-patterns), ch. 6 (code smells)

## 4.5 Object lifetime

**Gist:** The composition root also decides how long objects live: singleton, scoped (for example per request) or transient.

**Remember**
- Captive dependency: a long-lived object holds a short-lived one and keeps it alive too long. Typical case: a singleton with a request-scoped dependency.
- Singletons must be thread-safe, see [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking).
- Whoever creates a resource also closes it.

**Read:** DI-PPP ch. 8

## 4.6 Cross-cutting concerns

**Gist:** Logging, transactions, caching or authorization wrap the business logic as decorators instead of being mixed into it.

**Remember:** Narrow, uniform interfaces (for example one per use case) make a single decorator reusable for many services. Proxy-based frameworks such as Spring AOP do the same at runtime, but less visibly.

**Read:** DI-PPP ch. 9-10 | KtAdvanced "Interface delegation" p. 37 (decorators with `by`) | DI-PPP ch. 11 (tool-based AOP and its drawbacks)

## 4.7 DI containers

**Gist:** A container automates wiring, lifetime and interception. It pays off with many components, for small applications Pure DI is often clearer.

**Remember:** Domain code must not know the container. Framework annotations in the domain are a coupling to be chosen deliberately.

**Read:** DI-PPP ch. 12 | CleanArch ch. 32 (frameworks are details)

> **Note:** DI-PPP uses C# and .NET. Chapters 1-10 transfer well to Kotlin, the product chapters on .NET containers from ch. 13 on can be skipped.

## 4.8 Composition over inheritance

**Gist:** Inheritance couples a subclass to the implementation of its parent. Composition only uses the interface.

**Read:** GoF ch. 1 | EffKotlin ch. 6 (Item 36) | PragProg ch. 5 (Topic 31)

---

[Project](../README.md) | [Overview](README.md)
