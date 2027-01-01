# 6. Patterns: GoF and POSA

[Project](../README.md) | [Overview](README.md)

## 6.1 What a pattern is

**Gist:** A proven solution to a recurring problem in a context, including its drawbacks. The forces and consequences are more valuable than the class diagram.

**Remember:** Name the problem first. A pattern without a problem is just extra structure.

**Read:** GoF ch. 1 | POSA1 ch. 1 | POSA5 ch. 1 (forces: 1.4, context: 1.5)

## 6.2 GoF design patterns

**Gist:** Each pattern makes one aspect of the design changeable and pays for it with indirection. Decide first what has to vary, then pick the pattern.

How hard each pattern is to test, and how to do it: [22.7](22-kinds-of-tests.md#227-patterns-and-their-testability).

**Creational** (GoF ch. 3)

| Pattern | Lets you vary | Main cost | In Kotlin | Page |
|---|---|---|---|---|
| Abstract Factory | A whole family of related products | A new kind of product changes every factory | Interface with factory functions, chosen in the composition root | 87 |
| Builder | How a complex object is assembled | One more type per representation | Named arguments. DSL for nested structures | 97 |
| Factory Method | Which subclass is created | Subclassing only to change the product | Factory function or a function parameter `() -> T` | 107 |
| Prototype | Which configured object is copied | Deep or shallow copy must be decided | `copy()` on immutable data classes | 117 |
| Singleton | Access to the only instance | Global state, hidden dependency, hard to test | One instance created in the composition root. `object` only without state, see [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking) | 127 |

**Structural** (GoF ch. 4)

| Pattern | Lets you vary | Main cost | In Kotlin | Page |
|---|---|---|---|---|
| Adapter | The interface of an existing class | One more layer to maintain | Class implementing your port. Extension function for small cases | 139 |
| Bridge | Abstraction and implementation separately | Two hierarchies from the start | Constructor parameter of an interface type | 151 |
| Composite | Structure of a part-whole tree | Type system no longer restricts the children | Sealed type with recursive functions, see [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) | 163 |
| Decorator | Responsibilities added around an object | Many small objects, identity differs | Delegation with `by`, see [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) for a trap | 175 |
| Facade | The entrance to a subsystem | Can grow into a second business layer | Public class, the rest `internal` | 185 |
| Flyweight | Memory use of many equal objects | External state must be passed in | Rarely needed. Cache of immutable values | 195 |
| Proxy | Access to an object: remote, lazy, protected | Remote calls look like local ones | `by lazy`, `by` delegation, generated clients | 207 |

**Behavioral** (GoF ch. 5)

| Pattern | Lets you vary | Main cost | In Kotlin | Page |
|---|---|---|---|---|
| Chain of Responsibility | Who handles a request | A request can remain unhandled | List of handlers, first result wins, see [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) | 223 |
| Command | When and how a request runs | One type per action | Function. Data class if it is stored, logged or undone | 233 |
| Interpreter | Sentences of a small language | Unmanageable for larger grammars | Sealed expression type with `when`. Parser library beyond that | 243 |
| Iterator | How elements are traversed | Changes during traversal | `Iterable`, `Sequence`, `Flow` | 257 |
| Mediator | How a group of objects cooperates | The mediator itself becomes the monolith | Use case or coordinator class | 273 |
| Memento | Saving and restoring state | Memory for large states | Keep the earlier immutable object | 283 |
| Observer | Who reacts to a change | Unexpected cascades, order unclear | `StateFlow` for state, `SharedFlow` for events | 293 |
| State | Behavior per state | Many types, transitions spread out | Sealed type, transitions as functions, see [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) | 305 |
| Strategy | The algorithm | The client must know the differences | Function type, see [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) | 315 |
| Template Method | Steps within a fixed algorithm | Bound to inheritance | Function with function parameters, see [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) | 325 |
| Visitor | Operations on a stable set of types | A new type changes every visitor | Sealed type with exhaustive `when` | 331 |

**Easily confused**

| Pair | Difference | Read |
|---|---|---|
| Adapter / Facade | Adapter fits an existing interface, Facade defines a new simpler one | GoF ch. 4, Discussion |
| Adapter / Bridge | Adapter repairs afterwards, Bridge separates from the start | GoF ch. 4, Discussion |
| Decorator / Proxy | Decorator adds behavior and can be stacked, Proxy controls access | GoF ch. 4, Discussion |
| Decorator / Strategy | Decorator changes the outside, Strategy the inside | GoF p. 175, Implementation |
| Strategy / State | Client chooses a strategy. States replace each other | GoF p. 305, 315 |
| Strategy / Template Method | Composition for the whole algorithm, inheritance for single steps | GoF p. 325, Related Patterns |
| Mediator / Observer | Mediator centralizes communication, Observer distributes it. The first is easier to follow, the second easier to reuse | GoF ch. 5, Discussion |

**Choosing by cause of change** (GoF 1.6, from p. 24)

| The design suffers because | Consider |
|---|---|
| Code names concrete classes when creating objects | Abstract Factory, Factory Method, Prototype |
| A request is hard-wired to one operation | Command, Chain of Responsibility |
| An algorithm changes often | Strategy, Template Method, Builder, Iterator, Visitor |
| Every extension needs another subclass | Decorator, Strategy, Composite, Bridge, Observer |
| A class cannot be changed | Adapter, Decorator, Visitor |
| Everything depends on everything | Facade, Mediator, Observer, Abstract Factory, Bridge |

**Remember**
- Apply a pattern only if its flexibility is really needed. The book says so itself (1.8).
- "Consequences" is the most useful part of each chapter, more than the class diagram.
- Many patterns result from refactoring. Introduce them when the second or third case appears (GoF 6.1).

**Read:** GoF ch. 1 (1.6-1.8) | Discussion sections at the end of ch. 3, 4 and 5 | individual patterns as needed

## 6.3 POSA overview

| Volume | Focus | Key patterns | Read |
|---|---|---|---|
| POSA1 | System structure | Layers, Pipes and Filters, Blackboard, Broker, MVC, Microkernel, Reflection | ch. 2 |
| POSA1 | Component design | Publisher-Subscriber, Command Processor, Proxy, Forwarder-Receiver | ch. 3 |
| POSA2 | Service access and configuration | Wrapper Facade, Interceptor, Component Configurator, Extension Interface | ch. 2 |
| POSA2 | Event handling | Reactor, Proactor, Acceptor-Connector, Asynchronous Completion Token | ch. 3 |
| POSA2 | Synchronization | Scoped Locking, Strategized Locking, Thread-Safe Interface, Double-Checked Locking Optimization | ch. 4 |
| POSA2 | Concurrency | Active Object, Monitor Object, Half-Sync/Half-Async, Leader/Followers | ch. 5 |
| POSA3 | Resource management | Lazy and Eager Acquisition, Pooling, Caching, Leasing, Evictor | ch. 2-4 |
| POSA4 | Distributed systems | Pattern language connecting the other volumes | see [6.5](#65-finding-a-pattern-by-problem-posa4) |
| POSA5 | Theory of patterns | Complements, compounds, sequences, pattern languages | see [6.6](#66-how-patterns-relate-posa5) |

## 6.4 POSA patterns worth knowing well

The architecture patterns (POSA1) and the resource patterns (POSA3), with drawbacks, code and today's form, are in [21](21-architecture-and-resource-patterns.md).

The patterns on concurrency and synchronization, with their drawbacks and today's form, are in [19.3](19-threads-and-coroutines.md#193-the-posa-patterns-today).

- **Layers:** each layer uses only the one below. Clear structure, but changes may ripple through all layers.
- **Pipes and Filters:** independent steps connected by data streams. Easy to recombine, weak for shared state.
- **Broker:** decouples clients from the location of services. Foundation of RPC and middleware.
- **Microkernel:** minimal stable core plus extensions.
- **Reactor:** one loop waits for events and dispatches them to handlers. Never block inside a handler. Foundation of Netty and similar servers.
- **Proactor:** like Reactor, but the operation runs asynchronously and completion is signaled.
- **Active Object:** separates calling a method from executing it. Related to actors.
- **Half-Sync/Half-Async:** asynchronous I/O layer, simple synchronous processing, a queue in between.

## 6.5 Finding a pattern by problem (POSA4)

| Problem | Read |
|---|---|
| Overall structure of a system | POSA4 ch. 9 |
| Remote communication and messaging | POSA4 ch. 10 |
| Event handling | POSA4 ch. 11 |
| Designing interfaces | POSA4 ch. 12 |
| Splitting components | POSA4 ch. 13 |
| Concurrency and synchronization | POSA4 ch. 15-16, see [19.3](19-threads-and-coroutines.md#193-the-posa-patterns-today) |
| Adaptation and extension | POSA4 ch. 18 |
| Resource management | POSA4 ch. 20, see [21.6](21-architecture-and-resource-patterns.md#216-choosing-a-resource-pattern) |
| Database access | POSA4 ch. 21 |

A worked example (warehouse management) runs through POSA4 ch. 4-7.

## 6.6 How patterns relate (POSA5)

**Gist:** Patterns rarely stand alone. Their value comes from the way they compete, complete and follow each other.

| Concept | Meaning | Read |
|---|---|---|
| Complement | Patterns that compete for the same problem, complete each other or are used in combination | POSA5 ch. 5 |
| Compound | A recurring arrangement of patterns that is treated as one pattern | POSA5 ch. 6 |
| Story and sequence | The order in which patterns are applied. Each one creates the context for the next | POSA5 ch. 7 |
| Collection | Ways to organize patterns: by level, domain, partition or intent | POSA5 ch. 8 |
| Pattern language | A connected network of patterns that guides the design of a whole kind of system | POSA5 ch. 9-10 |

**Remember**
- A pattern has no single correct implementation. It is adapted to its context every time (POSA5 ch. 2).
- Applying patterns as isolated islands leads to bloated designs. Interwoven patterns share roles (POSA5 ch. 4).
- Apply a language step by step, one pattern at a time, with refactoring along the way (POSA5 ch. 11).

**Read:** POSA5 ch. 4-7 for practical use | POSA5 ch. 3, 12 only for writing your own patterns | POSA5 ch. 13 (pattern vs. pattern language)

## 6.7 Patterns beyond GoF

**Gist:** GoF covers object structure inside one process. Domain rules, failures, remote calls and concurrency need other patterns. In business applications these often matter more.

| Pattern | Solves | Main cost | Where |
|---|---|---|---|
| Value Object | Invalid or mixed-up values | More types | [2.7](02-domain-modeling.md#27-making-illegal-states-unrepresentable), [17.1](17-kotlin-solutions.md#171-money-type) |
| Type State | Calling an operation in the wrong state | Mapping when loading from storage | [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form) |
| Result type | Expected failures hidden in exceptions | Callers must handle every case | [13.1](13-errors-stability-security.md#131-error-handling) |
| Specification | Business rules that are combined and reused | Overkill for a single rule | PoEAA and DDD vocabulary, in Kotlin a predicate function |
| Repository | Domain depends on storage details | Another layer to map | [2.6](02-domain-modeling.md#26-tactical-patterns) |
| Ports and Adapters | Domain depends on technology | More interfaces | [5.3](05-architecture.md#53-dependency-rule-clean-hexagonal-onion) |
| Constructor Injection, Composition Root | Hidden dependencies, Singleton | Wiring in one place grows | [4.3](04-solid-ioc-di.md#43-di-patterns) |
| Retry, Timeout, Circuit Breaker, Bulkhead | Failures of other systems spread | Needs idempotency and tuning | [13.2](13-errors-stability-security.md#132-stability-in-production), [17.9](17-kotlin-solutions.md#179-retry-with-a-limit) |
| Outbox, Idempotent Receiver, Saga | Lost or duplicated effects between systems | Additional tables, eventual consistency | [8.4](08-integration-and-messaging.md#84-outbox-saga-process-manager), [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once) |
| Pipeline, Fan-Out, Fan-In | One worker is too slow for a stream of items | Order is lost, buffers need limits | [17.23](17-kotlin-solutions.md#1723-pipeline-fan-out-and-fan-in) |
| Racing | One slow source determines the answer time | Multiplies the load. Only for reading | [17.24](17-kotlin-solutions.md#1724-first-answer-wins) |
| Barrier | Continue only when several results are there | Waits for the slowest | `awaitAll` in a `coroutineScope`, [17.22](17-kotlin-solutions.md#1722-failures-with-async) |
| Pool, Cache, Lease | Expensive or limited resources, users that vanish | Limits, waiting time and age must be decided | [21.6](21-architecture-and-resource-patterns.md#216-choosing-a-resource-pattern) |
| Structured concurrency | Leaked tasks, lost errors | Every task needs an owner | [10.4](10-concurrency.md#104-coroutines-and-structured-concurrency) |

## 6.8 Patterns and coroutines

**Gist:** Coroutines improve patterns that are about waiting, events or parallel work. They add nothing to patterns that only calculate or structure objects.

```mermaid
flowchart TB
    q0(["Pattern to implement"]):::start --> q1{"Does a step wait<br/>or arrive later?"}:::decision
    q1 -- no --> plain["Plain Kotlin:<br/>function, sealed type, by"]:::step
    q1 -- yes --> q2{"Several values<br/>over time?"}:::decision
    q2 -- no --> susp["suspend function,<br/>time limit, retry"]:::step
    q2 -- yes --> q3{"Does only the<br/>latest value count?"}:::decision
    q3 -- yes --> state["StateFlow"]:::step
    q3 -- no --> q4{"May values be lost<br/>on a crash?"}:::decision
    q4 -- yes --> chan["Channel or SharedFlow"]:::step
    q4 -- no --> table["Table or outbox"]:::step

    classDef start fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef step fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef decision fill:#fef9c3,stroke:#ca8a04,color:#713f12
```

| Pattern | With coroutines | Verdict |
|---|---|---|
| Observer | `StateFlow` for the current state, `SharedFlow` for events | Better in most cases, see [17.21](17-kotlin-solutions.md#1721-patterns-with-coroutines) |
| Iterator | `Flow` if elements arrive over time, `Sequence` if they are calculated | Better for asynchronous sources |
| Decorator, Proxy | Suspending interface with time limit, retry or parallel limit around it | Better for remote calls |
| Chain of Responsibility, Pipes and Filters | `Flow` operators, or channels between stages | Better for streams. A list is enough for a single request |
| Command | Command sent through a `Channel` to one coroutine that owns the state | Useful for ordered processing. For a simple lock, `Mutex` is shorter |
| Active Object, Half-Sync/Half-Async (POSA2) | Coroutine with a channel, `withContext` for blocking calls | Better, most of the machinery disappears |
| Template Method, Strategy | Function parameter with `suspend` | Only if a step really waits |
| State | Sealed type stays as it is, `StateFlow` publishes the change | Combination |
| Composite, Visitor, Builder, Value Object | - | No benefit |

**Remember**
- `suspend` spreads to all callers. Keep calculations and domain rules free of it, use it at the edges.
- A coroutine does not make a wrong design right. Shared state still needs protection, see [17.5](17-kotlin-solutions.md#175-check-and-update-across-a-suspension).
- For a few blocking tasks, plain threads or virtual threads can be simpler, see [19.2](19-threads-and-coroutines.md#192-choosing).

**Read:** KtCoroutines, chapters on `SharedFlow`, `StateFlow` and channels | POSA2 ch. 5 for the classic forms

## 6.9 GoF patterns and concurrency

**Gist:** GoF leaves concurrency out. Every pattern that holds state or registers objects needs a rule for it. Patterns that only structure immutable objects are safe without further effort.

| Pattern | Risk with several threads | Rule |
|---|---|---|
| Singleton | Double creation, unprotected content, deadlock during initialization | [17.20](17-kotlin-solutions.md#1720-singleton-and-double-checked-locking) |
| Abstract Factory, Factory Method | Harmless without state. A caching factory creates twice | `computeIfAbsent`, or [17.6](17-kotlin-solutions.md#176-load-a-value-only-once) |
| Builder | Mutable while building | One builder per thread, share only the result |
| Prototype | Copying while another thread changes the original | Immutable prototype |
| Adapter, Facade, Bridge | Only as safe as the wrapped object. Two safe calls in a row are not one safe step | Offer the combined operation as one method |
| Composite | Changing the tree while it is traversed | Immutable tree, replace it as a whole |
| Decorator | Own state such as counters or caches. Order of lock and time limit matters | Keep decorators stateless, or protect their state |
| Flyweight | Shared by design | Shared part strictly immutable, creation with `computeIfAbsent` |
| Proxy | Lazy creation is the same problem as Singleton | `by lazy` |
| Chain of Responsibility | Changing the chain while it runs | Immutable list |
| Command | Order and double execution in a queue | One consumer per key, idempotent commands, [17.12](17-kotlin-solutions.md#1712-effects-that-must-happen-exactly-once) |
| Interpreter, Visitor | Results collected in a shared visitor | Return results instead of collecting them |
| Iterator | `ConcurrentModificationException` or inconsistent view | Iterate over an immutable copy |
| Mediator | All calls meet here: bottleneck, or lock with callbacks | Queue with one owner of the state |
| Memento | Snapshot taken in the middle of a change | Immutable state, one atomic reference |
| Observer | Callback while a lock is held leads to deadlock. Registration during notification | Notify outside the lock, `CopyOnWriteArrayList`, or `StateFlow`, [17.21](17-kotlin-solutions.md#1721-patterns-with-coroutines) |
| State | Two transitions at the same time | `compareAndSet` on an immutable state, or a condition in the SQL update, [17.5](17-kotlin-solutions.md#175-check-and-update-across-a-suspension) |
| Strategy | Strategy with fields shared by all callers | Strategies without state |
| Template Method | Hook called while the base class holds a lock | No foreign code inside a lock |

**Remember**
- Three rules cover most rows: immutable data, no foreign code inside a lock, one owner for changing state.

**Read:** JCIP ch. 2-5, 10 | POSA2 ch. 4-5 | rules for locks in [19.5](19-threads-and-coroutines.md#195-rules-for-locks-and-mutex)

---

[Project](../README.md) | [Overview](README.md)
