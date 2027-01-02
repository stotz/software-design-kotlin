# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/2.0.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Gradle multiproject with the modules `domain`, `patterns-gof` and `di`
- Overview of software design topics with book references, solutions in Kotlin and book profiles
- Specification of the pilot with GoF patterns and dependency injection
- Mermaid diagrams for architecture, outbox, choice of coroutines, state transitions, decorator, singleton and modules
- Value objects `Money` and `PaymentId` in `domain`
- Strategy, Decorator, State, Observer and Singleton in `patterns-gof`, in classic, Kotlin and coroutine form
- Payment service with constructor injection and composition root in `di`
- Architecture description with decisions
- Threads, virtual threads and coroutines compared, with the POSA patterns, rules for locks, and deadlocks in one process and between services
- Specification of the module `concurrency`, and of its second step with parallel work and a bounded pool
- Module `concurrency`: protected account in three forms, transfer with fixed lock order, parallel limit, time limit for blocking calls, and two services that block each other
- `Money.minus`
- Profiles of POSA2 and POSA4 for the chapters on concurrency
- Workflows and events between services: saga that survives a crash, publishing without losing events, order per key, content of events, and a cache that keeps no old values
- Security and recovery: small permissions, four eyes, emergency access, audit log, supply chain and the limit of a rollback
- Profiles of *Software Architecture Patterns, Antipatterns, and Pitfalls* and *Building Secure and Reliable Systems*
- Secure and reliable APIs for public, partner, app, browser and internal use: repeated requests, versions, long operations, lists, tokens, OAuth 2 as of RFC 9700, signed links, foreign addresses, webhooks and limits
- Profiles of *API Security in Action*, *API Design Patterns* and *Think Distributed Systems*
- Third step of `concurrency` with its specification: retry with a limit, loading a value only once, a cache that keeps no old values, and a callback interface as `Flow`
- Module `integration` with its specification: outbox with order per key, receiver that skips duplicates, and requests that are executed only once. Tested with H2
- Rollback unless committed, compared in C++ and Kotlin, with the rules for auto-commit
- Specification of the second step of `integration`: stored saga and versions (draft)
- Kinds of tests, test doubles, golden master, properties, and how to test a singleton and other patterns
- Kotlin instead of Lombok
- Mutation tests with PIT in `domain` (`./gradlew :domain:pitest`), with an explanation of the output, and a list of the faults set by hand in `concurrency`
- Parallel work in `concurrency`: page with required and optional part, processing with several workers, first answer wins, and a bounded pool that can be closed
- Architecture patterns of POSA1 and resource patterns of POSA3 with drawbacks, tested code and a checklist
- Profiles of POSA1 and POSA3
- Ten review exercises with solutions
- Solutions for failures with `async`, pipeline with fan-out and fan-in, first answer wins, and events that must arrive
- Profile of *Kotlin Design Patterns and Best Practices*
- Dependencies `kotlinx-coroutines-core` and `kotlinx-coroutines-test` 1.11.0, only in `patterns-gof` and `concurrency`

### Changed

- The cache in 23.8 stores running loads instead of counting removals. A change of one key no longer prevents storing another
- Examples stay in the payment domain, but rules and trade-offs cover other environments as well
- The Gradle distribution is checked against its SHA-256 when it is downloaded

### Fixed

- `transfer` and `DailyLimit.reserve` reject amounts that are not positive. A negative transfer moved money backwards without checking the balance
- `mapParallel`, `loadPage` and `firstSuccess`: a time limit inside the work is reported as `WorkCancelled`. `mapParallel` left out the item without a message. The same in the examples for bounded processing, retry and order per key
- `OwnedAccount`: callers that give up no longer leave a reply attached to the owner
- Examples in the documentation: missing checks of arguments, cancellation that ended callers silently, time limits that ended the retries, a callback flow that blocked its own collector, external processes that waited for input, left children behind or hid their output, and XML with forbidden characters

### Removed

- Generated `Greeter` examples
