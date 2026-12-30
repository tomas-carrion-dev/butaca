# 0006. Persisted in-process events first, Outbox with CDC later

- **Status:** Accepted. [0013](0013-messages-through-kafka.md) replaces the part about stage 2: there is no Debezium or outbox table. Saving each message with its state change, `contracts` and the adapters still hold
- **Date:** 2026-12-24

## Context

Stage 1 runs in one process and stage 2 uses Kafka. We want the purchase model to stay the same when the transport changes, without operating Kafka before it is useful.

## Options

1. **Direct calls in stage 1.** The simplest code. Stage 2 would need to redesign the purchase as asynchronous.
2. **Kafka, Outbox and Debezium from the start.** No later change. Stage 1 becomes much heavier.
3. **Spring Modulith's event registry in stage 1, Outbox with Debezium in stage 2.** The purchase is asynchronous from day one, and only the adapter changes.

## Decision

Option 3.

- Messages are published in the same transaction as the state change. The registry stores them and resends the unfinished ones after a restart.
- Message types live in `backend/contracts`. Booking and Ticketing answer each other, so placing them in either module would create a cycle.
- Publishing and listening sit behind adapters in `infrastructure`. The domain knows neither.
- In stage 2, each service has its own outbox table and Debezium publishes it. The Modulith registry remains only for events inside Core.

## Consequences

- The interface receives `202 Accepted` and checks the status from stage 1.
- Listeners must be idempotent from stage 1.
- The registry does not guarantee order per key as Kafka partitions do. The order process already tolerates disorder.
- The cycle between Booking and Ticketing still exists as a conversation. `contracts` keeps it out of the code; [`contracts.md`](../architecture/contracts.md) makes it visible.

## Revisit when

Stage 2 begins. A new ADR covers how Debezium runs.
