# Engineering standards

Mandatory for every change, written by a person or by an AI agent. Read it before writing code.
Hard limit: 150 lines. Area details live in the guides listed in [`AGENTS.md`](../../AGENTS.md).

**[CI]** means the build fails if the rule is broken. **[Review]** means a reviewer must check it.

## 1. Priorities

When two goals conflict, the higher one wins:

1. The invariants in [`invariants.md`](../architecture/invariants.md).
2. Security and personal data.
3. Simplicity: the smallest design that meets the requirement.
4. Measured performance.
5. Convenience.

## 2. Boundaries and coupling

- A module exposes one public API package. Everything else is internal. [CI: Spring Modulith]
- Modules never share entities or repositories. They talk through a public API or an event. [CI: Spring Modulith]
- Modules never read or write another module's tables. [Review]
- No dependency cycles between modules or packages. [CI: ArchUnit]
- Dependencies point inwards: `infrastructure` → `application` → `domain`. [CI: ArchUnit]
- `domain` contains plain Java. No Spring, persistence, HTTP or messaging imports. [CI: ArchUnit]
- External systems sit behind a port owned by the module that needs them. Their types never leave the adapter. [CI]
- The shared kernel holds money and identifiers only. Adding anything else needs an ADR. [Review]
- Prefer duplicating a few lines across modules over sharing code that couples them. [Review]

## 3. Design

- One reason to change per class. If its description needs an "and", split it. [Review]
- Composition over inheritance. No base classes made to share helpers. [Review]
- No abstraction without a real use today. An interface with one implementation is allowed only for a port. [Review]
- Make invalid states impossible: records, value objects and sealed types instead of flags and nullable fields. [Review]
- Business rules live in the domain, never in controllers, listeners, SQL mappers or components. [Review]
- State changes go through named operations such as `hold.lockForPayment()`. No public setters. [Review]
- Pass dependencies through the constructor. No static mutable state, no service locator. [CI: ArchUnit]
- Inject `Clock` and id generators. Never call `now()` or `randomUUID()` in the domain. [CI: ArchUnit]

## 4. Readable code

- Use the names in [`glossary.md`](../product/glossary.md). One term per concept. [Review]
- Functions do one thing. Aim for under 30 lines and at most 3 levels of nesting. Return early. [CI: lint]
- At most 4 parameters. Beyond that, group them in a record. [CI: lint]
- No boolean parameters that switch behaviour. [Review]
- No generic names: `Manager`, `Helper`, `Util`, `data`, `process`. [Review]
- Comments explain why, never what. Delete dead and commented-out code. [Review]
- No magic numbers. Name constants; make operational values configurable. [Review]
- Formatting is automatic: Spotless for Java, Prettier for the frontend. Never format by hand. [CI]

## 5. Errors

- Validate at the edge: HTTP, messages and configuration. Inside, trust the types. [Review]
- Expected outcomes, such as "sold out" or "card declined", are return values. Exceptions are for the unexpected. [Review]
- Never swallow an exception. Handle it, or add context and let it go up. [CI: lint]
- HTTP errors use Problem Details with a stable `type`. Never expose stack traces or internals. [CI: test]
- A timeout is an **unknown** result, not a failure. Resolve it before acting on it. [Review]

## 6. Data and transactions

- The database enforces what must never break: `CHECK`, `UNIQUE`, `NOT NULL` and foreign keys. [Review]
- Transactions are short and never contain a remote call. [Review]
- Prevent races with atomic conditional updates or row locks, never with read-then-write in memory. [CI: concurrency test]
- Take locks in the documented order: order, hold, buyer allowance, inventory. [Review]
- Every write that can be retried is idempotent. [CI: test]
- Migrations are append-only and compatible with the previous version. [CI]
- Store time in UTC and money as integer minor units plus currency. Never use floating point for money. [CI: ArchUnit]

## 7. Performance

- No N+1 queries. Tests assert the query count on every list endpoint. [CI: test]
- Every list endpoint is paginated and has a maximum page size. [CI: test]
- Every query on a growing table uses an index, and the PR shows its `EXPLAIN`. [Review]
- Select only the columns you use. [Review]
- Every remote call has a connect timeout, a read timeout and a concurrency limit. [Review]
- Queues, pools, caches and retries are always bounded. The only exception is a transient failure of a Kafka consumer: its wait has a maximum, its attempts do not ([ADR 0013](../adr/0013-messages-through-kafka.md)). [Review]
- Add a cache only after measuring, and state its owner, expiry and invalidation. [Review]
- Angular bundles stay within the configured budgets. [CI]
- Optimise with a measurement before and after. The simplest version comes first. [Review]

## 8. Security and privacy

- No secrets, real hostnames, addresses or private infrastructure details in the repo or its history. [CI: secret scan]
- Every endpoint is denied by default and declares its role. [CI: test]
- Check ownership on the server: a buyer reads only their own orders and tickets. [CI: test]
- Parameterised SQL only. [CI: SAST]
- Never log personal data, tokens, QR contents or payment details. [Review]
- A new dependency needs a reason, active maintenance and a compatible licence. [Review]

## 9. Tests

- Each change carries the tests that prove it. A bug fix starts with a failing test. [Review]
- Changes to inventory, payments or tickets include concurrency and failure tests. [CI]
- Test behaviour through public APIs, not private methods or mock call counts. [Review]
- Use a real PostgreSQL or Kafka through Testcontainers. Never an in-memory replacement. [CI]
- No `sleep`. Control the clock or wait for a condition with a limit. [CI: ArchUnit]
- Never delete, skip or weaken a test to get a green build. [Review]

## 10. Observability

- Structured logs with correlation id. `ERROR` means a person must act. [Review]
- Metrics never use unbounded labels such as user or order ids. [Review]
- Every asynchronous path carries the correlation id, and the trace context once there are traces. [CI: test]

## 11. Changes

- One topic per PR. Aim for under 400 changed lines, generated files excluded. [Review]
- Stay inside the files assigned to the task. If you need more, stop and ask. [Review]
- Do not refactor unrelated code in the same PR. [Review]
- A decision that is costly to reverse needs an ADR before the code. [Review]
- Update the affected documentation in the same PR. [Review]

## 12. Definition of done

- [ ] Acceptance criteria met, with a test for each one.
- [ ] Invariants still proven, including under concurrency.
- [ ] No new warnings; all CI checks pass.
- [ ] Error, empty and loading states handled in the interface.
- [ ] Documentation, concept matrix and ADR links updated.
- [ ] The PR explains what changed, why, and the main trade-off.
- [ ] The review of the PR has no open findings. It does not wait for the maintainer.
