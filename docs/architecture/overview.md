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
| **Catalog** | Shows, sections, prices, sales policy, public queries | Shows; from stage 2, a read-only projection of availability |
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

Modules exchange commands and events through a persisted in-process registry, so the purchase already works asynchronously. Stage 2 changes the transport, not the model. See [ADR 0006](../adr/0006-events-in-process-first.md).

### Stages 2 and 3: extracted services

```mermaid
flowchart TB
    browser[Angular SPA] --> nginx[Nginx]
    nginx --> gateway[API Gateway]
    gateway --> buyerbff[Buyer BFF]
    gateway --> orgbff[Organizer BFF<br/>stage 3]
    gateway --> waiting[Waiting Room<br/>stage 3]
    buyerbff --> core[Core<br/>Catalog and Booking]
    buyerbff --> ticketing[Ticketing]
    orgbff --> core
    orgbff --> ticketing
    core --> coredb[(Core DB)]
    ticketing --> ticketdb[(Ticketing DB)]
    payments[Payments] --> paydb[(Payments DB)]
    waiting --> valkey[(Valkey)]
    coredb & ticketdb & paydb -->|change data capture| debezium[Debezium]
    debezium --> kafka[[Kafka]]
    kafka --> core
    kafka --> payments
    kafka --> ticketing
    kafka --> waiting
    payments --> simA[Provider A]
    payments --> simB[Provider B]
```

- Payments and Ticketing leave first. Payments has a different failure profile, because it depends on slow external systems. Ticketing has a different load profile, because admission peaks on the day of the show.
- Catalog and Booking stay together until stage 4. They use one database with separate schemas and never query each other's tables.
- Waiting Room starts as a service. It holds many open connections and must protect the rest.

### Stage 4: Kubernetes

Catalog separates from Booking. Client-side discovery is replaced by Kubernetes services, and Istio adds mTLS and traffic splitting. This extraction is measured before and after. The ones of stage 2 are measured in [stage 3](../planning/roadmap.md#stage-3-observability-and-lab).

## Repository layout

```text
backend/
  shared-kernel/           money and identifiers
  core/                    stage 1 monolith; Catalog and Booking from stage 2
  provider-simulator/      independent payment provider with its own ledger
  contracts/               messages: Java records in stage 1, Protobuf from stage 2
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
