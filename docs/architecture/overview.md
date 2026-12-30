# Architecture overview

Diagrams follow the C4 model (context and containers) and use Mermaid flowcharts, because Mermaid's own C4 syntax is still experimental.

## System context

```mermaid
flowchart TB
    buyer([Buyer])
    organizer([Organizer])
    gate([Gate staff])
    visitor([Lab visitor])
    butaca[Butaca<br/>Sells and admits tickets for high-demand shows]
    idp[Keycloak<br/>Identity provider]
    psp[Payment providers<br/>Simulated]

    buyer -->|finds, queues, buys| butaca
    organizer -->|creates shows, sees sales| butaca
    gate -->|scans QR codes| butaca
    visitor -->|runs scenarios| butaca
    butaca -->|authenticates with| idp
    butaca -->|authorizes, captures, refunds| psp
```

## Bounded contexts

| Context | Responsibility | Owns |
|---|---|---|
| **Catalog** | Shows, sections, prices, sales policy, public queries | Shows |
| **Booking** | Holding seats and coordinating the purchase | Sellable inventory, holds, buyer allowance, orders |
| **Payments** | Authorize, capture, void and refund | Payments, attempts, reconciliation with providers |
| **Ticketing** | Issuing, QR codes, admission, resale | Tickets, holders, credentials, check-ins |
| **Waiting Room** | Queue, admission and pace | Queue entries and admission tokens |

**Lab** is a supporting component, not a business context. It starts scenarios and shows results. No business module depends on it.

## Context map

```mermaid
flowchart LR
    catalog[Catalog]
    waiting[Waiting Room]
    booking[Booking]
    payments[Payments]
    ticketing[Ticketing]
    psp[Payment providers]

    catalog -->|Customer-Supplier| booking
    booking -->|Customer-Supplier| ticketing
    payments -->|Customer-Supplier| booking
    waiting <-->|Partnership| booking
    payments -->|Anti-Corruption Layer| psp
```

- **Customer-Supplier** arrows go from supplier to customer. The customer's needs shape the contract.
- **Partnership:** the admission pace depends on Booking's capacity, so both change together.
- **Anti-Corruption Layer:** each provider's model stays inside its adapter.
- **Shared kernel:** money and identifiers only.
- **Published language:** the messages in the `contracts` module. Contexts depend on it, not on each other.

## Evolution

### Stage 1: modular monolith

```mermaid
flowchart TB
    browser[Angular SPA] --> nginx[Nginx<br/>static files and reverse proxy]
    nginx --> core
    nginx --> keycloak[Keycloak]
    subgraph core[Butaca core, one Spring Boot application]
        catalog[catalog]
        booking[booking]
        payments[payments]
        ticketing[ticketing]
    end
    core --> pg[(PostgreSQL<br/>one schema per module)]
    core --> keycloak
    payments --> sim[Provider simulator<br/>own ledger]
```

Modules exchanged commands and events through a persisted in-process registry, so the purchase already worked asynchronously. Stage 2 changes the transport, not the model: every message goes through Kafka, also while the modules are still in `core`. See [ADR 0006](../adr/0006-events-in-process-first.md) and [ADR 0013](../adr/0013-messages-through-kafka.md).

### Stage 2: four services

```mermaid
flowchart TB
    browser[Angular SPA] --> nginx[Nginx<br/>static files and reverse proxy]
    nginx --> catalog[Catalog]
    nginx --> booking[Booking]
    nginx --> ticketing[Ticketing]
    nginx --> keycloak[Keycloak]
    payments[Payments<br/>no web API]
    catalog & booking & payments & ticketing <--> kafka[[Kafka]]
    catalog & booking & payments & ticketing --> pg[(PostgreSQL<br/>one database per service)]
    payments --> sim[Provider simulator<br/>own ledger]
```

Each box from Nginx on is a container. The provider simulator keeps its own database in the same PostgreSQL. Catalog, Booking and Ticketing also read the keys of Keycloak, to validate the tokens. The reasons and the costs are in [ADR 0012](../adr/0012-four-services-one-database-server.md) and [ADR 0013](../adr/0013-messages-through-kafka.md).

### Stage 3: Waiting Room and lab

Waiting Room starts as a service, with Valkey. It holds many open connections and must protect the rest. The versions of stage 2 are measured in [this stage](../planning/roadmap.md#stage-3-observability-and-lab).

### Stage 4: Kubernetes

The same services run in a cluster. Kubernetes finds each one, and Istio adds mTLS and traffic splitting.

## Repository layout

```text
backend/
  shared-kernel/           money and identifiers
  core/                    stage 1 monolith; only Booking at the end of stage 2, with its name
  payments/ ticketing/ catalog/
                           stage 2, one service each
  messaging/               stage 2, sends and receives messages through Kafka
  web/                     stage 2, the token, the permissions and the errors of every API
  provider-simulator/      independent payment provider with its own ledger
  contracts/               messages, as Java records
frontend/                  Angular workspace
infra/                     Compose, Nginx, Keycloak realm
load-tests/                stage 3
docs/
```

## Cross-cutting decisions

| Topic | Decision | Detail |
|---|---|---|
| Consistency | Strong inside a module, eventual between modules | [`flows.md`](flows.md) |
| Browser authentication | Authorization Code with PKCE, tokens in memory | [ADR 0008](../adr/0008-browser-authentication.md) |
| Authorization | Every service validates the token and the ownership | [`contracts.md`](contracts.md) |
| Hosting | **Open.** Decided before stage 3 closes. The API address is configuration, so nothing depends on it | [`roadmap.md`](../planning/roadmap.md) |
