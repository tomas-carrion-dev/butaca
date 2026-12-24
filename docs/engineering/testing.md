# Testing guide

Read before writing tests. The tests that prove each invariant are listed in [`invariants.md`](../architecture/invariants.md).

## Levels

| Level | Tool | Proves | Runs |
|---|---|---|---|
| Domain | JUnit | Rules and state transitions | Every PR |
| Architecture | ArchUnit, Spring Modulith | Boundaries and cycles | Every PR |
| Integration | Testcontainers | SQL, security, listeners | Every PR |
| Concurrency | JUnit, Testcontainers | Invariants under races | Every PR |
| Failure | Provider simulator, Toxiproxy from stage 3 | Invariants under faults | Every PR, long runs nightly |
| Contract | OpenAPI snapshot, Buf from stage 2 | Compatibility | Every PR |
| Component | Vitest, Testing Library | Interface behaviour | Every PR |
| End to end | Playwright | A few complete journeys | Every PR to `develop` |
| Load | k6 | Capacity and limits | Manually, see [`load-testing.md`](../planning/load-testing.md) |

## Coverage

- Changed lines need at least 80% coverage. Domain packages need at least 90% branch coverage.
- Coverage finds untested code; it does not prove quality. Invariant tests come first.

## Concurrency tests

- Start all threads together with a barrier.
- Repeat with different interleavings. One pass proves little.
- Assert the final state in the database, not only the responses.
- Always check both sides: exactly one winner, **and** every loser received a clear answer.
- Print the seed when the test uses randomness.

## Failure tests

- The provider simulator keeps its own ledger. It is the independent witness for "at most one effective charge".
- Cover both ambiguous cases: the provider processed the request and the answer was lost, and the request never arrived.
- Restart tests stop the process after each persisted step and check that the order finishes.
- From stage 2, a matrix covers each service stopped at each step of the purchase.

## Test data

- Use builders with valid defaults. Each test states only what matters to it.
- Tests never depend on order or on data from another test.
- All names, documents and emails are fictional.

## Flaky tests

A flaky test in inventory or payments is treated as a possible invariant bug. Investigate it before merging. Do not add automatic retries to hide it.
