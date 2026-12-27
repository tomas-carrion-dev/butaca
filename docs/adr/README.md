# Architecture decision records

One file per decision that is costly to reverse, including options we rejected.

**Status:** *Proposed* → *Accepted* → *Superseded by NNNN*. An accepted ADR is not rewritten: a new one replaces it.

## Needed to start stage 1

| ADR | Decision | Status |
|---|---|---|
| [0001](0001-modular-monolith-first.md) | Modular monolith first, extracted progressively | Accepted |
| [0002](0002-monorepo-with-maven.md) | Monorepo with Maven modules | Accepted |
| [0003](0003-own-order-process.md) | Our own persisted order process, without a workflow engine | Accepted |
| [0004](0004-inventory-concurrency.md) | Inventory consistency enforced by PostgreSQL | Accepted |
| [0005](0005-payment-outcomes-and-fallback.md) | Unknown payment outcomes and provider fallback | Accepted |
| [0006](0006-events-in-process-first.md) | Persisted in-process events first, Outbox with CDC later | Accepted |
| [0007](0007-persistence-per-module.md) | JPA in Catalog, explicit SQL elsewhere | Accepted |
| [0008](0008-browser-authentication.md) | Tokens in memory with PKCE | Accepted |
| [0009](0009-git-flow-and-build-once.md) | Git Flow with artifacts built once | Accepted |
| [0010](0010-secrets-and-public-repository.md) | Secrets and public repository hygiene | Accepted |

## Written during stage 1

| ADR | Decision | Status |
|---|---|---|
| [0011](0011-angular-alternatives-not-used.md) | Angular alternatives compared and not used | Accepted |

## Pending

Written when their stage begins, before the code.

| Stage | Decision |
|---|---|
| 2 | Extraction of Payments and Ticketing. The versions from before and after are measured in stage 3 |
| 2 | Protobuf with or without a schema registry, considering memory |
| 2 | How Debezium runs: Kafka Connect or Debezium Server |
| 2 | API Gateway and the role of each BFF |
| 2 | Client-side discovery: smallest useful version |
| 2 | Retry, timeout and deadline budget for the purchase |
| 2 | Topics, partitions and dead-letter reprocessing |
| 3 | Queue model: storage, draw and recovery after losing Valkey |
| 3 | Live updates: SSE through the proxy and the gateway |
| 3 | Least Connections compared with IP Hash |
| 3 | Fixed Window compared with Sliding Window |
| 3 | SLIs, SLOs and error budget policy |
| 3 | Safe public lab: allowed scenarios and isolation |
| 3 | **Hosting of the demo and the website, and how deployments reach it.** Must be settled before the stage closes |
| 4 | Extraction of Catalog |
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
