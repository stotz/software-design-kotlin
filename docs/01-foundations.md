# 1. Foundations

[Project](../README.md) | [Overview](README.md)

## 1.1 Complexity

**Gist:** Complexity is anything that makes a system hard to understand or change. It shows up as change amplification, cognitive load and unknown unknowns. Its causes are dependencies and obscurity.

**Remember**
- Complexity accumulates in small steps, so small decisions matter.
- Working code is not enough. Invest continuously in design.

**Read:** APoSD ch. 2-3 | Coupling ch. 2-3 | MMM ch. 16 (essential vs. accidental complexity)

## 1.2 Abstraction and deep modules

**Gist:** A good module hides a lot of functionality behind a small interface. A shallow module costs more to learn than it saves.

**Remember**
- Judge a module by interface size relative to the functionality behind it.
- Splitting is not automatically better. Many tiny classes can increase complexity.
- Pull complexity down into the module instead of pushing it to callers.

**Read:** APoSD ch. 4, 6-9 | SICP ch. 1-2

## 1.3 Information hiding

**Gist:** Each module encapsulates a design decision that is likely to change. If two modules must know the same decision, information has leaked.

**Remember**
- Private fields alone are not information hiding. Getters can leak the design just as well.
- Splitting code by execution order (temporal decomposition) is a frequent cause of leakage.

**Read:** APoSD ch. 5 | EffKotlin ch. 4

## 1.4 Conceptual integrity

**Gist:** A system should feel as if one mind designed it. Each concept has exactly one purpose, and each purpose is served by exactly one concept.

**Read:** Essence ch. 4-5, 9, 11 | MMM ch. 4

## 1.5 DRY and orthogonality

**Gist:** DRY is about knowledge, not text. Orthogonality means that a change in one place has no effect on unrelated places.

**Remember:** Two identical pieces of code that change for different reasons are not duplication. Merging them creates coupling.

**Read:** PragProg ch. 2 (Topics 9-10) | EffKotlin ch. 3

## 1.6 State and immutability

**Gist:** Mutable state makes behavior depend on history. Keep it small, local and explicit.

**Read:** EffKotlin ch. 1 (Items 1, 4) | SICP ch. 3 | SecDesign ch. 6-7

---

[Project](../README.md) | [Overview](README.md)
