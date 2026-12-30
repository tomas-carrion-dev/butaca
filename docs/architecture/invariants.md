# Invariants

These rules hold at all times, including under concurrency and failure. No feature, deadline or optimisation justifies breaking one.

An invariant is required from the stage where its feature appears, and in every later stage.

| # | Invariant | From stage |
|---|---|---|
| 1 | A seat has at most one active holder, and a general admission section never exceeds its capacity | 1 |
| 2 | Each order has at most one effective charge | 1 |
| 3 | Every captured payment ends in issued tickets or a refund | 1 |
| 4 | A valid QR code allows one entry | 1 |
| 5 | An expired hold without a payment in progress returns its stock | 1 |
| 6 | Nobody holds seats in a show with an active queue without a valid admission | 3 |
| 7 | A resale invalidates the previous QR code before the new one is valid | 5 |
| 8 | A buyer never exceeds the show's `maxTicketsPerBuyer` | 1 |

## How each one is guaranteed and proven

### 1. One seat, one holder

- **Guarantee:** seats change state with row locks. The section counter has a conditional update, plus `CHECK (held + sold <= capacity)` as the last line of defence.
- **Tests:** `LastSeatConcurrencyTest`: many buyers, one seat, one winner. `SectionCapacityConcurrencyTest`: random quantities never exceed the capacity. `OverlappingSeatsTest`: crossed selections cause neither deadlocks nor partial holds.

### 2. One charge

- **Guarantee:** a unique payment per order; the attempt is saved before calling the provider; one idempotency key per operation; no fallback while an attempt is unresolved; capture only at the provider that authorized.
- **Tests:** `DuplicateSubmitTest`: the same request in parallel creates one order. `AmbiguousTimeoutTest`: the answer is lost and the ledger shows one capture. `OpenCircuitAfterUnknownTest` ([later](../planning/roadmap.md#left-for-later), with the second provider): an open circuit does not enable the fallback if there is an unresolved attempt.
- **Witness:** the provider simulator's own ledger, not our database.

### 3. No captured payment in limbo

- **Guarantee:** persisted process, at-least-once messages, idempotent handlers, and a reconciliation job that looks for captured payments without tickets or a refund.
- **Tests:** `RestartAtEveryStepTest`: the process stops after each step and the order still finishes. `IssueImpossibleTest`: refund and seats returned. `CaptureAfterCancellationTest` ([later](../planning/roadmap.md#left-for-later), with the cancellation of a show): the late capture is refunded.

### 4. One entry

- **Guarantee:** one conditional update from `VALID` to `USED`.
- **Tests:** `SimultaneousScanTest`: many scanners, one entry. `ForgedCredentialTest`: altered or foreign signatures are rejected.

### 5. Expired holds return stock

- **Guarantee:** expiry returns seats and allowance in one transaction. A locked hold never expires. The return happens within one sweep interval after the expiry time.
- **Tests:** `ExpireVersusPayTest`: the two compete and only one wins. `ExpiryReturnsStockTest`: stock and allowance match the initial values.

### 6. Queue admission

- **Guarantee:** Booking verifies the signature, buyer, show and expiry of the token when it creates the hold. Whatever is in front may check earlier, but Booking decides.
- **Tests:** `AdmissionRequiredTest`: missing, expired, foreign and altered tokens are rejected, even when the request skips Waiting Room.

### 7. Safe resale

- **Guarantee:** one update changes the holder and the credential version.
- **Tests:** `ResaleVersusCheckInTest`: the old code is scanned during the transfer, and only one of the two operations wins.

### 8. Purchase limit

- **Guarantee:** one allowance row per buyer and show, updated conditionally in the same transaction as the hold. It counts held and sold tickets, and decreases on expiry, cancellation or refund.
- **Changing the limit:** a higher limit applies at once. A lower one affects new holds only and never revokes tickets.
- **Tests:** `ParallelHoldsLimitTest`: the same buyer opens several sessions and never exceeds the limit. `LimitLoweredTest`: existing tickets stay valid.
- **Scope:** per account, as stated in [`vision.md`](../product/vision.md).

## Continuous check

Besides the tests, a set of SQL queries recalculates every invariant from the data. It runs after each concurrency test and, from stage 3, after each load run and on a schedule in the running system. Any difference is an alert.

- **The queries** are in [`src/test/resources/invariants`](../../backend/core/src/test/resources/invariants), one file for each rule. Each one returns the rows that are wrong. They read the tables of several modules together, which production code never does: whoever checks cannot trust the code that it checks.
- **The name says when the rule holds.** `always-` is true at any moment, also in the middle of a purchase, so it is one statement that sees one moment. `settled-` is true when nothing is on its way.
- **The ledger of the provider** is in another database, so `LedgerCheck` compares it in Java. It starts from the orders. The random test, which has a simulator of its own, also starts from the ledger: every purchase in it must have an order.
- **The highest limit of a show is not in the database**, which keeps only the current one. Whoever runs the query of invariant 8 must know it.
- **Each check names its shows.** The tests share a database, and some leave wrong data on purpose.
- **Tests:** `RandomPurchasesTest`: many buyers at once, with every failure of the provider, listeners that fail, repeated messages, late authorizations and restarts. The `always-` queries run meanwhile, and at the end everything must match, also the ledger and the people that the door let in. `InvariantQueriesTest`: each query finds its own damage, and the others find nothing that is not wrong. How to repeat a failure is in [`testing.md`](../engineering/testing.md#random-runs).
