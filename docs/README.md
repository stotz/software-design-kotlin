# Software Design Overview

[Project](../README.md)

A compact map of software design topics. Each entry gives the core idea and points to the book chapters that treat it well. Details belong in the books, not here.

**How to read an entry**

- **Gist** - what the topic is about
- **Remember** - rules of thumb and typical mistakes
- **Read** - best source first, others only if they add something

Book short names such as `LDDD` or `APoSD` are listed in the [book index](book-index.md), together with the edition the chapter numbers refer to.

## Topics

1. [Foundations](01-foundations.md)
2. [Semantics and domain modeling (DDD)](02-domain-modeling.md)
3. [Boundaries and coupling](03-boundaries-and-coupling.md)
4. [Principles: SOLID, IoC, DI](04-solid-ioc-di.md)
5. [Architecture](05-architecture.md)
6. [Patterns: GoF and POSA](06-patterns.md)
7. [API design](07-api-design.md)
8. [Integration and messaging](08-integration-and-messaging.md)
9. [Data and distributed systems](09-data-and-distributed-systems.md)
10. [Concurrency](10-concurrency.md)
11. [Testing and TDD](11-testing-and-tdd.md)
12. [Refactoring and legacy code](12-refactoring-and-legacy-code.md)
13. [Errors, stability and security](13-errors-stability-security.md)
14. [Delivery and teams](14-delivery-and-teams.md)
15. [Readable code](15-readable-code.md)
16. [Kotlin in practice](16-kotlin-in-practice.md)
17. [Kotlin solutions](17-kotlin-solutions.md)
18. [Example project](18-example-project.md)
19. [Threads, virtual threads and coroutines](19-threads-and-coroutines.md)
20. [Review exercises](20-review-exercises.md)
21. [Architecture and resource patterns](21-architecture-and-resource-patterns.md)
22. [Kinds of tests and hard-to-test code](22-kinds-of-tests.md)
23. [Workflows and events between services](23-workflows-and-events.md)
24. [Security and recovery](24-security-and-recovery.md)
25. [Secure and reliable APIs](25-secure-and-reliable-apis.md)

## Reference

- [Quick lookup](quick-lookup.md) - from question to section
- [Book index](book-index.md) - short names and editions
- [Book profiles](book-profiles.md) - strengths and weaknesses of selected books

## Architecture and specifications

- [Architecture of the example project](architecture.md)
- [Pilot with GoF patterns and dependency injection](spec_patterns_pilot.md)
- [Module concurrency](spec_concurrency.md)
- [Module concurrency, parallel work and bounded pool](spec_concurrency_parallel_work.md)
- [Module concurrency, retry, loading once, cache and callbacks](spec_concurrency_loading_and_events.md)
- [Module integration, outbox, duplicate messages and repeated requests](spec_integration_outbox.md)
- [Module integration, stored saga and versions](spec_integration_saga_and_versions.md) (draft)

## Template for new entries

```markdown
### X.Y Topic

**Gist:** One to three sentences with the core idea.

**Remember**
- Rule of thumb or typical mistake

**Read:** SHORTNAME ch. N | SHORTNAME "Chapter title" p. N (what it adds)
```

**Open topics**

- [ ] Observability (logs, metrics, traces)
- [ ] Requirements engineering
- [ ] Performance engineering

---

[Project](../README.md)
