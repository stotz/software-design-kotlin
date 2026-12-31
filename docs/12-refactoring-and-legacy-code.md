# 12. Refactoring and legacy code

[Project](../README.md) | [Overview](README.md)

## 12.1 Refactoring

**Gist:** Change the structure without changing behavior, in small steps, with tests as a safety net.

**Remember:** Separate refactoring commits from behavior changes.

**Read:** Refactoring ch. 1-2, 4 | Refactoring ch. 6-12 (catalog)

## 12.2 Code smells

**Gist:** Symptoms that suggest a design problem: long function, shotgun surgery, feature envy, primitive obsession, data clumps.

**Remember:** Shotgun surgery is a sign of a wrong boundary. Primitive obsession is a sign of missing domain types.

**Read:** Refactoring ch. 3

## 12.3 Changing untested code

**Gist:** Find a seam, break the dependency, pin current behavior with characterization tests, then change.

**Read:** Legacy ch. 2, 4, 13 | Legacy ch. 25 (dependency-breaking techniques)

## 12.4 Little time

**Gist:** Put new behavior into a new tested method or class (sprout), or wrap the old one (wrap).

**Read:** Legacy ch. 6

## 12.5 Renewing legacy systems

**Gist:** Rediscover the domain, model target contexts, compare with the current state, then move in small steps. Rarely a big rewrite.

**Read:** DDTrans ch. 6, 8, 10-13 | LDDD ch. 13

---

[Project](../README.md) | [Overview](README.md)
