# 16. Kotlin in practice

[Project](../README.md) | [Overview](README.md)

EffKotlin has numbered chapters and items. The other Kotlin volumes do not number their chapters, so title and printed page are given.

## 16.1 Idiomatic Kotlin

**Gist:** Use null safety, immutability and scope functions deliberately. Readability wins over brevity.

**Remember**
- Expected failure: return `null` if the reason is obvious, otherwise a result type. Programming error: fail fast with `require` or `check`.
- Do not use `assert` for this. On the JVM it does nothing unless assertions are enabled.
- `apply` and `with` change the receiver. With nested receivers a name can silently resolve to the outer object, `also` avoids that.

**Read:** EffKotlin ch. 1 (Items 1, 5, 7), ch. 2 (Item 14, receivers) | KtFunctional "Scope functions" p. 198

## 16.2 Language features that replace patterns

| Need | Kotlin feature | Read |
|---|---|---|
| Closed set of alternatives, State, Visitor | Sealed types with exhaustive `when` | EffKotlin ch. 6 (Items 39-41), KtEssentials "Sealed classes and interfaces" p. 184 |
| Domain primitive | Value class | EffKotlin ch. 7 (Item 52) |
| Decorator | Interface delegation with `by` | KtAdvanced "Interface delegation" p. 37 |
| Strategy, Command | Function types | EffKotlin ch. 6 (Item 38), KtFunctional "Function types" p. 14 |
| Factory Method | Factory functions | EffKotlin ch. 5 (Item 32) |
| Partial update that can also set `null` | Generic sealed type with `Keep` and `ChangeTo(value)` instead of nullable fields | KtAdvanced "Generic variance modifiers" p. 22-23 |
| Builder | Named and default arguments, DSL | EffKotlin ch. 5 (Items 33-34), KtFunctional "Type Safe DSL Builders" p. 169 |

**Remember**
- An `else` branch on a sealed type gives up the compiler check for new subtypes.
- In a public API, a new sealed subtype is a breaking change for every client with an exhaustive `when`.
- A `typealias` is only another name and gives no type safety. Use a value class.
- Value classes are boxed when used through an interface, as a generic type argument such as `List<AccountId>`, or as nullable type around a primitive.
- `by` delegates only interface members. Inside the delegate, `this` is still the delegate, so its internal calls bypass your overrides.
- A DSL costs learning effort and is harder to debug. Try named arguments first.
- `lazy` locks by default. Use `NONE` only if a single thread initializes the value (KtAdvanced p. 70-71).
- The compiler trusts a `contract` without checking it. A wrong one leads to a `ClassCastException` elsewhere (tested).

**Kotlin solution:** see [17.13](17-kotlin-solutions.md#1713-partial-updates), [17.17](17-kotlin-solutions.md#1717-change-listeners-and-contracts), [17.19](17-kotlin-solutions.md#1719-gof-patterns-in-short-form)

## 16.3 Equality and data classes

**Gist:** `equals`, `hashCode` and `compareTo` are contracts. Breaking them causes errors far away, typically in sets and maps.

**Remember**
- A private constructor does not protect a `data class` by itself: the generated `copy` can remain public and bypass the factory. Annotate the class with `@ConsistentCopyVisibility`, or validate in `init`.
- Positional destructuring breaks silently when properties of the same type are reordered.
- `BigDecimal` compares the scale in `equals`: `1.0` and `1.00` are different, and so are two data classes that contain them. Normalize the scale in the money type.
- Keep `compareTo` consistent with `equals`. A sorted set drops elements that its comparator considers equal, for example two entries with the same date.

**Read:** EffKotlin ch. 6 (Item 37, data classes and `copy`; Items 42-44, contracts)

**Kotlin solution:** see [17.1](17-kotlin-solutions.md#171-money-type), [17.3](17-kotlin-solutions.md#173-ordering-that-matches-equality)

## 16.4 Collections and sequences

**Gist:** Collection functions create a new collection per step, sequences process element by element and only on demand.

**Remember:** Sequences pay off for large collections with several steps. They are not a general replacement. Measure before optimizing.

**Pitfall:** `removeFirst()` and `removeLast()` on a `MutableList`, compiled against JDK 21 or newer, fail on older runtimes with `NoSuchMethodError`. Compile with `-Xjdk-release`.

**Read:** KtFunctional "Collection processing" p. 73, "Sequences" p. 153 | EffKotlin ch. 8 (Item 54, Item 60 for the JDK 21 pitfall)

## 16.5 Context parameters

**Gist:** Pass a context, such as a logger or a DSL builder, implicitly but type-safe. Stable since Kotlin 2.4.

**Remember**
- Good for DSLs and true context. Repositories and services are not context: use constructor injection (see [4.3](04-solid-ioc-di.md#43-di-patterns)).
- If callers must wrap calls in `with` or `context` all the time, a normal argument is better.
- The books differ here: EffKotlin p. 107 passes a database as context, KtFunctional p. 227 advises against this for repositories. This overview follows KtFunctional.

**Read:** KtFunctional "Context parameters" p. 219, concerns p. 226

## 16.6 Libraries and Java interoperability

**Gist:** Kotlin APIs used from Java need attention: nullability, default arguments, static members, checked exceptions.

**Remember**
- Give values from Java an explicit Kotlin type at the boundary, otherwise nullability stays unchecked.
- Functions with value classes in the signature get mangled names and cannot be called normally from Java.
- A read-only Kotlin `List` is an ordinary `java.util.List` for Java code. Read-only is not a guarantee there.
- Declare checked exceptions for Java callers with `@Throws`.
- Annotations on constructor properties: up to Kotlin 2.3 only the parameter is annotated, since 2.4 also the property, or the field if the annotation does not support properties. This concerns Bean Validation and JPA. With an explicit `@field:` the result does not depend on the version (tested with 2.2 and 2.5).
- `@JvmOverloads` helps Java callers. It does not keep Kotlin clients binary compatible.
- Binary compatibility: a new parameter with a default value breaks clients that are not recompiled. The same applies to a new property in a public `data class`.
- For libraries, enable explicit API mode and check the public API in the build.

**Read:** KtAdvanced "Java interoperability" p. 103 (annotation targets p. 113-117), "Generic variance modifiers" p. 9 | EffKotlin ch. 1 (Item 3, platform types), ch. 2 (Item 13, explicit API mode), ch. 4 (Item 27, API stability) | [Kotlin library guidelines](https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html) (binary compatibility, not covered by EffKotlin)

**Kotlin solution:** see [17.14](17-kotlin-solutions.md#1714-extending-a-public-function), [17.15](17-kotlin-solutions.md#1715-annotations-and-nullability-at-the-java-boundary)

## 16.7 Metaprogramming and static analysis

**Gist:** Reflection works at runtime, KSP generates code at build time, compiler plugins change the compilation itself. Detekt rules enforce conventions in the build.

**Remember**
- Choose the weakest tool that solves the problem.
- For new processors, KSP is preferable to Java annotation processing: it understands Kotlin and avoids the stub generation of kapt.
- A KSP processor must declare every source file its output depends on, otherwise incremental builds use stale code (p. 265-270).
- The compiler plugin API is experimental and can break with every Kotlin version. Use existing plugins, avoid writing your own.
- Introduce detekt in existing code with a baseline: old findings are recorded, new ones fail the build (p. 302).
- Since Kotlin 2.5 the compiler warns about unused return values, for example of `map`. It does not warn for `BigDecimal.add`, but it does for the operator `+` (tested). See [17.2](17-kotlin-solutions.md#172-do-not-lose-results).

**Read:** KtAdvanced "Reflection" p. 189, "Kotlin Symbol Processing" p. 253, "Kotlin Compiler Plugins" p. 277, "Static Code Analysers" p. 290

**Kotlin solution:** see [17.2](17-kotlin-solutions.md#172-do-not-lose-results), [17.18](17-kotlin-solutions.md#1718-enforcing-the-rules-in-the-build)

## 16.8 Kotlin instead of Lombok

**Gist:** Lombok generates what Java is missing. Kotlin has most of it in the language, so Lombok is not needed in Kotlin code.

| Lombok | Kotlin |
|---|---|
| `@Getter`, `@Setter` | Properties |
| `@Data`, `@Value` | `data class` with `val` |
| `@Builder` | Named arguments and default values |
| `@With` | `copy` |
| `@NonNull` | Type without `?` |
| `@SneakyThrows` | Not necessary, there are no checked exceptions |
| `@Synchronized` | `@Synchronized` of Kotlin, `synchronized`, or `Mutex`, see [19.5](19-threads-and-coroutines.md#195-rules-for-locks-and-mutex) |
| `@Slf4j` | One line for the logger |

**What is wrong with Lombok?** Not that code is generated. A `data class` generates `equals`, `hashCode` and `copy` as well. The difference is who does it:

| | Kotlin | Lombok |
|---|---|---|
| Defined in | The language. Compiler, IDE and debugger know the rules | An add-on that changes the syntax tree of the Java compiler. The standard for annotation processors allows only new files |
| New JDK | No effect | Can stop compiling until Lombok is updated |
| Debugging | Generated functions are few and known | What runs is not what you read |
| Other tools | No special treatment | Each IDE and each processor needs support for it |

**Remember**
- **Java and Kotlin in the same module:** if the Java classes use Lombok, Kotlin needs the Lombok compiler plugin to see the generated functions. Without it, use separate modules or convert the Java classes.
- In Java, records replace a large part of Lombok today.
- A `data class` has limits of its own: arrays are compared by reference (use a `List`), `copy` can bypass the factory ([16.3](#163-equality-and-data-classes)), and new properties break binary compatibility ([17.14](17-kotlin-solutions.md#1714-extending-a-public-function)).
- Neither `data class` nor `@Data` fits an entity of an object-relational mapper. `hashCode` changes when a field changes, and the entity is then no longer found in a `HashSet`.

**Read:** [Kotlin: Lombok compiler plugin](https://kotlinlang.org/docs/lombok.html)

---

[Project](../README.md) | [Overview](README.md)
