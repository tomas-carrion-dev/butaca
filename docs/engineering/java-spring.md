# Java and Spring guide

Read before touching `backend/`. It adds to [`standards.md`](standards.md) and does not repeat it.

## Versions

Checked against official registries on 2026-12-24, and the ones of Kafka on 2026-12-29. Spring Boot's dependency management decides the version of everything it covers; do not override it.

| Component | Version | Note |
|---|---|---|
| Java | 25 LTS | No preview features |
| Maven | 3.9 or 3.10, pinned by the wrapper | |
| Spring Boot | 4.2.1 | Supports Java 17 to 27 |
| Spring Cloud | 2026.0.1 | Built on Spring Boot 4.2.1. Not used yet: the circuit breaker is [for later](../planning/roadmap.md#left-for-later) |
| Spring Modulith | 2.2.0 | Built on Spring Boot 4.2.0. From stage 2, also its `spring-modulith-events-kafka` |
| Spring for Apache Kafka | 4.2.1 | Managed by Boot. From stage 2 |
| Apache Kafka | 4.4.0 | The client is managed by Boot. The image is `apache/kafka:4.4.0`, and in the tests of `core` `apache/kafka-native:4.4.0`. From stage 2 |
| Resilience4j | 2.4.0 | Version used by Spring Cloud Circuit Breaker. Not used yet, for the same reason |
| springdoc-openapi | 3.3.1 | Built on Spring Boot 4.2.0. Only for tests: the application never publishes its documentation |
| ArchUnit | 1.5.1 | Called from plain JUnit tests, without its JUnit module. Also at runtime, where Modulith uses it to find the modules |
| Testcontainers | 2.0.5 | Managed by Boot |
| PostgreSQL | 18 | 19 was released on 2026-11-19. Moving to it is an [open item](../planning/progress.md#open-items) |

## Module layout

```text
com.butaca.core.booking
├── api/              public: queries and types for other modules. Only if one needs them
├── domain/           plain Java: aggregates, value objects, policies
├── application/      use cases, transactions, ports
└── infrastructure/   SQL, listeners, clients
    └── http/         controllers and their request and response types
```

- Every direct subpackage of `com.butaca.core` is a module. `com.butaca.shared`, `com.butaca.contracts`, `com.butaca.messaging` and `com.butaca.web` stay outside, so they are not taken for modules.
- The root package only has the class that starts the application. What every API needs once is in [`backend/web`](#the-web-module).
- Only `api` is visible to other modules. In stage 1 no module has it, because they only exchange messages. Expose it with `@NamedInterface` in its `package-info.java`.
- Each module lists its `allowedDependencies`. The list starts empty; adding an entry is a design decision to justify in the PR.
- Messages between modules live in `backend/contracts`, never in a module's `api`. Two modules that answer each other would otherwise form a cycle.
- A small module may merge `application` and `domain`. Do not create empty layers.
- Use cases are named by intent: `PlaceHold`, `StartOrder`, `CheckInTicket`.

## Architecture tests

- The rules are in `ArchitectureRules`. Each one has a deliberate violation in the `architecturefixtures` test package.
- A new rule needs its own violation. Otherwise a rule that matches nothing would always pass.
- Never relax a rule to make code compile. Fix the code or discuss an ADR.

## Language

- Records for values, commands, events and DTOs.
- Sealed interfaces plus exhaustive `switch` for states and outcomes. Do not add a `default` branch: the compiler must flag a new state.
- `Optional` only as a return type.
- Return immutable collections.
- Null is never a valid argument. Packages are annotated with JSpecify `@NullMarked`.

## Spring

- Constructor injection, without `@Autowired`.
- `@Transactional` only on application use cases. Never on controllers or repositories.
- Configuration through validated `@ConfigurationProperties` records. No scattered `@Value`.
- Controllers translate and delegate. They hold no logic and never return domain objects.
- Use `RestClient` with explicit timeouts for outgoing calls.
- Annotated proxies do not apply to calls within the same class. Do not depend on self-invocation.

## Virtual threads

- Enabled for request handling and listeners.
- They remove the thread limit, not the database limit. Use the connection pool or a semaphore as the real bound.
- Never pool virtual threads.
- Avoid large `ThreadLocal` values.

## Persistence

The reasons are in [ADR 0007](../adr/0007-persistence-per-module.md).

- **Catalog** uses Spring Data JPA. Entities live in `infrastructure`. Associations are lazy and fetched explicitly. `spring.jpa.open-in-view=false`.
- **Booking, Payments and Ticketing** use `JdbcClient` with explicit SQL.
- One schema and one migration folder per module: `db/migration/<module>`. Spring Modulith runs them with a separate history table per module.
- No foreign keys across schemas. Store the identifier only.
- `V1` of each module only creates its schema, so its first tables go in `V2`. The event registry belongs to the root folder, `db/migration/__root`.
- The JVM runs in UTC, set in `main` and in Surefire. The driver sends the JVM's zone when it connects, and PostgreSQL rejects old aliases such as `America/Buenos_Aires`.
- Connections have statement and lock timeouts. A migration that needs more time uses `SET LOCAL`. One that runs outside a transaction, such as `CREATE INDEX CONCURRENTLY`, uses `SET` and then `RESET`: there `SET LOCAL` only warns.
- A `@SpringBootTest` or `@ApplicationModuleTest` imports `PostgresTestConfiguration`: one container per Spring context. If it sends or receives messages, it also has [`@KafkaTest`](testing.md#tests-with-kafka).

## Events

How messages travel through Kafka, from stage 2, is in [`data-messaging.md`](data-messaging.md#sending-from-stage-2). Publishing does not change: the adapter does the same, and the registry sends the message to Kafka. What a service sends and receives is declared [in its configuration](data-messaging.md#the-messaging-module).

- Publish with `ApplicationEventPublisher` in the same transaction as the state change. The Modulith registry persists the publication.
- Delivery is at least once, so listeners are idempotent.
- `@ApplicationModuleListener` opens a transaction around the whole method. **Never call a provider from it, or from a handler of Kafka.** Save the attempt in a short transaction and call from another thread, as `CallInTurn` does. Give it the `applicationTaskExecutor` by name: there are two beans of that type.
- `backend/messaging` delivers the unfinished ones when the service starts, and the failed ones while it runs. It also [waits for the listeners](data-messaging.md#the-messaging-module) when the service stops.
- `backend/messaging` also carries the correlation id to the thread of an asynchronous listener, so its logs have it.
- A completed publication is deleted (`completion-mode: delete`), because `AuthorizePayment` carries the payment token. An unfinished one stays until its listener succeeds.

## The web module

`backend/web` has what every service with an API needs once: the token of Keycloak, the current account, the errors and the correlation id. A service only adds the dependency. One without an API ignores it.

The rest stays in the configuration of each service, as in the one of `core`:

- `issuer-uri` and `audiences`. Without an audience, the service does not start.
- `spring.web.locale: en` and `locale-resolver: fixed`, so the validation messages are always in English.
- `ExceptionHandlerExceptionResolver` at `INFO`. At `DEBUG` it writes the rejected values, such as a name or a payment token.

Each module declares who can call its endpoints, in its `infrastructure`:

```java
@Bean
Permissions ticketingEndpoints() {
    return Permissions.of(
            only(BUYER, GET, "/api/v1/tickets", "/api/v1/tickets/{ticketId}/credential"),
            only(GATE_STAFF, POST, "/api/v1/check-ins"));
}
```

- What nobody declares is rejected: `401` without an account and `403` with any role. A service that declares nothing rejects everything.
- A request has to meet every rule that matches it, so a module cannot open what another one declares. Wildcards are not accepted.
- `/actuator/health/readiness` is open for every service, without an account. The rest of Actuator is rejected.
- A new endpoint also goes, by hand, in the table of `PermissionsTest` in `core`.
- `ValidationProblem` is public only to describe the API. A module that needs the same answer has its own type.

## HTTP

- Paths are plural nouns under `/api/v1`.
- `POST` operations that create holds or orders require `Idempotency-Key`.
- Long operations return `202 Accepted` and a status resource.
- `409` for a business conflict, `422` for a rule violation, `429` with `Retry-After` for limits.
- A controller that needs the current account declares a `BuyerId` or `OrganizerId` parameter. Never read an account from the path, the query or the body.
- Validate requests with annotations on their types. `ApiErrorHandler` turns every error into Problem Details.
- The errors of a module are records in its `<Module>Problems`, one per `type`. A controller declares the ones it answers with `@ApiResponse`, and then also its successful response: springdoc stops adding it.
- A type with personal data, a payment token or the content of a QR code leaves it out of its `toString`.
- Records of the API have unique names across modules, because the OpenAPI file has one schema per name. A field is required unless it is `@Nullable`.
- The OpenAPI file is generated and committed in `backend/contracts/openapi`. CI fails if it differs from the code. After a deliberate change, update it with the command in [`AGENTS.md`](../../AGENTS.md).
- Each response type has a test that compares its JSON with the snapshot. The snapshot comes from the types, and Jackson may write something else.
