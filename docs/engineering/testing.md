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

- End with the check of the invariants, for the shows of the test: `assertEverythingAddsUp` in Booking, `assertChargedOnce` in Payments and `assertTicketsAddUp` in Ticketing. If it finds data that the test wrote by hand, correct that data and never the query.

## Random runs

`RandomPurchasesTest` buys at random with everything real, while things fail. `verify` does one short run with a new seed. From `backend/`:

| Command | What it does |
|---|---|
| `./mvnw test -pl core -am -Dtest=RandomPurchasesTest -Dsurefire.failIfNoSpecifiedTests=false -Dinvariants.runs=20` | 20 runs, each with its own seed |
| The same with `-Dinvariants.seed=<seed> -Dinvariants.runs=5` | 5 runs with that seed |

- A failure prints its seed and the exact command to repeat it.
- **A seed repeats what each buyer decides, not the exact order between threads.** Which listener fails and which message is repeated also depend on that order. So a seed may need several runs to fail again, and a run that passes proves nothing about the one that failed.
- Never repeat a failure until it passes. Keep the seed and the rows, and find the cause.
- Do not run more than two processes at once. With a loaded computer, the times of the simulator no longer hold and the result says nothing.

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
