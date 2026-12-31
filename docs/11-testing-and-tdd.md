# 11. Testing and TDD

[Project](../README.md) | [Overview](README.md)

## 11.1 What makes a good test

**Gist:** Four properties: protection against regressions, resistance to refactoring, fast feedback, maintainability.

**Remember**
- Test observable behavior, not implementation details.
- A test that fails after a pure refactoring is a bad test.
- High coverage proves little, low coverage is a warning.

**Read:** UnitTest ch. 1, 4

## 11.2 Unit test structure and styles

**Gist:** Arrange, act, assert. Output-based tests are the most robust, followed by state-based, then communication-based tests.

**Remember:** Pure functions are easy to test. Move decisions into a functional core and side effects to the edge.

**Read:** UnitTest ch. 3, 6-7

## 11.3 Mocks

**Gist:** Mock what crosses the system boundary and is visible outside, such as a message bus. Do not mock internal collaboration.

**Read:** UnitTest ch. 5, 9

## 11.4 Integration tests

**Gist:** Check the interaction with database and external systems. Cover the longest happy path plus edge cases that unit tests cannot reach.

**Remember:** Use the real database engine, not an in-memory substitute.

**Read:** UnitTest ch. 8, 10 | CD ch. 4, 8

## 11.5 TDD

**Gist:** Red, green, refactor. Write a failing test, make it pass in the simplest way, then clean up. TDD is a design technique as much as a testing technique.

**Remember**
- Keep a test list and work in small steps.
- The refactoring step is the one most often skipped, and the most important one.
- Tests that are hard to write point to a design problem.
- Critical view: APoSD ch. 19 warns that TDD can favor features over design.

**Read:** TDD part I (worked example), ch. 25-28 (patterns)

## 11.6 Property-based testing

**Gist:** Describe properties that always hold and let the tool generate inputs.

**Example:** Parsing a formatted IBAN returns the original value.

**Read:** PragProg ch. 7 (Topic 42)

## 11.7 Architecture and testability

**Gist:** Tests are clients of the system. If they depend on volatile details such as the UI, they become fragile.

**Read:** CleanArch ch. 23, 28

---

[Project](../README.md) | [Overview](README.md)
