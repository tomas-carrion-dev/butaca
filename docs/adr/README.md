# Architecture decision records

One file per decision that is costly to reverse, including options we rejected.

**Status:** *Proposed* → *Accepted* → *Superseded by NNNN*. An accepted ADR is not rewritten: a new one replaces it. If it replaces only a part, the status line of the old one says what still holds.

## Needed to start stage 1

| ADR | Decision | Status |
|---|---|---|
| [0001](0001-modular-monolith-first.md) | Modular monolith first, extracted progressively | Accepted, in part superseded by 0012 and 0014 |
| [0002](0002-monorepo-with-maven.md) | Monorepo with Maven modules | Accepted, extended by 0012 |
| [0003](0003-own-order-process.md) | Our own persisted order process, without a workflow engine | Accepted |
| [0004](0004-inventory-concurrency.md) | Inventory consistency enforced by PostgreSQL | Accepted |
| [0005](0005-payment-outcomes-and-fallback.md) | Unknown payment outcomes and provider fallback | Accepted |
| [0006](0006-events-in-process-first.md) | Persisted in-process events first, Outbox with CDC later | Accepted, in part superseded by 0013 |
| [0007](0007-persistence-per-module.md) | JPA in Catalog, explicit SQL elsewhere | Accepted |
| [0008](0008-browser-authentication.md) | Tokens in memory with PKCE | Accepted |
| [0009](0009-git-flow-and-build-once.md) | Git Flow with artifacts built once | Accepted, in part superseded by 0013 and 0014 |
| [0010](0010-secrets-and-public-repository.md) | Secrets and public repository hygiene | Accepted |

## Written during stage 1

| ADR | Decision | Status |
|---|---|---|
| [0011](0011-angular-alternatives-not-used.md) | Angular alternatives compared and not used | Accepted |

## Written for stage 2

| ADR | Decision | Status |
|---|---|---|
| [0012](0012-four-services-one-database-server.md) | Four services, each with its own database | Accepted |
| [0013](0013-messages-through-kafka.md) | Messages through Kafka, in JSON, from the event registry | Accepted |
| [0014](0014-one-version-per-phase.md) | One version for all the images, one release per phase | Accepted |

## Pending

Written when their stage begins, before the code. What has no date is in the [roadmap](../planning/roadmap.md#left-for-later).

| Stage | Decision |
|---|---|
| 2 | Time budget of the purchase, with its messages in Kafka: partitions of the payment commands and calls to the provider at once. [S2-05](../planning/stage-2.md#s2-05-messages-between-booking-and-payments) |
| 3 | Queue model: storage, draw and recovery after losing Valkey |
| 3 | Live updates: SSE through the proxy |
| 3 | Least Connections compared with IP Hash |
| 3 | Fixed Window compared with Sliding Window |
| 3 | SLIs, SLOs and error budget policy |
| 3 | Safe public lab: allowed scenarios and isolation |
| 3 | **Hosting of the demo and the website, and how deployments reach it.** Must be settled before the stage closes |
| 4 | Service mesh: benefit against memory and complexity |
| 4 | Secret management in Kubernetes |
| 4 | Metrics that trigger a rollback |
| 5 | Resale: payout, refunds and purchase limit |
| 5 | Sharding by `showId`. It isolates shows from each other, but **does not** spread the load of a single popular show |
| 5 | Real payment provider in test mode |
| 5 | Feature flags, A/B testing and shadow deployment |

## Template

```markdown
# NNNN. Title

- **Status:** Proposed
- **Date:** YYYY-MM-DD

## Context
## Options
## Decision
## Consequences
## Revisit when
```
