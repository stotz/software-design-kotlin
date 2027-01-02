# software-design-kotlin

[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF.svg?logo=kotlin)](https://kotlinlang.org)
[![Gradle](https://img.shields.io/badge/Gradle-9.9.4-02303A.svg?logo=gradle)](https://gradle.org)
[![JDK](https://img.shields.io/badge/JDK-25-ED8B00.svg?logo=openjdk)](https://openjdk.org)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

> Software design topics as a compact overview with book references, and as tested Kotlin examples.

Start with the [documentation](docs/README.md). The project was generated with [gradleInit](https://github.com/stotz/gradleInit), see [example project](docs/18-example-project.md).

---

## 📋 Table of Contents

- [Prerequisites](#-prerequisites)
- [Build](#-build)
- [Test](#-test)
- [Project Structure](#-project-structure)
- [Adding Subprojects](#-adding-subprojects)
- [Convention Plugins](#-convention-plugins)
- [Documents](#documents)
- [Resources](#-resources)
- [Version](#-version)

---

## 🔧 Prerequisites

- JDK 25 or higher
- Gradle (wrapper included)

## 🏗️ Build

```shell
./gradlew clean build
```

Build with Git information in JAR manifest:

```shell
./gradlew clean build -PenableGitInfo=true
```

## 🧪 Test

```shell
./gradlew clean test --rerun-tasks
```

Verbose test output:

```shell
./gradlew clean test --rerun-tasks -PverboseTests=true
```

Mutation tests with PIT, only for the module `domain`:

```shell
./gradlew :domain:pitest
```

## 📁 Project Structure

```
software-design-kotlin/
  settings.gradle.kts      # Project settings
  build.gradle.kts         # Root build file (intentionally minimal)
  gradle.properties        # Shared Gradle properties
  gradle/
    libs.versions.toml     # Centralized version catalog (jdk, kotlin, ...)
  buildSrc/                # Convention plugins
    src/main/kotlin/
      java-common-conventions.gradle.kts
      kotlin-common-conventions.gradle.kts
  docs/                    # Topics, book index, specifications
  domain/                  # Value objects shared by the examples
  patterns-gof/            # Classic patterns and their Kotlin form
  di/                      # Dependency injection without a container
  concurrency/             # Locks, limits, deadlocks, parallel work, retry and cache
  integration/             # Outbox, duplicate messages and repeated requests
```

## ➕ Adding Subprojects

Use gradleInit to add subprojects:

```shell
gradleInit subproject concurrency --template kotlin-library --latest --config enable_sbom=false
```

Each subproject will:
- Be created in its own directory
- Use shared conventions from buildSrc
- Have dependencies merged into libs.versions.toml
- Be added to settings.gradle.kts

## 🔌 Convention Plugins

All subprojects should apply the common conventions:

```kotlin
plugins {
    id("kotlin-common-conventions")
}
```

---

## Documents

Entry point: [documentation overview](docs/README.md)

**Topics**

- [Foundations](docs/01-foundations.md)
- [Semantics and domain modeling (DDD)](docs/02-domain-modeling.md)
- [Boundaries and coupling](docs/03-boundaries-and-coupling.md)
- [Principles: SOLID, IoC, DI](docs/04-solid-ioc-di.md)
- [Architecture](docs/05-architecture.md)
- [Patterns: GoF and POSA](docs/06-patterns.md)
- [API design](docs/07-api-design.md)
- [Integration and messaging](docs/08-integration-and-messaging.md)
- [Data and distributed systems](docs/09-data-and-distributed-systems.md)
- [Concurrency](docs/10-concurrency.md)
- [Testing and TDD](docs/11-testing-and-tdd.md)
- [Refactoring and legacy code](docs/12-refactoring-and-legacy-code.md)
- [Errors, stability and security](docs/13-errors-stability-security.md)
- [Delivery and teams](docs/14-delivery-and-teams.md)
- [Readable code](docs/15-readable-code.md)
- [Kotlin in practice](docs/16-kotlin-in-practice.md)
- [Kotlin solutions](docs/17-kotlin-solutions.md)
- [Example project](docs/18-example-project.md)
- [Threads, virtual threads and coroutines](docs/19-threads-and-coroutines.md)
- [Review exercises](docs/20-review-exercises.md)
- [Architecture and resource patterns](docs/21-architecture-and-resource-patterns.md)
- [Kinds of tests and hard-to-test code](docs/22-kinds-of-tests.md)
- [Workflows and events between services](docs/23-workflows-and-events.md)
- [Security and recovery](docs/24-security-and-recovery.md)
- [Secure and reliable APIs](docs/25-secure-and-reliable-apis.md)

**Reference**

- [Quick lookup](docs/quick-lookup.md)
- [Book index](docs/book-index.md)
- [Book profiles](docs/book-profiles.md)

**Project**

- [Architecture](docs/architecture.md)
- [Specification: pilot](docs/spec_patterns_pilot.md)
- [Specification: module concurrency](docs/spec_concurrency.md)
- [Specification: parallel work and bounded pool](docs/spec_concurrency_parallel_work.md)
- [Specification: retry, loading once, cache and callbacks](docs/spec_concurrency_loading_and_events.md)
- [Specification: outbox, duplicate messages and repeated requests](docs/spec_integration_outbox.md)
- [Specification: stored saga and versions](docs/spec_integration_saga_and_versions.md) (draft)
- [Changelog](CHANGELOG.md)

---

## 📚 Resources

- [Kotlin Documentation](https://kotlinlang.org/docs/)
- [Gradle Documentation](https://docs.gradle.org/)
- [Gradle Multi-Project Builds](https://docs.gradle.org/current/userguide/multi_project_builds.html)
- [Convention Plugins](https://docs.gradle.org/current/userguide/sharing_build_logic_between_subprojects.html)
- [Version Catalogs](https://docs.gradle.org/current/userguide/platforms.html)

---

## 📄 Version

ch.typedef.design:software-design-kotlin:0.1.0

## Legacy toolchain (Java 8 / 11)

The project toolchain is `jdk` in `gradle/libs.versions.toml`; the JDK that runs Gradle
is independent (`gradle/gradle-daemon-jvm.properties`, default 25). For a legacy module:

```toml
jdk = "8"
# JUnit 6 requires Java 17: pin the last Java-8 line (platform is versioned 1.x there)
junit = "5.13.4"
```
```toml
junit-platform-launcher = { module = "org.junit.platform:junit-platform-launcher", version = "1.13.4" }
```

Make the JDK discoverable in `gradle.properties`
(`org.gradle.java.installations.fromEnv=JAVA_HOME_8_X64`) and set that variable on each
machine; CI platforms set `JAVA_HOME_<major>_X64` automatically. Verify with
`./gradlew -q javaToolchains`. The pin falls away when the toolchain moves to 17+.
