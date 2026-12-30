# Stage 1 backlog

**Goal:** a complete and safe purchase in a modular monolith. Exit criteria are in [`roadmap.md`](roadmap.md).

## How to use it

- One task is one PR, unless the task says otherwise. Any person or AI model can take it.
- Read [`AGENTS.md`](../../AGENTS.md) and the area guide first.
- Work only in the files listed. Tests are part of the task.
- A task without a **Status** line has not started. When it is finished, mark it here and add an entry to [`progress.md`](progress.md), in the same PR.
- **Critical** tasks affect money or stock. The most capable model available decides the design and reviews the whole change; another model may implement it. Take one at a time, and finish with a guided code review.
- Every task also meets the definition of done in [`standards.md`](../engineering/standards.md).

## Order

```mermaid
flowchart LR
    s01[01 Repo] --> s02[02 Backend base]
    s01 --> s03[03 Frontend base]
    s02 --> s04[04 Local env]
    s02 --> s05[05 CI]
    s03 --> s05
    s02 --> s06[06 Contracts]
    s03 --> s06
    s02 --> s26[26 Persistence]
    s26 --> s07
    s26 --> s10
    s26 --> s13
    s26 --> s15
    s06 --> s07[07 Catalog]
    s04 --> s09[09 Identity]
    s06 --> s09
    s06 --> s10[10 General admission]
    s10 --> s11[11 Purchase limit]
    s11 --> s12[12 Numbered seats]
    s06 --> s08[08 Provider simulator]
    s08 --> s13[13 Payments]
    s11 --> s14[14 Order process]
    s13 --> s14
    s06 --> s15[15 Ticketing]
    s03 --> s16[16 Design]
    s06 --> s17[17 Show pages]
    s16 --> s17
    s07 --> s18[18 Checkout]
    s09 --> s18
    s17 --> s18
    s14 --> s18
    s18 --> s19[19 Orders and tickets]
    s15 --> s19
    s12 --> s20[20 Seat map]
    s18 --> s20
    s15 --> s21[21 Check-in page]
    s09 --> s21
    s16 --> s21
    s04 --> s22[22 Images]
    s05 --> s22
    s14 --> s23[23 Invariant suite]
    s12 --> s23
    s15 --> s23
    s19 --> s24[24 End to end]
    s20 --> s24
    s21 --> s24
    s22 --> s24
    s22 --> s27[27 Continuous delivery]
    s23 --> s25[25 Close]
    s24 --> s25
    s27 --> s25
```

| Wave | Tasks in parallel | Limit |
|---|---|---|
| A. Base | 01, then 02 and 03, then 04 and 05 | 2 |
| B. Contracts | 06, alone. **The maintainer approves it before continuing** | 1 |
| C. Modules | 26 before 07, 10, 13 and 15. Booking line: 10 → 11 → 12. Payments line: 08 → 13. Others: 07, 09, 15, 16 | 3, with one critical task |
| D. Purchase | 14 alone in the backend, with 17 in the frontend | 2 |
| E. Interface | 18, then 19, 20 and 21; 22 at any time | 3 |
| F. Proof | 23 and 24, then 25; 27 at any time before 25 | 2 |

---

## Wave A: base

### S1-01. Public repo base
- **Status:** ✅ Done, with one exception that the maintainer accepted: as the only administrator, they can bypass the rule of `develop`
- **Depends on:** nothing
- **Files:** root, `.github/`
- **Do:** `.gitignore` before the first commit, including private notes; MIT licence, `.editorconfig`, README, PR and issue templates; `main` and `develop` protected; secret scanning with push protection.
- **Accept when:**
  - The first commit contains no private file, checked with `git ls-files`.
  - The README separates what works today from what is planned, and says it is a portfolio project unrelated to any company.
  - A direct push to `main` or `develop` is rejected.

### S1-02. Backend base
- **Status:** ✅ Done in [PR #1](https://github.com/tomas-carrion-dev/butaca/pull/1)
- **Depends on:** S1-01
- **Files:** `backend/`
- **Do:** Maven Wrapper, parent POM, `shared-kernel`, `contracts` and `core` with four empty modules. Spring Modulith, ArchUnit, Spotless, a static analysis linter, JaCoCo. JDK 25 through a Maven toolchain.
- **Accept when:**
  - `./mvnw verify` passes on a clean clone with JDK 25.
  - Each architecture rule in `standards.md` has a test, and each test was seen failing with a deliberate violation.
  - `AGENTS.md` lists the real commands.

### S1-03. Frontend base
- **Status:** ✅ Done in [PR #2](https://github.com/tomas-carrion-dev/butaca/pull/2)
- **Depends on:** S1-01
- **Files:** `frontend/`
- **Do:** Angular workspace with the structure in `angular.md`; TypeScript 6.0; ESLint with import boundaries and accessibility rules; Prettier, Vitest and budgets.
- **Accept when:**
  - Lint, tests and build pass with one command each.
  - An import between two features fails the lint.

### S1-04. Local environment
- **Status:** ✅ Done in [PR #6](https://github.com/tomas-carrion-dev/butaca/pull/6)
- **Depends on:** S1-02
- **Files:** `infra/`, `.env.example`
- **Do:** Compose with PostgreSQL 18, Keycloak with an imported realm, and Nginx; separate networks for edge and data; health checks, memory limits and volumes.
- **Accept when:**
  - One command starts everything on a clean clone, without manual steps.
  - PostgreSQL is not reachable from the edge network.
  - The realm has one fictional account per role and no real secret.

### S1-05. Continuous integration
- **Status:** ✅ Done in [PR #4](https://github.com/tomas-carrion-dev/butaca/pull/4)
- **Depends on:** S1-02, S1-03
- **Files:** `.github/workflows/`, `.githooks/`
- **Do:** path-filtered pipelines for backend and frontend; tests, coverage, SAST, dependency and secret scan; commit format check; local pre-commit secret check.
- **Accept when:**
  - A change in `docs/` does not build the backend; a change in `contracts` runs everything.
  - A PR with a failing test, low coverage or a test secret cannot be merged.
  - Actions are pinned by commit and use minimum permissions.

---

## Wave B: contracts

### S1-06. Contracts — critical
- **Status:** ✅ Done. The maintainer approved the names and contracts, and splitting it into four PRs: money, identifiers and messages ([PR #7](https://github.com/tomas-carrion-dev/butaca/pull/7)); HTTP base and Catalog ([PR #8](https://github.com/tomas-carrion-dev/butaca/pull/8)); Booking and Ticketing ([PR #9](https://github.com/tomas-carrion-dev/butaca/pull/9)); frontend types ([PR #11](https://github.com/tomas-carrion-dev/butaca/pull/11))
- **Depends on:** S1-02, S1-03
- **Files:** `backend/contracts/`, `backend/shared-kernel/`, controller stubs of each module. Approved by the maintainer: `core/pom.xml`, `application.yaml`, the root package of `core` and its tests, `frontend/src/app/core/api/` and the frontend configuration that the types need
- **Do:** money and identifiers; every stage 1 message in `contracts.md` as a record; HTTP DTOs and stubs that return `501`; Problem Details; how a controller obtains the current buyer; OpenAPI snapshot; frontend types generated from it.
- **Accept when:**
  - The snapshot covers every stage 1 endpoint, and CI fails if it does not match the code.
  - Money rejects different currencies and never uses floating point.
  - Modules compile without depending on each other's internals.
  - The maintainer approved the names and contracts.

---

## Wave C: modules

### S1-26. Persistence base
- **Status:** ✅ Done in [PR #12](https://github.com/tomas-carrion-dev/butaca/pull/12)
- **Depends on:** S1-02
- **Files:** `backend/pom.xml`, `backend/core/pom.xml`, `core/src/main/resources/`, `ButacaApplication`, tests of `core`
- **Do:** PostgreSQL connection with timeouts; one migration folder and history per module; persisted event registry; integration tests with Testcontainers. No business tables.
- **Accept when:**
  - Every module has its schema and history, and no foreign key crosses schemas.
  - A failed publication is delivered again after a restart, with the same content.
  - The packaged application starts against the local database, and a second start runs no migration.

### S1-07. Catalog
- **Status:** ✅ Done in [PR #23](https://github.com/tomas-carrion-dev/butaca/pull/23)
- **Depends on:** S1-06, S1-26
- **Files:** `core/**/catalog/`, `db/migration/catalog/`
- **Do:** create a show with numbered and general admission sections; required `maxTicketsPerBuyer`; publish; change the sales policy; paginated search; fictional sample data.
- **Accept when:**
  - Publishing twice creates one inventory.
  - An organizer cannot modify another organizer's show.
  - The list runs a constant number of queries with 10 and with 100 shows.
  - Two seats of a section never have the same row and number. The buyer sees those, not the identifiers.

### S1-08. Provider simulator — critical
- **Status:** ✅ Done in [PR #22](https://github.com/tomas-carrion-dev/butaca/pull/22), except the guided code review, which the maintainer does
- **Depends on:** S1-06
- **Files:** `backend/provider-simulator/`
- **Do:** separate application with authorize, capture, void, refund and lookup by key; its own persistent ledger; configurable behaviour: approve, decline, delay, lose the answer, lose the request.
- **Accept when:**
  - The same key never moves money twice, even in parallel.
  - The ledger survives a restart and can be queried by tests.
  - It shares no code with Payments.

### S1-09. Identity and permissions
- **Status:** ✅ Done in [PR #15](https://github.com/tomas-carrion-dev/butaca/pull/15)
- **Depends on:** S1-04, S1-06
- **Files:** root package of `core`, `frontend/src/app/core/auth/`, `infra/keycloak/`
- **Do:** token validation, roles, deny by default; login with PKCE and tokens in memory; interceptor and guards. Choose the OIDC library and record why in ADR 0008.
- **Accept when:**
  - A test walks through every endpoint and checks the response without a token and with the wrong role.
  - Reloading the page recovers the session.
  - No token appears in browser storage, URLs or logs.

### S1-10. General admission holds — critical
- **Status:** ✅ Done in [PR #14](https://github.com/tomas-carrion-dev/butaca/pull/14), except the guided code review, which the maintainer does
- **Depends on:** S1-06, S1-26
- **Files:** `core/**/booking/`, `db/migration/booking/`
- **Do:** inventory created from `ShowPublished`; create, read and release holds; expiry job; availability; price saved in the hold.
- **Accept when:**
  - `SectionCapacityConcurrencyTest` and `ExpiryReturnsStockTest` pass.
  - Both were seen failing without the conditional update.
  - Two expiry jobs in parallel return the stock once.
  - Repeating `POST /holds` with the same `Idempotency-Key`, also in parallel, creates one hold.

### S1-11. Purchase limit — critical
- **Status:** ✅ Done in [PR #19](https://github.com/tomas-carrion-dev/butaca/pull/19), except the guided code review, which the maintainer does
- **Depends on:** S1-10
- **Files:** `core/**/booking/`, `db/migration/booking/`
- **Do:** allowance per buyer and show, checked in the same transaction as the hold; `SalesPolicyChanged`; allowance endpoint.
- **Accept when:**
  - `ParallelHoldsLimitTest` and `LimitLoweredTest` pass.
  - Expiry and cancellation return the allowance exactly once.
  - The error includes the limit and the remaining quantity.

### S1-12. Numbered seat holds — critical
- **Status:** ✅ Done in [PR #20](https://github.com/tomas-carrion-dev/butaca/pull/20), except the guided code review, which the maintainer does
- **Depends on:** S1-11
- **Files:** `core/**/booking/`, `db/migration/booking/`
- **Do:** seat state, ordered locks, all-or-nothing holds, availability per seat.
- **Accept when:**
  - `LastSeatConcurrencyTest` and `OverlappingSeatsTest` pass.
  - The error lists the taken seats.
  - Availability for a large section uses one query.
  - The database keeps each seat once in the inventory, and a hold that repeats a seat is rejected.

### S1-13. Payments — critical
- **Status:** ✅ Done in [PR #25](https://github.com/tomas-carrion-dev/butaca/pull/25), except the guided code review, which the maintainer does
- **Depends on:** S1-08, S1-26
- **Files:** `core/**/payments/`, `db/migration/payments/`
- **Do:** payment and attempts; provider port and adapter; authorize, capture, void, refund; resolution of unknown outcomes; reconciliation job.
- **Accept when:**
  - `AmbiguousTimeoutTest` passes in both cases: answer lost and request lost.
  - Stopping the process between the call and its record does not produce a second charge in the ledger.
  - No transaction stays open during a call to the provider.

### S1-15. Ticketing
- **Status:** ✅ Done in [PR #18](https://github.com/tomas-carrion-dev/butaca/pull/18)
- **Depends on:** S1-06, S1-26
- **Files:** `core/**/ticketing/`, `db/migration/ticketing/`
- **Do:** issue from `OrderConfirmed`; signed QR content with a version; check-in with one conditional update.
- **Accept when:**
  - `SimultaneousScanTest` and `ForgedCredentialTest` pass.
  - A repeated `OrderConfirmed` does not issue more tickets.
  - The database never accepts two valid tickets for the same seat of a show.
  - The signing key comes from configuration, and the QR content is never logged.

### S1-16. Visual direction
- **Status:** ✅ Done in [PR #16](https://github.com/tomas-carrion-dev/butaca/pull/16)
- **Depends on:** S1-03
- **Files:** `frontend/src/styles/`, `frontend/src/app/shared/`, `docs/product/design.md`
- **Do:** two visual directions for the maintainer to choose from; then design tokens and base components: button, field, message, dialog, card.
- **Accept when:**
  - The maintainer chose a direction.
  - Components meet AA contrast, work with the keyboard and look right at 360 px.
  - It does not look like a component library with default styles.

---

## Wave D: purchase

### S1-14. Order process — critical
- **Status:** ✅ Done in three PRs, except the guided code review, which the maintainer does: the pure state machine in [PR #21](https://github.com/tomas-carrion-dev/butaca/pull/21), persistence and messages in [PR #24](https://github.com/tomas-carrion-dev/butaca/pull/24), and the deadline and the recovery in [PR #27](https://github.com/tomas-carrion-dev/butaca/pull/27)
- **Depends on:** S1-11, S1-13
- **Files:** `core/**/booking/`, `db/migration/booking/`
- **Do:** states and transitions in `flows.md`; `POST /orders` with an idempotency key; hold lock; deadline; compensations; recovery after a restart. **Split into three PRs:** pure state machine, persistence and messages, deadline and recovery.
- **Accept when:**
  - Every transition in the diagram has a test, and every other combination is ignored and recorded.
  - `DuplicateSubmitTest`, `ExpireVersusPayTest`, `RestartAtEveryStepTest` and `IssueImpossibleTest` pass.
  - No seat is released while the payment outcome is unknown.

### S1-17. Show pages
- **Status:** ✅ Done in [PR #17](https://github.com/tomas-carrion-dev/butaca/pull/17), with sample data until S1-07
- **Depends on:** S1-06, S1-16. Uses sample data until S1-07 is merged
- **Files:** `frontend/src/app/features/shows/`
- **Do:** list with search and pagination; show page with sections, prices, availability and purchase limit.
- **Accept when:**
  - Loading, empty, error and sold-out states are designed.
  - The search cancels previous requests and keeps its text in the address.

---

## Wave E: interface

### S1-18. General admission checkout
- **Status:** ✅ Done in [PR #29](https://github.com/tomas-carrion-dev/butaca/pull/29)
- **Depends on:** S1-07, S1-09, S1-14, S1-17
- **Files:** `frontend/src/app/features/checkout/`
- **Do:** quantity, hold with countdown, attendee data with Signal Forms, payment with test cards and order status. `validateTree` for repeated attendees and `validateHttp` for the purchase limit.
- **Accept when:**
  - Clicking twice or losing the connection creates one order.
  - The countdown uses the server's time and handles expiry clearly.
  - An uncertain payment is shown as "confirming", never as failed.

### S1-19. Orders and tickets
- **Status:** ✅ Done in [PR #30](https://github.com/tomas-carrion-dev/butaca/pull/30)
- **Depends on:** S1-15, S1-18
- **Files:** `frontend/src/app/features/tickets/`
- **Do:** order history, ticket list and QR code.
- **Accept when:**
  - Another buyer's order or ticket returns `404`.
  - The QR code can be read from a phone screen, and has a text alternative.

### S1-20. Seat map
- **Status:** ✅ Done in [PR #31](https://github.com/tomas-carrion-dev/butaca/pull/31)
- **Depends on:** S1-12, S1-18
- **Files:** `frontend/src/app/features/checkout/seat-map/`
- **Do:** map loaded with `@defer`, equivalent list, selection up to the limit, reset with `linkedSignal` when the section changes, and handling of seats taken by someone else.
- **Accept when:**
  - The whole purchase can be done with the keyboard and with a screen reader.
  - It stays fluid with 1,000 seats on a mid-range phone.
  - Losing a seat keeps the rest of the selection and explains what happened.

### S1-21. Check-in page
- **Status:** ✅ Done in [PR #28](https://github.com/tomas-carrion-dev/butaca/pull/28)
- **Depends on:** S1-09, S1-15, S1-16
- **Files:** `frontend/src/app/features/check-in/`
- **Do:** minimal page for gate staff that accepts the code and shows the result. Reading with the camera is optional.
- **Accept when:**
  - Accepted, already used and invalid are told apart without relying on colour.
  - Only the gate staff role can open it.

### S1-22. Container images
- **Status:** ✅ Done in [PR #26](https://github.com/tomas-carrion-dev/butaca/pull/26)
- **Depends on:** S1-04, S1-05
- **Files:** `**/Dockerfile`, `infra/`
- **Do:** Java images in several stages, with layers, distroless and a non-root user; Nginx image configured with `envsubst`; structured logs with correlation id.
- **Accept when:**
  - Changing one class rebuilds only the application layer.
  - The same frontend image works with two different API addresses.
  - The image scan has no critical vulnerabilities with an available fix.

---

## Wave F: proof

### S1-23. Invariant suite — critical
- **Status:** ✅ Done in [PR #32](https://github.com/tomas-carrion-dev/butaca/pull/32), except the guided code review, which the maintainer does
- **Depends on:** S1-12, S1-14, S1-15
- **Files:** `backend/core/src/test/**/invariants/`
- **Do:** SQL queries that recalculate each invariant; random purchases with injected failures and restarts; comparison with the simulator's ledger.
- **Accept when:**
  - Invariants 1, 2, 3, 4, 5 and 8 pass in 20 consecutive runs.
  - Removing each protection, one by one, makes at least one test fail.
  - A failure prints the seed needed to repeat it.

### S1-24. End-to-end tests
- **Status:** ✅ Done in [PR #43](https://github.com/tomas-carrion-dev/butaca/pull/43). The job of `release.yml` ran on GitHub for the first time with `v0.1.1`, and passed
- **Depends on:** S1-19, S1-20, S1-21, S1-22
- **Files:** `frontend/e2e/`
- **Do:** complete purchase of both section types, declined card, expired hold, limit reached and check-in. Automatic accessibility check on each page.
- **Accept when:**
  - They run in CI against the real images, and in [`release.yml`](../../.github/workflows/release.yml) against the candidate of a version.
  - They pass 10 times in a row without retries.

### S1-27. Continuous delivery
- **Status:** ✅ Done in [PR #35](https://github.com/tomas-carrion-dev/butaca/pull/35). It published [`v0.1.0`](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.1.0)
- **Depends on:** S1-05, S1-22
- **Files:** `.github/workflows/`, `infra/`
- **Do:** the steps 3 to 5 of [ADR 0009](../adr/0009-git-flow-and-build-once.md): a PR to `main` builds the images once, tests them and blocks the merge if they fail; the merge gives the version to those same images.
- **Accept when:**
  - The tests use the images downloaded from the registry by digest, on a machine that did not build them.
  - A candidate that fails, or that does not have the content of `main`, cannot be published.
  - The digest of the version is the one that was tested.
  - Anyone can run a published version without building it.

### S1-25. Stage close
- **Status:** documents done in [PR #44](https://github.com/tomas-carrion-dev/butaca/pull/44). [`v0.1.1`](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.1.1) closes the stage. The two checks without a mark in the table depend on the maintainer
- **Depends on:** all
- **Files:** `README.md`, `docs/`
- **Do:** link the evidence of each exit criterion; update the README, concept matrix, risks and ADR; publish `v0.1.1`, which closes the stage, when the maintainer asks for it; summary and interview questions in chat. The load tests that were here moved to [stage 3](roadmap.md#stage-3-observability-and-lab), by decision of the maintainer.
- **Accept when:**
  - Every stage 1 exit criterion has a link to its evidence.
  - Someone who does not know the project starts it by following only the README.
  - The maintainer explains the purchase and its failures without notes.

**Evidence of the exit criteria.** The last two rows are not exit criteria of the roadmap, but this task asks for them.

| Exit criterion | Evidence | Link |
|---|---|---|
| ✅ A purchase from end to end in the browser | [`standing-purchase.spec.ts`](../../frontend/e2e/standing-purchase.spec.ts) and [`seated-purchase.spec.ts`](../../frontend/e2e/seated-purchase.spec.ts), against the real images. The 10 tests passed 10 times each, without retries | [PR #43](https://github.com/tomas-carrion-dev/butaca/pull/43), [End to end job](https://github.com/tomas-carrion-dev/butaca/actions/runs/52046839381/job/160928379423) |
| ✅ Invariant 1 | [`LastSeatConcurrencyTest`](../../backend/core/src/test/java/com/butaca/core/booking/LastSeatConcurrencyTest.java), [`SectionCapacityConcurrencyTest`](../../backend/core/src/test/java/com/butaca/core/booking/SectionCapacityConcurrencyTest.java), [`OverlappingSeatsTest`](../../backend/core/src/test/java/com/butaca/core/booking/OverlappingSeatsTest.java) | [Backend job](https://github.com/tomas-carrion-dev/butaca/actions/runs/52048285491/job/160933030576) |
| ✅ Invariant 2 | [`DuplicateSubmitTest`](../../backend/core/src/test/java/com/butaca/core/booking/DuplicateSubmitTest.java), [`AmbiguousTimeoutTest`](../../backend/core/src/test/java/com/butaca/core/payments/AmbiguousTimeoutTest.java) | [Backend job](https://github.com/tomas-carrion-dev/butaca/actions/runs/52048285491/job/160933030576) |
| ✅ Invariant 3 | [`RestartAtEveryStepTest`](../../backend/core/src/test/java/com/butaca/core/booking/RestartAtEveryStepTest.java), [`IssueImpossibleTest`](../../backend/core/src/test/java/com/butaca/core/booking/IssueImpossibleTest.java) | [Backend job](https://github.com/tomas-carrion-dev/butaca/actions/runs/52048285491/job/160933030576) |
| ✅ Invariant 4 | [`SimultaneousScanTest`](../../backend/core/src/test/java/com/butaca/core/ticketing/SimultaneousScanTest.java), [`ForgedCredentialTest`](../../backend/core/src/test/java/com/butaca/core/ticketing/infrastructure/ForgedCredentialTest.java) | [Backend job](https://github.com/tomas-carrion-dev/butaca/actions/runs/52048285491/job/160933030576) |
| ✅ Invariant 5 | [`ExpireVersusPayTest`](../../backend/core/src/test/java/com/butaca/core/booking/ExpireVersusPayTest.java), [`ExpiryReturnsStockTest`](../../backend/core/src/test/java/com/butaca/core/booking/ExpiryReturnsStockTest.java) | [Backend job](https://github.com/tomas-carrion-dev/butaca/actions/runs/52048285491/job/160933030576) |
| ✅ Invariant 8 | [`ParallelHoldsLimitTest`](../../backend/core/src/test/java/com/butaca/core/booking/ParallelHoldsLimitTest.java), [`LimitLoweredTest`](../../backend/core/src/test/java/com/butaca/core/booking/LimitLoweredTest.java) | [Backend job](https://github.com/tomas-carrion-dev/butaca/actions/runs/52048285491/job/160933030576) |
| ✅ All of them together | [`RandomPurchasesTest`](../../backend/core/src/test/java/com/butaca/core/invariants/RandomPurchasesTest.java), with failures and restarts, and [`InvariantQueriesTest`](../../backend/core/src/test/java/com/butaca/core/invariants/InvariantQueriesTest.java), which checks the queries | [Backend job](https://github.com/tomas-carrion-dev/butaca/actions/runs/52048285491/job/160933030576), [PR #32](https://github.com/tomas-carrion-dev/butaca/pull/32) |
| ✅ It starts locally with one command | [`infra/verify.sh`](../../infra/verify.sh) starts a disposable copy with `docker compose up --wait` and checks it. It passed its 37 checks with the downloaded images that became [`v0.1.0`](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.1.0), with the same digests. The end-to-end tests start it in the same way, with the images built from the sources | [Test the candidate job](https://github.com/tomas-carrion-dev/butaca/actions/runs/51989130619/job/160743511140), [End to end job](https://github.com/tomas-carrion-dev/butaca/actions/runs/52048285491/job/160933030794) |
| ⬜ Someone who does not know the project starts it by following only the README | Pending. The maintainer arranges it | — |
| ⬜ The maintainer explains the purchase and its failures without notes | Pending | — |

---

## Guided code reviews

| After | Topic |
|---|---|
| S1-10 | How a conditional update prevents overselling, and what happens with read-then-write |
| S1-12 | Row locks, deadlocks and `SKIP LOCKED` |
| S1-13 | Idempotency and why a timeout is not a failure |
| S1-14 | Orchestrated saga, pivot step and compensations |
| S1-18 | Signals, `computed`, `linkedSignal` and Signal Forms |
| S1-23 | How to test concurrency without fooling ourselves |
