# 3. Boundaries and coupling

[Project](../README.md) | [Overview](README.md)

## 3.1 What coupling is

**Gist:** Coupling is shared knowledge between components. It cannot be removed, only placed well.

**Remember:** "Loose coupling" is not a goal by itself. Without any coupling there is no system.

**Read:** Coupling ch. 1, 4

## 3.2 Judging coupling

**Gist:** Three dimensions decide whether coupling hurts:

| Dimension | Question |
|---|---|
| Integration strength | How much knowledge is shared? |
| Distance | How far apart are the parts (method, module, service, team)? |
| Volatility | How often does the shared knowledge change? |

**Remember:** Strong coupling belongs close together. Over long distances share only little, stable knowledge. High volatility makes every imbalance expensive.

**Read:** Coupling ch. 7-10 | Coupling ch. 6 (connascence) | HardParts ch. 2

## 3.3 Cohesion

**Gist:** What changes together belongs together.

**Read:** CleanArch ch. 13 | FundArch ch. 3

## 3.4 Where to cut

**Gist:** Cut first by meaning (language, business capability), then check technical drivers such as scaling, security, availability or release cycle.

**Remember**
- A cut by technical layer spreads every business change across all parts.
- Look for reasons to split and for reasons to keep together.
- A wrong boundary inside a monolith is cheap to fix. Between services it is expensive.

**Read:** LDDD ch. 10 | HardParts ch. 7 | CleanArch ch. 17-18

## 3.5 Keeping boundaries intact

**Gist:** Boundaries erode unless they are checked automatically. Fitness functions test architecture rules in the build.

**Example:** "The domain must not depend on infrastructure", checked with ArchUnit or Konsist.

**Read:** EvoArch ch. 2, 4 | CleanArch ch. 34 (package structure and visibility)

**Kotlin solution:** see [17.18](17-kotlin-solutions.md#1718-enforcing-the-rules-in-the-build)

---

[Project](../README.md) | [Overview](README.md)
