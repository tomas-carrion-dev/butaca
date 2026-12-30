# Butaca

**One seat, one holder.** A ticketing platform for high-demand shows, with a fair virtual queue, payment, QR admission and official resale.

When a popular show goes on sale, sites go down, seats are sold twice and people are charged without getting a ticket. Butaca is built around preventing that. Its goal is no overselling and no duplicate charges, even when parts of the system fail, with automated tests that prove it.

> **Portfolio project.** It is not a commercial service, is not related to any company and never handles real money.

## Status

**A buyer can complete a purchase.** Stage 1 is finished, and [each exit criterion has its evidence](docs/planning/stage-1.md#s1-25-stage-close). In stage 2, [`v0.2.0`](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.2.0) sends every message between the modules through Kafka, still in one program. The next step is to split it into four services. Performance under load has not been measured: that is part of stage 3.

| Works today | Planned |
|---|---|
| **For buyers:** search shows, choose numbered seats on a map or places without a number, pay with a test card, and see their tickets with QR codes. **At the door:** check the tickets. **For organizers:** create and publish shows, only with the [API](backend/contracts/openapi/butaca-v1.json). **Behind:** a modular backend on PostgreSQL and Kafka that finishes interrupted purchases, a payment provider simulator that fails on request, and [everything in containers](infra/README.md) with one command | The virtual queue, the resale and the other stages |

| Stage | Result | State |
|---|---|---|
| 1. Modular monolith | A full purchase, safe under concurrency | Finished |
| 2. Events and microservices | The rules hold when any service fails | [In progress](docs/planning/stage-2.md) |
| 3. Observability and lab | Live failure scenarios and measured results | Planned |
| 4. Kubernetes | A faulty release rolls back on its own | Planned |
| 5. Extras | Resale, sharding and experiments | Planned |

## Run it

It needs Docker with Compose. From the root of the repo:

```shell
docker compose -f infra/compose.yaml up -d --wait
```

The first time it builds the images, so it takes some minutes. Then open `http://localhost:8090`. The accounts and their password are in [`infra/README.md`](infra/README.md).

To run a [published version](https://github.com/tomas-carrion-dev/butaca/releases) without building anything, follow [these steps](infra/README.md#run-a-published-version).

## What makes it interesting

- **Strict rules.** Eight [invariants](docs/architecture/invariants.md), each with its guarantee and the tests that must prove it.
- **Honest failure handling.** A payment timeout is an unknown result, not a failure. [See how it is resolved](docs/architecture/flows.md#4-unknown-payment-outcome).
- **Reasons, not fashion.** Every important choice has a [decision record](docs/adr/README.md), including rejected options.
- **Lab mode, planned.** Pick a scenario, such as a payment outage, and watch the system respond live.

## Planned stack

Java 25, Spring Boot 4.2, Spring Modulith, PostgreSQL, Angular 22, Keycloak and Docker in stage 1. Kafka in stage 2. OpenTelemetry and k6 in stage 3. Kubernetes, Istio and OpenTofu in stage 4.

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
