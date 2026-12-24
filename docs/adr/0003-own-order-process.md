# 0003. Our own persisted order process, without a workflow engine

- **Status:** Accepted
- **Date:** 2026-12-24

## Context

A purchase crosses Booking, Payments and Ticketing. It must survive restarts, lost answers and repeated messages. See [`flows.md`](../architecture/flows.md).

## Options

1. **Workflow engine**, such as Temporal or Camunda. Provides timers, retries, history and visibility. Adds infrastructure, memory and its own programming model, and hides the mechanics this project wants to show.
2. **Choreography only.** No central coordinator. The state of a purchase is spread out, and deadlines have no clear owner.
3. **Our own state machine in Booking.** Small and explicit. We are responsible for timers, idempotency and visibility.

## Decision

Option 3.

- States are sealed types and transitions are pure functions: current state plus message gives new state plus commands.
- The new state, the outgoing messages and the processed message id are saved in one transaction.
- A scheduled job picks up orders past their deadline.
- An optimistic version avoids concurrent transitions of the same order.
- Show cancellation is choreographed on purpose, because each context can react alone.

## Consequences

- All transitions can be tested without infrastructure.
- The process is about ten states. If it grew much more, an engine would be the better option.
- We need our own view of stuck orders. It becomes part of the metrics.

## Revisit when

There is a second long process with timers, or transitions need versions while orders are in progress.
