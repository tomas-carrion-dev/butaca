# Progress

The current state of the project and how it got here. Read it first when resuming work.

- The status of each task is in [`stage-1.md`](stage-1.md), and the status of each concept in [`concept-matrix.md`](concept-matrix.md).
- Every PR that finishes a task marks it there and adds an entry to the log below.

## Now

| | |
|---|---|
| **Stage** | 1, wave A (base) |
| **Finished** | S1-02, S1-03 |
| **Almost finished** | S1-01: one repository setting is missing, see [open items](#open-items) |
| **Next** | S1-05 (continuous integration), then S1-04 (local environment). Neither has started |
| **What works** | Both bases build and check themselves. No feature works yet |

## Open items

| # | Item | Closes with |
|---|---|---|
| 1 | The `develop` rule lets repository administrators bypass it, so a direct push is still possible. `main` has no exceptions | S1-01: empty the bypass list |
| 2 | No status check is required to merge, because there is no CI yet | S1-05 |
| 3 | Backend and frontend were verified on Windows only | S1-05, on Linux |
| 4 | Three checks have no tool yet: the secret scan in CI and SAST, both marked **[CI]** in `standards.md`, and the coverage of changed lines in `testing.md` | S1-05 |
| 5 | Rules marked **[CI: test]** need features to test: permissions, pagination, idempotency, query counts | The task that adds each feature |
| 6 | No test covers `shared` importing from `core`, because `core` has no files | S1-09 |
| 7 | Debezium support for PostgreSQL 19 was not confirmed, so the project uses 18 | Start of stage 2 |
| 8 | The maintainer has not yet confirmed being able to explain S1-02 and S1-03 without notes. Neither is critical, so no guided review was required | A walkthrough, when wanted |

## Log

Newest first.

### 2026-12-24. S1-03, frontend base

[PR #2](https://github.com/tomas-carrion-dev/butaca/pull/2)

- **Done:** Angular 22 workspace with one lazy page, import boundaries, accessibility rules, strict types, format and size budgets.
- **Evidence:** on a clean copy, 8 lint rule tests, 1 page test and the build pass. Deliberate violations of boundaries, types, templates and budgets fail. The page opened in Chromium without console errors or warnings. Initial size: 193 kB, 54 kB compressed.
- **Learned:** Angular measures budgets uncompressed, and `performance.md` expressed them compressed. The limits are now 400 kB for the warning and 500 kB for the error.

### 2026-12-24. S1-02, backend base

[PR #1](https://github.com/tomas-carrion-dev/butaca/pull/1)

- **Done:** Maven build with JDK 25, `shared-kernel`, `contracts` and `core` with four empty modules. Architecture, format, lint, compiler and coverage checks.
- **Evidence:** 24 tests pass, also on a clean copy with Maven running on Java 21. Each kind of check was seen failing with a deliberate violation.
- **Learned:**
  - The format check depended on each computer's Git settings. It now always uses LF.
  - `standards.md` claimed that CI detected shared tables and boolean parameters. No tool does, so both are now checked in the review.

### 2026-12-24. S1-01, public repo base

- **Done:** licence, README, templates, line endings and ignored files. Public repo with `main` and `develop`, branch rules, secret scanning and push protection.
- **Evidence:** the private notes are in no commit, and Gitleaks found no secrets in the history.
- **Learned:** the branch rules required four checks that do not exist in this repo, which blocked every PR. They were removed until S1-05 adds the real ones.
- **Exception:** the first four commits went directly to `main` and `develop`, because there was no branch to compare with. Everything since then goes through a PR.

### 2026-12-24. Planning

- **Done:** vision, architecture, contracts, invariants, engineering guides, ten accepted ADRs, roadmap, risks and the stage 1 backlog of 25 tasks.
- **Evidence:** versions checked against official registries. Links, diagrams and task dependencies checked automatically.
- **Decided by the maintainer:**
  - Stage 3 is not split: it is published complete.
  - The purchase limit per buyer is configurable for each show. It became invariant 8 and replaced discount coupons.
  - Load tests have strict limits and never start on their own.
  - Hosting is decided before stage 3 closes.
- **Corrected in the original idea:**

| Problem | Solution | Where |
|---|---|---|
| An open circuit allowed a second provider even with an unresolved attempt, which could charge twice | No fallback while any attempt is unresolved | [ADR 0005](../adr/0005-payment-outcomes-and-fallback.md) |
| The deadline could release a seat whose payment outcome was unknown | It asks the provider; seats wait for a definite answer | [`flows.md`](../architecture/flows.md) |
| A refund did not return the seats already marked as sold | The refund returns them to stock | [`flows.md`](../architecture/flows.md) |
| Two services could refund the same cancelled purchase | Only Payments refunds, once per payment | [`flows.md`](../architecture/flows.md) |
| Staging and production would have received different images | The release candidate is built once | [ADR 0009](../adr/0009-git-flow-and-build-once.md) |
| Booking and Ticketing formed a dependency cycle | Messages live in `contracts` | [ADR 0006](../adr/0006-events-in-process-first.md) |
| Tracing arrived after the saga that needs it | Basic traces move to stage 2 | [`roadmap.md`](roadmap.md) |

## Entry template

```markdown
### YYYY-MM-DD. S1-00, title

[PR #0](link)

- **Done:**
- **Evidence:** what was run and its result
- **Learned:** surprises and corrected mistakes, or omit
```
