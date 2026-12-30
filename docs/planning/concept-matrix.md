# Concept matrix

The 93 concepts this project demonstrates, with their place and state. Update a row in the same PR that changes it.

**Status:** *Planned* → *In progress* → *Done*. *Done* requires a link to the code or to the measurement. For a concept that was compared and not used, the link is to the code used instead, and the ADR has the comparison. A dash in ADR means that the decision is pending or does not need one. *Later* in Stage means [without a date](roadmap.md#left-for-later).

If a concept has no real problem to solve here, implement the smallest honest version or write a comparison in an ADR. Never force it into the purchase path.

## Architecture

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| Monolith | First version, modular | 1 | Done | [`core`](../../backend/core), [`ModulesTest`](../../backend/core/src/test/java/com/butaca/core/ModulesTest.java) | [0001](../adr/0001-modular-monolith-first.md) |
| Microservices | Four services in stage 2, Waiting Room in stage 3 | 2 and 3 | Planned | — | [0012](../adr/0012-four-services-one-database-server.md) |
| Event-Driven Architecture | Domain events; on Kafka from stage 2. Missing: the ones of the purchase | 2 | In progress | [`CatalogConfiguration`](../../backend/core/src/main/java/com/butaca/core/catalog/infrastructure/CatalogConfiguration.java), [`BookingConfiguration`](../../backend/core/src/main/java/com/butaca/core/booking/infrastructure/BookingConfiguration.java) | [0006](../adr/0006-events-in-process-first.md), [0013](../adr/0013-messages-through-kafka.md) |
| DDD, ubiquitous language, Bounded Context | Modules and [glossary](../product/glossary.md) | 1 | Done | [`core`](../../backend/core) | [0001](../adr/0001-modular-monolith-first.md) |
| Context Mapping: Partnership, Customer-Supplier, Shared Kernel, Anti-Corruption Layer | Context map | 1 and 2 | In progress | [`shared-kernel`](../../backend/shared-kernel), [`contracts`](../../backend/contracts) | [0001](../adr/0001-modular-monolith-first.md) |

## Communication and traffic

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| API Gateway | Single entry, authentication and limits. Nginx does the routing meanwhile | Later | Planned | — | [0012](../adr/0012-four-services-one-database-server.md) |
| Backend for Frontend | Buyer and organizer | Later | Planned | — | [0012](../adr/0012-four-services-one-database-server.md) |
| Reverse Proxy | Nginx in front of the website and the API | 1 | Done | [`nginx`](../../infra/nginx) | — |
| Forward Proxy | Allow list for outgoing Payments calls | 4 | Planned | — | — |
| Round Robin | Starting point of the balancing comparison | 3 | Planned | — | — |
| Weighted Round Robin | Canary traffic split | 4 | Planned | — | — |
| Least Connections | Long SSE connections of Waiting Room | 3 | Planned | — | — |
| IP Hash | Measured comparison with Least Connections, and its limits behind NAT | 3 | Planned | — | — |
| Client-side Service Discovery | Spring Cloud LoadBalancer with a registry, smallest useful version | Later | Planned | — | — |
| Server-side Service Discovery | Kubernetes Services | 4 | Planned | — | — |
| Sidecar and Service Mesh | Istio | 4 | Planned | — | — |
| API Composition | "My purchases" in the buyer BFF | Later | Planned | — | — |
| Message queues and Pub/Sub | Commands and events. Missing: the messages of the purchase | 2 | In progress | [`messaging`](../../backend/messaging) | [0013](../adr/0013-messages-through-kafka.md) |
| Contract versioning and Tolerant Reader | JSON messages, with a stored example of each one that must still be read. Missing: the ones of the purchase | 2 | In progress | [`StoredExamplesTest`](../../backend/contracts/src/test/java/com/butaca/contracts/StoredExamplesTest.java), [`MessageExamplesTest`](../../backend/core/src/test/java/com/butaca/core/MessageExamplesTest.java) | [0013](../adr/0013-messages-through-kafka.md) |

## Data

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| Database per Service | One database and credentials per service, in one server | 2 | Planned | — | [0012](../adr/0012-four-services-one-database-server.md) |
| Orchestrated saga and compensating actions | Purchase. In process in stage 1, on Kafka in stage 2 | 1 and 2 | In progress | [`OrderState`](../../backend/core/src/main/java/com/butaca/core/booking/domain/OrderState.java), [`ApplyOrderMessage`](../../backend/core/src/main/java/com/butaca/core/booking/application/ApplyOrderMessage.java), [`ApplyOrderDeadlines`](../../backend/core/src/main/java/com/butaca/core/booking/application/ApplyOrderDeadlines.java) | [0003](../adr/0003-own-order-process.md) |
| Choreographed saga | Show cancellation | Later | Planned | — | [0003](../adr/0003-own-order-process.md) |
| Eventual consistency | Between services: a published show goes on sale when its message reaches Booking. Missing: two services | 2 | In progress | [`CatalogThroughKafkaTest`](../../backend/core/src/test/java/com/butaca/core/booking/CatalogThroughKafkaTest.java) | [0013](../adr/0013-messages-through-kafka.md) |
| Transactional Outbox and CDC | All producers, with the event registry of Spring Modulith. CDC with Debezium is for later. Missing: the messages of the purchase | 2 and later | In progress | [`OutgoingRoutes`](../../backend/messaging/src/main/java/com/butaca/messaging/OutgoingRoutes.java), [`FailedMessagesJob`](../../backend/messaging/src/main/java/com/butaca/messaging/FailedMessagesJob.java) | [0013](../adr/0013-messages-through-kafka.md) |
| CQRS and materialized views | Organizer sales in stage 3. The copy of the availability in Catalog is for later | 3 and later | Planned | — | — |
| Sharding | Booking by `showId`, with 2 shards | 5 | Planned | — | — |

## Resilience

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| Circuit Breaker, bulkhead and fallback | The concurrency limit in stage 1; one circuit and one limit per provider, with the second one | 1 and later | In progress | [`ProviderTurns`](../../backend/core/src/main/java/com/butaca/core/payments/application/ProviderTurns.java) | [0005](../adr/0005-payment-outcomes-and-fallback.md) |
| Retry with exponential backoff and jitter | Idempotent operations only | 1 and 2 | In progress | [`ReconcileAttempts`](../../backend/core/src/main/java/com/butaca/core/payments/application/ReconcileAttempts.java), [`JdbcPayments`](../../backend/core/src/main/java/com/butaca/core/payments/infrastructure/JdbcPayments.java), [`FailedMessagesJob`](../../backend/messaging/src/main/java/com/butaca/messaging/FailedMessagesJob.java) (growing wait and a limit for each run, without jitter) | — |
| Timeouts and deadlines | Time budget for the purchase | 2 | Planned | — | — |
| Rate limit, Fixed Window | Public queries | 3 | Planned | — | — |
| Rate limit, Sliding Window | Purchase attempts per user | 3 | Planned | — | — |
| Load shedding | Waiting Room and the services drop the least critical work first | 3 | Planned | — | — |
| Startup, liveness and readiness health checks | All services; liveness does not depend on the database. Missing: startup and liveness | 2 and 4 | In progress | [`application.yaml`](../../backend/core/src/main/resources/application.yaml), [`compose.yaml`](../../infra/compose.yaml) | — |
| Dead-Letter Queue | All consumers. Missing: the ones of the purchase | 2 | In progress | [`FailedDeliveries`](../../backend/messaging/src/main/java/com/butaca/messaging/FailedDeliveries.java), [`ReturnFailedMessages`](../../backend/messaging/src/main/java/com/butaca/messaging/ReturnFailedMessages.java) | [0013](../adr/0013-messages-through-kafka.md) |
| Redundancy and replication | 3 brokers and a PostgreSQL replica | 4 | Planned | — | — |
| Idempotency | Holds, orders, payments, webhooks and consumers | 1 and 2 | In progress | [`PlaceHold`](../../backend/core/src/main/java/com/butaca/core/booking/application/PlaceHold.java), [`StartOrder`](../../backend/core/src/main/java/com/butaca/core/booking/application/StartOrder.java), [`IssueTickets`](../../backend/core/src/main/java/com/butaca/core/ticketing/application/IssueTickets.java), [`ProcessOperation`](../../backend/provider-simulator/src/main/java/com/butaca/provider/application/ProcessOperation.java), [`FulfilCommand`](../../backend/core/src/main/java/com/butaca/core/payments/application/FulfilCommand.java) | [0005](../adr/0005-payment-outcomes-and-fallback.md) |
| Graceful shutdown | Finishes or returns work in progress | 2 | Done | [`WorkInProgress`](../../backend/messaging/src/main/java/com/butaca/messaging/WorkInProgress.java), [`StopAndStartTest`](../../backend/messaging/src/test/java/com/butaca/messaging/StopAndStartTest.java) | — |
| Chaos testing | Random purchases with failures and restarts in stage 1; Toxiproxy in Compose, then pod failures | 1, 3 and 4 | In progress | [`RandomPurchasesTest`](../../backend/core/src/test/java/com/butaca/core/invariants/RandomPurchasesTest.java) | — |

## Scalability

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| Vertical scaling | Measured experiment on PostgreSQL or Booking | 3 | Planned | — | — |
| Horizontal scaling | Ticketing and Waiting Room replicas | 3 and 4 | Planned | — | — |
| Elasticity and autoscaling | By CPU and by Kafka lag | 4 | Planned | — | — |

## Security

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| OAuth2 / OIDC | Keycloak, with one role per actor | 1 | Done | [`keycloak`](../../infra/keycloak), [`SecurityConfiguration`](../../backend/web/src/main/java/com/butaca/web/SecurityConfiguration.java), [`auth`](../../frontend/src/app/core/auth) | [0008](../adr/0008-browser-authentication.md) |
| Zero Trust | Every service validates the token; deny by default in Kubernetes | 2 and 4 | Planned | — | — |
| mTLS | Between services, through Istio | 4 | Planned | — | — |
| Secret management | Outside the repo | 1 and 4 | In progress | [`secrets`](../../infra/secrets) | [0010](../adr/0010-secrets-and-public-repository.md) |

## Docker

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| Containers, volumes, Docker Network and Docker Compose | Local environment with separate networks | 1 | Done | [`compose.yaml`](../../infra/compose.yaml) | — |
| Layer cache, multi-stage build and distroless | Java images | 1 | Done | [`Dockerfile`](../../backend/Dockerfile) | — |
| Dynamic configuration with `envsubst` | Nginx image that serves Angular | 1 | Done | [`website.conf.template`](../../infra/nginx/website.conf.template) | — |

## Observability

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| Structured logs and log levels | All services, without personal or payment data | 1 | Done | [`CorrelationFilter`](../../backend/web/src/main/java/com/butaca/web/CorrelationFilter.java), [`Dockerfile`](../../backend/Dockerfile) | — |
| Counter | Orders by result | 3 | Planned | — | — |
| UpDownCounter | Active holds | 3 | Planned | — | — |
| Gauge | Available stock and consumer lag | 3 | Planned | — | — |
| Histogram | Purchase latency | 3 | Planned | — | — |
| Distributed traces, spans and trace-id correlation | From click to QR code | Later | Planned | — | — |
| OpenTelemetry instrumentation | Metrics of the backend and the frontend. Traces are for later | 3 and later | Planned | — | — |
| Four Golden Signals | One dashboard per service | 3 | Planned | — | — |
| SLI / SLO and error budgets | Successful purchases, without legitimate rejections or sold-out shows | 3 | Planned | — | — |

## CI/CD

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| Continuous integration and pipeline | Every PR | 1 | Done | [`ci.yml`](../../.github/workflows/ci.yml) | [0002](../adr/0002-monorepo-with-maven.md) |
| Code coverage, SAST and quality gates | They block the merge | 1 | Done | [`ci.yml`](../../.github/workflows/ci.yml) | — |
| Git Flow and SemVer | Whole repo, from its first version | 1 | Done | [`release.yml`](../../.github/workflows/release.yml), [`v0.1.0`](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.1.0) | [0009](../adr/0009-git-flow-and-build-once.md), [0014](../adr/0014-one-version-per-phase.md) |
| Immutable artifact | Built once and promoted by digest | 1 | Done | [`release.yml`](../../.github/workflows/release.yml), [`v0.1.0`](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.1.0) | [0009](../adr/0009-git-flow-and-build-once.md) |
| Continuous delivery | Versions ready to publish | 1 | Done | [`release.yml`](../../.github/workflows/release.yml), [`v0.1.0`](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.1.0) | [0009](../adr/0009-git-flow-and-build-once.md) |
| Continuous deployment | From `develop` to staging | 3 | Planned | — | [0009](../adr/0009-git-flow-and-build-once.md) |
| Infrastructure as code and immutable infrastructure | OpenTofu and Helm, without manual changes | 4 | Planned | — | — |

## Deployment strategies

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| Rolling Update | Catalog | 4 | Planned | — | — |
| Blue-Green | Frontend | 4 | Planned | — | — |
| Canary and automatic rollback | Payments | 4 | Planned | — | — |
| Feature Flags | Resale | 5 | Planned | — | — |
| A/B Testing | Two checkout variants | 5 | Planned | — | — |
| Shadow Deployment | New bot detector in Waiting Room, without side effects | 5 | Planned | — | — |

## Frontend

| Concept | Where | Stage | Status | Code | ADR |
|---|---|---|---|---|---|
| SPA and standalone architecture | Whole application | 1 | Done | [`app.config.ts`](../../frontend/src/app/app.config.ts), [`app.routes.ts`](../../frontend/src/app/app.routes.ts) | — |
| Data binding, `@Input` and `@Output` | Seat map and cards. `input()` and `output()` in the code, and the decorators only in the comparison | 1 | Done | [`seat-map.ts`](../../frontend/src/app/features/checkout/seat-map/seat-map.ts), [`seat-row.ts`](../../frontend/src/app/features/checkout/seat-map/seat-row.ts) | [0011](../adr/0011-angular-alternatives-not-used.md) |
| Shared service and lifecycle hooks | The session, and the reader of codes, which stops when its page closes. In stage 3, opening and closing the SSE stream | 1 and 3 | In progress | [`session.ts`](../../frontend/src/app/core/auth/session.ts), [`code-reader.ts`](../../frontend/src/app/features/check-in/code-reader.ts) | — |
| Service scopes | Root and component. Missing: one provided by a route. No flow has needed it yet | 1 | In progress | [`device.ts`](../../frontend/src/app/features/check-in/device.ts), [`code-reader.ts`](../../frontend/src/app/features/check-in/code-reader.ts) | — |
| `InjectionToken` with `useValue` | API configuration. Compared, not used: the address is relative | 1 | Done | [`show-queries.ts`](../../frontend/src/app/core/api/show-queries.ts), [`user-manager.ts`](../../frontend/src/app/core/auth/user-manager.ts) | [0011](../adr/0011-angular-alternatives-not-used.md) |
| `useClass` and `useExisting` | Telemetry implementations and their alias | 3 | Planned | — | — |
| `useFactory` | Real or simulated live client | 3 | Planned | — | — |
| Observables and RxJS operators | Search in stage 1; queue position and reconnection in stage 3 | 1 and 3 | In progress | [`show-list-page.ts`](../../frontend/src/app/features/shows/show-list-page.ts), [`order-progress.ts`](../../frontend/src/app/features/checkout/order-progress.ts), [`purchases.ts`](../../frontend/src/app/features/checkout/purchases.ts) | — |
| Subject as an event bus | Interface notifications. Compared, not used: signals and `output()` are enough | 1 | Done | [`seats-form.ts`](../../frontend/src/app/features/checkout/seat-map/seats-form.ts) | [0011](../adr/0011-angular-alternatives-not-used.md) |
| BehaviorSubject and `asObservable()` | State of the live connection | 3 | Planned | — | — |
| `signal`, `computed` and `effect` | Cart, total and countdown | 1 | Done | [`hold-clock.ts`](../../frontend/src/app/features/checkout/hold-clock.ts), [`pay-form.ts`](../../frontend/src/app/features/checkout/pay-form.ts) | — |
| `linkedSignal` | Pages of a list, which start again with another search, and the search field that follows the address. Resets the seats when the section changes | 1 | Done | [`paged-list.ts`](../../frontend/src/app/core/api/paged-list.ts), [`quantity-form.ts`](../../frontend/src/app/features/checkout/quantity-form.ts), [`seat-selection.ts`](../../frontend/src/app/features/checkout/seat-map/seat-selection.ts) | — |
| `toSignal` and `toObservable` | Search field in stage 1; bridge between the SSE stream and the view in stage 3 | 1 and 3 | In progress | [`show-list-page.ts`](../../frontend/src/app/features/shows/show-list-page.ts), [`order-progress.ts`](../../frontend/src/app/features/checkout/order-progress.ts) | — |
| Immutable updates, OnPush and zoneless | Whole application. The last two are the defaults of Angular 22 | 1 | Done | [`seat-selection.ts`](../../frontend/src/app/features/checkout/seat-map/seat-selection.ts), [`package.json`](../../frontend/package.json) without `zone.js` | — |
| Signal Forms and `validate` | Attendee data | 1 | Done | [`attendees.ts`](../../frontend/src/app/features/checkout/attendees.ts) | — |
| `validateTree` | Prevents repeated attendees in an order | 1 | Done | [`attendees.ts`](../../frontend/src/app/features/checkout/attendees.ts) | — |
| `validateHttp` | Purchase limit per buyer | 1 | Done | [`quantity-rules.ts`](../../frontend/src/app/features/checkout/quantity-rules.ts) | — |
| `httpResource` | Catalog reads | 1 | Done | [`show-queries.ts`](../../frontend/src/app/core/api/show-queries.ts) | — |
| `resource` and `rxResource` | QR code generation and Observable-based data | 1 and 3 | In progress | [`ticket-code.ts`](../../frontend/src/app/features/tickets/ticket-code.ts) | — |
| Functional HTTP interceptors | Token. Missing: errors, trace and idempotency key. Today each request that needs the key adds it in [`purchases.ts`](../../frontend/src/app/features/checkout/purchases.ts) | 1 | In progress | [`auth-interceptor.ts`](../../frontend/src/app/core/auth/auth-interceptor.ts) | [0008](../adr/0008-browser-authentication.md) |
| Functional guards | Session and role; valid admission in stage 3 | 1 and 3 | In progress | [`guards.ts`](../../frontend/src/app/core/auth/guards.ts), [`app.routes.ts`](../../frontend/src/app/app.routes.ts) | [0008](../adr/0008-browser-authentication.md) |
| `@defer` | Seat map and lab charts | 1 and 3 | In progress | [`seats-form.html`](../../frontend/src/app/features/checkout/seat-map/seats-form.html) | — |
| Lazy loading with `loadComponent` | Every page | 1 and 3 | In progress | [`app.routes.ts`](../../frontend/src/app/app.routes.ts) | — |
