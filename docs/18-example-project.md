# 18. Example project

[Project](../README.md) | [Overview](README.md)

The Gradle multiproject `software-design-kotlin` shows the topics of this document as tested Kotlin code. It is generated with [gradleInit](https://github.com/stotz/gradleInit).

## 18.1 Creating the project

**Requirements:** Python 3.8+, Git, `gradle` on the path (gradleInit uses it to create the wrapper), JDK 25.

```bash
# "gradleInit" stands for gradleInit.py on the path
gradleInit templates --update

# 1. Root project (creates the first commit)
gradleInit init software-design-kotlin \
    --template multiproject-root --group ch.typedef.design --latest
cd software-design-kotlin

# 2. Remote first, then correct the author of that commit
git remote add origin git@github.com:stotz/software-design-kotlin.git
git commit --amend --no-edit --reset-author
git log -1 --format='%an <%ae>'

# 3. Modules
for m in domain patterns-gof di; do
    gradleInit subproject "$m" --template kotlin-library --latest --config enable_sbom=false
done

# 4. Build
./gradlew build
```

In `patterns-gof` and `di`, add the dependency inside the `dependencies` block. `domain` itself must not have it, otherwise the build fails with a circular dependency:

```kotlin
dependencies {
    api(project(":domain")) // api, because Money appears in public functions
}
```

- `--latest` sets the update policy `@*` in the version catalog. Later updates: `gradleInit versions --check` and `versions --update`.
- `enable_sbom=false`: example code is not shipped, so it needs no software bill of materials.
- Each module gets its own package, for example `ch.typedef.design.patterns.gof`.
- The generated `Greeter` and `GreeterTest` only prove that the build works. They were removed with the first real example.

**Why step 2:** gradleInit commits before a remote exists. An identity that Git selects by remote URL is not active at that moment, so the commit can carry the wrong author. Do this before step 3, because gradleInit stages the files of new modules and the amend would include them.

**Pitfalls**
- gradleInit prefers a local directory with the name of the template over the official repository. Check the line `Template path` in the output.
- Create the GitHub repository with SHA-1, without README and license. `git init` uses SHA-1 by default, and the two formats cannot be mixed.

**Status:** The project was created this way with gradleInit 1.14.0. The build passes with Gradle 9.9.4, Kotlin 2.5.0 and JDK 25.

## 18.2 Modules

| Module | Topics | Section | Step |
|---|---|---|---|
| `domain` | Value objects such as `Money`. Later aggregates and partial updates | [2](02-domain-modeling.md), [17.1](17-kotlin-solutions.md#171-money-type), [17.13](17-kotlin-solutions.md#1713-partial-updates) | 1 |
| `patterns-gof` | GoF patterns: classic, Kotlin and, where useful, coroutine form | [6.2](06-patterns.md#62-gof-design-patterns), [6.8](06-patterns.md#68-patterns-and-coroutines), [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form), [17.21](17-kotlin-solutions.md#1721-patterns-with-coroutines) | 1 |
| `di` | Constructor injection, composition root, lifetimes | [4](04-solid-ioc-di.md) | 1 |
| `foundations` | Clean code, SOLID | [1](01-foundations.md), [4.1](04-solid-ioc-di.md#41-solid), [15](15-readable-code.md) | 2 |
| `patterns-posa` | Layers, pipes and filters, broker, reactor | [6](06-patterns.md) | 3 |
| `concurrency` | Solutions from section [17](17-kotlin-solutions.md), locks and deadlocks | [10](10-concurrency.md), [17](17-kotlin-solutions.md), [19](19-threads-and-coroutines.md) | 3 |
| `integration` | Outbox, idempotency. Later saga and versions | [8](08-integration-and-messaging.md), [17](17-kotlin-solutions.md) | 4 |
| `architecture-tests` | Layer rules | [3.5](03-boundaries-and-coupling.md#35-keeping-boundaries-intact), [17.18](17-kotlin-solutions.md#1718-enforcing-the-rules-in-the-build) | 4 |

```mermaid
flowchart LR
    gof["patterns-gof"]:::app --> domain["domain"]:::app
    di["di"]:::app --> domain
    concurrency["concurrency"]:::app --> domain
    integration["integration"]:::app --> domain

    classDef app fill:#dcfce7,stroke:#16a34a,color:#14532d
```

Green: exists. The arrow means "depends on". `foundations`, `patterns-posa` and `architecture-tests` are planned as well, their dependencies are not decided.

Create a module only when its first example is written.

**What exists**

| Module | Example | Forms |
|---|---|---|
| `domain` | `Money`, `PaymentId` | Kotlin |
| `patterns-gof` | Strategy: fee rules | Classic, Kotlin |
| `patterns-gof` | Decorator: limit check, logging, time limit | Classic, Kotlin, coroutines |
| `patterns-gof` | State: payment order | Classic, Kotlin |
| `patterns-gof` | Observer: order status | Classic, coroutines |
| `patterns-gof` | Singleton: holder and `object` | Classic, Kotlin |
| `di` | Payment service with composition root | Kotlin |
| `concurrency` | Account: without protection, `synchronized`, `Mutex`, one owner | Mistake, threads, coroutines |
| `concurrency` | Transfer between two accounts, daily limit | Mistake, threads, coroutines |
| `concurrency` | Parallel limit, time limit for blocking calls | Threads, coroutines |
| `concurrency` | Two services that block each other | Mistake, threads |
| `concurrency` | Page with required and optional part, parallel processing, first answer wins | Mistake, coroutines |
| `concurrency` | Bounded pool | Coroutines |
| `concurrency` | Retry with a limit | Mistake, coroutines |
| `concurrency` | Loading once, cache with expiry | Mistake, coroutines |
| `concurrency` | Payment messages: callback as `Flow` | Mistake, threads and coroutines |
| `integration` | Booking with outbox, publisher, receiver with duplicate check | Mistake, JDBC |
| `integration` | Request that is executed only once | JDBC |

Structure and decisions: [architecture](architecture.md). Requirements: [pilot](spec_patterns_pilot.md), [concurrency](spec_concurrency.md), [parallel work and bounded pool](spec_concurrency_parallel_work.md), [retry, loading once, cache and callbacks](spec_concurrency_loading_and_events.md), [outbox and repeated requests](spec_integration_outbox.md).

## 18.3 Rules for examples

- One small, invented payment domain for all modules, so that the examples fit together. Synthetic data only.
- Rules, tables and trade-offs are not limited to banking. They say where another environment needs a different answer, for example a public API, a mobile app or an internal service. Where a document, a link or an event explains something better than a payment, use that.
- Parts per pattern: problem, classic solution, Kotlin solution, and a coroutine solution only where it is better.
- Each pattern names advantages, disadvantages, the better alternative if there is one, and when the classic form is still the right choice.
- Each pattern states how it behaves with several threads, see [6.9](06-patterns.md#69-gof-patterns-and-concurrency).
- Solutions with the same behavior pass the same test. Where the behavior differs on purpose, a separate test shows the difference.
- After the tests pass, break the code on purpose, for example `>` to `>=`, and check that a test fails. This found several gaps that the coverage figure did not show. In `domain` PIT does this, see [11.8](11-testing-and-tdd.md#118-mutation-tests).
- Patterns beyond GoF ([6.7](06-patterns.md#67-patterns-beyond-gof)) belong in the module of their topic: `domain`, `di`, `concurrency` or `integration`.
- All documentation is in English, including specifications. This differs from the default of the AI workflow (German), so record it in `AI_PROJECT.md`.
- Diagrams are Mermaid in the Markdown, with the colors and rules of `doku-standard` in [ai-development-workflow](https://github.com/stotz/ai-development-workflow). A class is named after its role, and a role keeps its color.
- No code with gaps, in the documentation either: what is opened is closed, arguments are checked, shared fields are protected. If something is left out on purpose, the text says so.
- Only code of our own, no code from the books. The documentation names the book and chapter.
- Topics without useful code, such as bounded contexts or team structure, stay text.

---

[Project](../README.md) | [Overview](README.md)
