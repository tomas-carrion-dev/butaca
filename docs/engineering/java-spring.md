# Java and Spring guide

Read before touching `backend/`. It adds to [`standards.md`](standards.md) and does not repeat it.

## Versions

Checked against official registries on 2026-12-24. Spring Boot's dependency management decides the version of everything it covers; do not override it.

| Component | Version | Note |
|---|---|---|
| Java | 25 LTS | No preview features |
| Maven | 3.9 or 3.10, pinned by the wrapper | |
| Spring Boot | 4.2.1 | Supports Java 17 to 27 |
| Spring Cloud | 2026.0.1 | Built on Spring Boot 4.2.1. Needed from stage 2 |
| Spring Modulith | 2.2.0 | Built on Spring Boot 4.2.0 |
| Resilience4j | 2.4.0 | Version used by Spring Cloud Circuit Breaker. Needed from stage 2 |
| springdoc-openapi | 3.3.1 | Built on Spring Boot 4.2.0 |
| ArchUnit | 1.5.1 | Called from plain JUnit tests, without its JUnit module |
| Testcontainers | 2.0.5 | Managed by Boot |
| PostgreSQL | 18 | 19 was released on 2026-11-19. Wait for Debezium support to be confirmed |

## Module layout

```text
com.butaca.core.booking
├── api/              public: queries and types for other modules
├── domain/           plain Java: aggregates, value objects, policies
├── application/      use cases, transactions, ports
└── infrastructure/   HTTP controllers, SQL, listeners, clients
```

- Every direct subpackage of `com.butaca.core` is a module. `com.butaca.shared` and `com.butaca.contracts` stay outside, so they are not taken for modules.
- Only `api` is visible to other modules. Expose it with `@NamedInterface` in its `package-info.java`.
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

## Events in stage 1

- Publish with `ApplicationEventPublisher` in the same transaction as the state change. The Modulith registry persists the publication.
- Delivery is at least once, so listeners are idempotent.
- `@ApplicationModuleListener` opens a transaction around the whole method. **Do not use it when the listener calls a provider.** Use `@Async` with `@TransactionalEventListener`, and open short transactions before and after the call.
- Enable `spring.modulith.events.republish-outstanding-events-on-restart`.

## HTTP

- Paths are plural nouns under `/api/v1`.
- `POST` operations that create orders require `Idempotency-Key`.
- Long operations return `202 Accepted` and a status resource.
- `409` for a business conflict, `422` for a rule violation, `429` with `Retry-After` for limits.
- The OpenAPI file is generated and committed as a snapshot. CI fails if it differs from the code.
