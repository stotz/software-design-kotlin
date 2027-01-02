# Quick lookup

[Project](../README.md) | [Overview](README.md)

| Question | Start here |
|---|---|
| Where do I draw the boundary? | LDDD ch. 3, 10 |
| Is this coupling a problem? | Coupling ch. 7-10 |
| Should I split this service? | HardParts ch. 7 |
| Which architecture style fits? | FundArch ch. 19 |
| What belongs in one transaction? | LDDD ch. 6 |
| How do I prevent invalid data? | DMMF ch. 6, SecDesign ch. 5 |
| Do my tests notice mistakes? | see [11.8](11-testing-and-tdd.md#118-mutation-tests) |
| Which kind of test do I need? | see [22.1](22-kinds-of-tests.md#221-which-test-for-which-question) |
| How do I test a singleton? | see [22.8](22-kinds-of-tests.md#228-testing-a-singleton) |
| Which patterns are hard to test? | see [22.7](22-kinds-of-tests.md#227-patterns-and-their-testability) |
| What should I mock? | see [22.2](22-kinds-of-tests.md#222-test-doubles), UnitTest ch. 5, 9 |
| How do I change code without tests? | see [22.3](22-kinds-of-tests.md#223-golden-master) and [22.6](22-kinds-of-tests.md#226-what-makes-code-hard-to-test), Legacy ch. 4, 13 |
| How do I change an API safely? | see [25.7](25-secure-and-reliable-apis.md#257-changing-an-api), API ch. 8 |
| How do I handle duplicate messages? | EIP ch. 10 |
| How do I survive a failing dependency? | ReleaseIt ch. 5 |
| Why is my coroutine not cancelled? | 10.4, KtCoroutines "Cancellation" p. 140 |
| Which GoF pattern fits my problem? | see [6.2](06-patterns.md#62-gof-design-patterns) |
| Which pattern does Kotlin make unnecessary? | see [6.2](06-patterns.md#62-gof-design-patterns), [16.2](16-kotlin-in-practice.md#162-language-features-that-replace-patterns), [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) |
| Is there tested Kotlin code for this problem? | see [17](17-kotlin-solutions.md) |
| Where do I wire my objects? | DI-PPP ch. 4, 7 |
| Do I need a DI container? | DI-PPP ch. 12 |
| My constructor has too many parameters. What now? | DI-PPP ch. 6 |
| Which pattern is there beyond GoF? | see [6.7](06-patterns.md#67-patterns-beyond-gof) |
| Is this pattern safe with several threads? | see [6.9](06-patterns.md#69-gof-patterns-and-concurrency) |
| Do coroutines improve this pattern? | see [6.8](06-patterns.md#68-patterns-and-coroutines) |
| Threads, virtual threads or coroutines? | see [19.2](19-threads-and-coroutines.md#192-choosing) |
| Do I need a lock here, and which one? | see [19.4](19-threads-and-coroutines.md#194-protecting-state), [19.5](19-threads-and-coroutines.md#195-rules-for-locks-and-mutex) |
| Why does nothing move any more? | see [19.6](19-threads-and-coroutines.md#196-finding-the-problem) |
| How do I combine several parallel results? | see [17.22](17-kotlin-solutions.md#1722-failures-with-async) |
| How do I spread work over several workers? | see [17.23](17-kotlin-solutions.md#1723-pipeline-fan-out-and-fan-in) |
| How do I take the fastest answer? | see [17.24](17-kotlin-solutions.md#1724-first-answer-wins) |
| Which flow loses no events? | see [17.25](17-kotlin-solutions.md#1725-events-that-must-arrive) |
| How large should my connection pool be? | see [21.8](21-architecture-and-resource-patterns.md#218-pool) |
| When and how do I retry? | see [17.9](17-kotlin-solutions.md#179-retry-with-a-limit) |
| Why does the cache return an old value? | see [23.8](23-workflows-and-events.md#238-cache-aside-and-the-late-write) |
| May I cache this? | see [21.9](21-architecture-and-resource-patterns.md#219-cache-and-evictor) |
| What do I do with bad lines in a file? | see [21.3](21-architecture-and-resource-patterns.md#213-pipeline-with-bad-records) |
| Do I need two-phase commit? | see [21.11](21-architecture-and-resource-patterns.md#2111-several-participants-one-result) |
| Orchestration or choreography? | see [23.1](23-workflows-and-events.md#231-who-directs-the-workflow) |
| How do I undo a step in another service? | see [23.2](23-workflows-and-events.md#232-a-saga-that-survives-a-crash), [23.3](23-workflows-and-events.md#233-undo-the-change-do-not-restore-the-old-value) |
| Why do events get lost? | see [23.4](23-workflows-and-events.md#234-publishing-without-losing-events) |
| How do I keep messages in order? | see [23.5](23-workflows-and-events.md#235-keeping-the-order-per-key) |
| All data in the event, or only the key? | see [23.6](23-workflows-and-events.md#236-what-belongs-in-an-event) |
| How do I build a four-eyes check? | see [24.3](24-security-and-recovery.md#243-four-eyes) |
| The check is down. Let it pass or stop? | see [24.5](24-security-and-recovery.md#245-open-or-closed-on-failure) |
| What belongs in an audit log? | see [24.6](24-security-and-recovery.md#246-audit-log) |
| How do I protect the build? | see [24.7](24-security-and-recovery.md#247-does-production-run-what-was-reviewed) |
| May I roll back after a security fix? | see [24.8](24-security-and-recovery.md#248-rollback-and-its-limit) |
| How do I make sure that a failure never commits? | see [17.26](17-kotlin-solutions.md#1726-rollback-unless-committed-c-and-kotlin) |
| How do I publish an event without losing it? | see [23.4](23-workflows-and-events.md#234-publishing-without-losing-events) |
| A request arrived twice. What now? | see [25.2](25-secure-and-reliable-apis.md#252-the-same-request-twice) |
| How do I stop two people overwriting each other? | see [25.3](25-secure-and-reliable-apis.md#253-changes-that-overwrite-others) |
| The operation takes minutes. What do I answer? | see [25.4](25-secure-and-reliable-apis.md#254-operations-that-take-long) |
| How do I page through a long list? | see [25.5](25-secure-and-reliable-apis.md#255-long-lists) |
| Cookie, token, JWT or certificate? | see [25.8](25-secure-and-reliable-apis.md#258-tokens) |
| Does CORS protect my API? | see [25.10](25-secure-and-reliable-apis.md#2510-browsers) |
| In whose name does a service call another one? | see [25.11](25-secure-and-reliable-apis.md#2511-calls-on-behalf-of-a-user) |
| May my service load an address it was given? | see [25.13](25-secure-and-reliable-apis.md#2513-fetching-foreign-addresses) |
| How do I check a webhook? | see [25.14](25-secure-and-reliable-apis.md#2514-webhooks-and-signed-requests) |
| How do I practise reviewing? | see [20](20-review-exercises.md) |
| Can my services block each other? | see [19.7](19-threads-and-coroutines.md#197-distributed-deadlocks) |

---

[Project](../README.md) | [Overview](README.md)
