# 0001. Modular monolith first, extracted progressively

- **Status:** Accepted. [0012](0012-four-services-one-database-server.md) replaces the extraction order, and [0014](0014-one-version-per-phase.md) which versions are compared. The modular monolith first, the boundaries and Waiting Room as a service still hold
- **Date:** 2026-12-24

## Context

The project must show distributed systems, but boundaries are cheapest to correct while the code is in one process. One person reviews everything.

## Options

1. **Microservices from the start.** Shows the final shape early. Mistakes in the boundaries become network and data migrations.
2. **Traditional monolith.** Fast at first. Modules get tangled and extraction becomes a rewrite.
3. **Modular monolith, then extraction.** Boundaries are checked by the build, and each extraction needs a reason.

## Decision

Option 3, with Spring Modulith. Catalog, Booking, Payments and Ticketing are modules with their own schema, public API and events.

Extraction order:

1. **Payments and Ticketing, stage 2.** Payments depends on slow external systems and must fail without taking Booking down. Ticketing peaks at the doors, not during the sale.
2. **Catalog, stage 4.** Mostly reads, so it scales differently from Booking.

Waiting Room is a service from its first version, because its many open connections would compete with Booking for resources.

## Consequences

- Stage 1 delivers a complete purchase with little infrastructure.
- Modules pay some cost early: no shared tables and asynchronous messages.
- Each extraction records latency, resources and operating cost before and after, even if the result is unfavourable.

## Revisit when

A module needs data from another one so often that the boundary looks wrong.
