# 0004. Inventory consistency enforced by PostgreSQL

- **Status:** Accepted
- **Date:** 2026-12-24

## Context

Many buyers compete for the same stock at the same time. Invariants 1, 5 and 8 depend on how we reserve.

## Options

1. **Distributed lock in Valkey.** Fast. A lock can expire while its owner keeps working, so the database must still protect itself.
2. **Stock counter in Valkey.** Very fast. Two sources of truth, which must be reconciled after a failure.
3. **Optimistic version with retries.** Simple. With high contention, most attempts fail and retry.
4. **Conditional updates and row locks in PostgreSQL.** One source of truth. Throughput depends on how long each row stays locked.

## Decision

Option 4.

- **General admission:** `UPDATE ... SET held = held + :n WHERE held + sold + :n <= capacity`.
- **Numbered seats:** select the requested seats ordered by id with `FOR UPDATE SKIP LOCKED`. If any is missing, the operation fails at once.
- **Purchase limit:** one row per buyer and show, with a conditional update against `maxTicketsPerBuyer`.
- A `CHECK` constraint protects the capacity even against a bug.
- The lock order is order, hold, allowance, inventory. Paying locks the hold first, but nobody else can see its order yet.

## Consequences

- Correctness does not depend on clocks, caches or other systems.
- Every reservation in a general admission section updates the same row. That is the known throughput limit, and stage 3 measures it.
- Waiting Room reduces the contention by admitting buyers at a controlled pace.
- `SKIP LOCKED` may report a seat as taken when its hold is about to be undone. The buyer can try again.

## Revisit when

A measurement shows that the counter row limits the sale below the target. The first option is splitting it into buckets, not moving the stock out of PostgreSQL.
