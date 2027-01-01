# 2. Semantics and domain modeling (DDD)

[Project](../README.md) | [Overview](README.md)

## 2.1 Meaning of data

**Gist:** What counts as one thing? When are two things the same? What does a name refer to? These questions have no technical answer. They depend on purpose and must be decided.

**Remember**
- Identity, name and representation are three different things.
- The line between entity, attribute and relationship is a modeling choice, not a fact.

**Read:** DataReality ch. 1, 3, 5-6 | SemWeb ch. 2 (formal semantics)

## 2.2 Ubiquitous language

**Gist:** Experts and developers use the same terms in conversation, documents and code. If the code needs a translation, the model is wrong or incomplete.

**Read:** LDDD ch. 2 | DDD ch. 2

## 2.3 Subdomains

**Gist:** Core subdomains give a competitive advantage, supporting ones are necessary, generic ones are solved problems. This decides where to invest, buy or keep it simple.

**Read:** LDDD ch. 1 | DDD ch. 15

## 2.4 Bounded context

**Gist:** A model is only valid inside a boundary. Where a term changes its meaning, a new context begins.

**Example:** `Account` means something different in bookkeeping, in payments and in login. Three clear models beat one contradictory model.

**Remember**
- Subdomains are discovered, bounded contexts are designed.
- A bounded context is not automatically a microservice.

**Read:** LDDD ch. 3, 10 | DDD ch. 14

## 2.5 Context mapping

**Gist:** Describes how contexts relate: partnership, shared kernel, customer-supplier, conformist, anticorruption layer, open-host service, separate ways.

**Remember:** The anticorruption layer protects your own model from a foreign one. Use it for legacy and third-party systems.

**Read:** LDDD ch. 4 | DDD ch. 14 | EffKotlin ch. 4 (Item 28, wrapping external APIs)

## 2.6 Tactical patterns

**Gist**
- **Value object:** defined by its values, immutable
- **Entity:** has an identity and a life cycle
- **Aggregate:** consistency boundary, changed in one transaction
- **Domain event:** something relevant that has happened

**Remember**
- Keep aggregates small and reference other aggregates by ID.
- For simple logic, a transaction script or active record is enough.

**Read:** LDDD ch. 5-6 | DDD ch. 5-6

## 2.7 Making illegal states unrepresentable

**Gist:** Use the type system so that invalid data cannot be created. Validate once at the boundary, then trust the type.

**Example:** A validated `Iban` type instead of `String`. In Kotlin: value classes with a factory, sealed hierarchies for alternatives.

**Read:** DMMF ch. 5-6 | SecDesign ch. 5 | EffKotlin ch. 6 (Item 39, sealed types), ch. 7 (Item 52, value classes)

**Kotlin solution:** see [17.1](17-kotlin-solutions.md#171-money-type) (money type), 17.13 (partial updates)

## 2.8 Workflows as pipelines

**Gist:** Model a business process as a chain of functions. Each step turns one typed state into the next, for example `UnvalidatedOrder -> ValidatedOrder -> PricedOrder`.

**Read:** DMMF ch. 7, 9

## 2.9 Event sourcing and CQRS

**Gist:** Event sourcing stores what happened instead of the current state. CQRS separates the write model from read models.

**Remember:** Useful for audit trails and complex histories, costly otherwise. CQRS works without event sourcing.

**Read:** LDDD ch. 7-8

**See:** questions before the start in [23.9](23-workflows-and-events.md#239-event-sourcing-questions-before-the-start)

## 2.10 Discovering the domain

**Gist:** EventStorming explores a process as a sequence of events on a wall, together with domain experts. It exposes gaps, terms and candidate boundaries.

**Read:** LDDD ch. 12 | DDTrans ch. 4, 10

---

[Project](../README.md) | [Overview](README.md)
