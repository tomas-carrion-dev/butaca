# 0012. Four services, each with its own database

- **Status:** Accepted. It replaces the extraction order of [0001](0001-modular-monolith-first.md) and extends what the services share in [0002](0002-monorepo-with-maven.md)
- **Date:** 2026-12-29

## Context

[ADR 0001](0001-modular-monolith-first.md) extracts Payments and Ticketing in stage 2 and Catalog in stage 4, behind a gateway and a BFF. The code of stage 1 is already separated: no module imports another, and they only exchange messages.

## Options

1. **Payments and Ticketing now, Catalog in stage 4.** One move less. One program keeps two contexts, and the split is done in two different stages.
2. **Four services, each with its own PostgreSQL server.** The strongest isolation. Three more database containers on one computer.
3. **Four services and one PostgreSQL server, with one database for each.**

## Decision

Option 3. Catalog, Booking, Payments and Ticketing are one service per bounded context, each with its own image.

- **Data.** Each service has its own database, user and password, so it cannot read the data of another. The new databases start empty: there is no real data to migrate.
- **Entry.** Nginx sends each request to the service that owns it. There is no gateway or BFF, and no new address for the website.
- **Security.** Each service validates the token by itself. It does not trust that Nginx or another service did it.
- **Shared code.** Besides `contracts` and `shared-kernel`, the services share two technical modules: the one that sends and receives messages, and the common part of the web. Neither has business rules. This extends [ADR 0002](0002-monorepo-with-maven.md).
- **Between services** there are only messages, as [ADR 0013](0013-messages-through-kafka.md) says.

The local environment has nine containers that keep running. [`overview.md`](../architecture/overview.md#stage-2-four-services) has the diagram.

## Consequences

- One domain for each service is easier to understand, to stop and to test.
- One more move and one more container than option 1.
- **If the PostgreSQL container stops, the four services stop working.** The separation protects the data of each service, not its availability.
- An environment with the data of `core` cannot be updated to the four services: it starts again, empty.
- [ADR 0008](0008-browser-authentication.md) expected the BFF in stage 2. Its decision, tokens in memory, stays as it is.

## Revisit when

A service needs its own database server because of its load or its failures, or the entry needs logic that Nginx cannot do.
