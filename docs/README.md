# Documentation

Each fact lives in one file; the others link to it. If two files disagree, fix the wrong one in the same PR.

**Status:** see [progress](planning/progress.md).

## Where to start

| You want to | Read |
|---|---|
| Understand the project in a minute | [Vision](product/vision.md) |
| Prepare an interview or a review | [Architecture](architecture/overview.md), [flows](architecture/flows.md), [ADRs](adr/README.md) |
| Write code | [Standards](engineering/standards.md), then the area guide and your [task](planning/stage-2.md) |
| Resume work, or see what is done | [Progress](planning/progress.md) |
| Know what comes next | [Roadmap](planning/roadmap.md) |

## Product

- [`vision.md`](product/vision.md): problem, actors, scope and verifiable promise.
- [`glossary.md`](product/glossary.md): the only valid names.
- [`design.md`](product/design.md): visual direction, tokens and when to use each component.

## Architecture

- [`overview.md`](architecture/overview.md): context map, C4 diagrams and evolution by stage.
- [`flows.md`](architecture/flows.md): holds, orders, payments, cancellation, check-in and queue.
- [`contracts.md`](architecture/contracts.md): HTTP API, messages, topics and versioning.
- [`invariants.md`](architecture/invariants.md): the rules that never break, and the tests that prove them.

## Engineering

- [`standards.md`](engineering/standards.md): **mandatory for every change**.
- [`java-spring.md`](engineering/java-spring.md): backend.
- [`angular.md`](engineering/angular.md): frontend.
- [`data-messaging.md`](engineering/data-messaging.md): SQL, migrations and Kafka.
- [`performance.md`](engineering/performance.md): method, targets and hot paths.
- [`testing.md`](engineering/testing.md): levels, concurrency and failures.
- [`infra/README.md`](../infra/README.md): local environment, its accounts and its design.

## Planning

- [`progress.md`](planning/progress.md): current state, open items and log.
- [`roadmap.md`](planning/roadmap.md): stages, exit criteria and what to reduce.
- [`stage-2.md`](planning/stage-2.md): detailed backlog of the current stage.
- [`stage-1.md`](planning/stage-1.md): backlog of stage 1, finished, with its evidence.
- [`concept-matrix.md`](planning/concept-matrix.md): concepts, status and evidence.
- [`load-testing.md`](planning/load-testing.md): limits that protect the computer.
- [`risks.md`](planning/risks.md): risks, warning signs and mitigation.

## Decisions

- [`adr/`](adr/README.md): accepted, proposed and pending decisions.
