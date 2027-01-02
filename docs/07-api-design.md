# 7. API design

[Project](../README.md) | [Overview](README.md)

## 7.1 Good interfaces in general

**Gist:** Easy to use correctly, hard to use incorrectly. The common case must be simple.

**Remember**
- Slightly more general interfaces are often simpler than special-purpose ones.
- Design it twice. The second draft shows the weaknesses of the first.
- Everything public becomes a promise.

**Read:** APoSD ch. 6, 11 | EffKotlin ch. 4 (Items 26-31) | Refactoring ch. 11

## 7.2 Remote APIs

**Gist:** A remote call is not a local call. Latency, partial failure and versioning shape the design.

**Remember**
- Decide on the role of an endpoint: processing or information holder.
- Balance message size against number of calls.
- Do not expose the internal domain model. Use a published language.

How callers are recognized and what happens when a request arrives twice: [25. Secure and reliable APIs](25-secure-and-reliable-apis.md).

**Read:** API ch. 3, 5-7 | ApiPatterns ch. 4-7

## 7.3 Evolution and compatibility

**Gist:** Providers and clients change at different times. Old and new versions must coexist.

**Remember**
- Adding optional fields is usually safe. Removing, renaming or changing meaning is not.
- Define how long old versions live before publishing the first one.
- A changed meaning with an unchanged format is the most dangerous change.

What counts as a breaking change depends on the clients, see [25.7](25-secure-and-reliable-apis.md#257-changing-an-api).

**Read:** API ch. 8 | ApiPatterns ch. 24 | DDIA ch. 5 | ReleaseIt ch. 14

## 7.4 Contracts

**Gist:** Strict contracts give certainty but couple tightly. Loose contracts decouple but need additional checks, for example consumer-driven contract tests.

**Read:** HardParts ch. 13 | API ch. 9 | MApiArch ch. 2

---

[Project](../README.md) | [Overview](README.md)
