# Butaca

**One seat, one holder.** A ticketing platform for high-demand shows, with a fair virtual queue, payment, QR admission and official resale.

When a popular show goes on sale, sites go down, seats are sold twice and people are charged without getting a ticket. Butaca is built around preventing that. Its goal is no overselling and no duplicate charges, even when parts of the system fail, with automated tests that prove it.

> **Portfolio project.** It is not a commercial service, is not related to any company and never handles real money.

## Status

**No feature works yet.** Stage 1 is in progress: the bases and the contracts are finished, and the business modules come next.

| Works today | Planned |
|---|---|
| Architecture, decisions and backlog. Backend and frontend bases with automated architecture checks and continuous integration. [Everything in containers](infra/README.md) with one command. The [HTTP contract](backend/contracts/openapi/butaca-v1.json) of stage 1, with the frontend types generated from it; its endpoints validate and answer `501`. A backend that runs on PostgreSQL, with migrations per module and messages that survive a restart | Everything else |

| Stage | Result | State |
|---|---|---|
| 1. Modular monolith | A full purchase, safe under concurrency | In progress |
| 2. Events and microservices | The rules hold when any service fails | Planned |
| 3. Observability and lab | Live failure scenarios and measured results | Planned |
| 4. Kubernetes | A faulty release rolls back on its own | Planned |
| 5. Extras | Resale, sharding and experiments | Planned |

## Run it

It needs Docker with Compose. From the root of the repo:

```shell
docker compose -f infra/compose.yaml up -d --wait
```

The first time it builds the images, so it takes some minutes. Then open `http://localhost:8090`. The accounts and their password are in [`infra/README.md`](infra/README.md).

## What makes it interesting

- **Strict rules.** Eight [invariants](docs/architecture/invariants.md), each with its guarantee and the tests that must prove it.
- **Honest failure handling.** A payment timeout is an unknown result, not a failure. [See how it is resolved](docs/architecture/flows.md#4-unknown-payment-outcome).
- **Reasons, not fashion.** Every important choice has a [decision record](docs/adr/README.md), including rejected options.
- **Lab mode, planned.** Pick a scenario, such as a payment outage, and watch the system respond live.

## Planned stack

Java 25, Spring Boot 4.2, Spring Modulith, PostgreSQL, Angular 22, Keycloak and Docker in stage 1. Kafka, Protobuf and Debezium in stage 2. OpenTelemetry and k6 in stage 3. Kubernetes, Istio and OpenTofu in stage 4.

## Documentation

- [Vision](docs/product/vision.md)
- [Architecture](docs/architecture/overview.md)
- [Roadmap](docs/planning/roadmap.md)
- [Progress](docs/planning/progress.md)
- [Engineering standards](docs/engineering/standards.md)
- [All documents](docs/README.md)

## About the name

*Butaca* is Spanish for a theatre seat.

## Licence

[MIT](LICENSE)
