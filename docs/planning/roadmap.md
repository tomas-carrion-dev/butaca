# Roadmap

Ordered by dependencies and portfolio value. There are no dates: a stage ends when its exit criteria pass. The next one does not start before that.

**Goal: publish at the end of stage 3, complete.** Stage 3 is not split and nothing is published halfway.

| Stage | Result | Version |
|---|---|---|
| 1. Modular monolith | A full purchase, safe under concurrency | `v0.1.1` |
| 2. Events and microservices | The invariants survive the failure of any service | `v0.2.0`, `v0.3.0` and `v0.4.0` |
| 3. Observability and lab | Lab, measured results, **publication** | `v1.0.0` |
| 4. Kubernetes | Automatic rollback of a faulty canary | `v1.x` |
| 5. Extras | Resale and experiments, each with its own ADR | `v1.x` |

[ADR 0009](../adr/0009-git-flow-and-build-once.md) expected `v0.1.0` at the end of stage 1. The maintainer published it before, so [`v0.1.1`](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.1.1) closes the stage.

## Stage 1: modular monolith

**Scope:** Catalog, Booking, Payments and Ticketing as modules; one simulated provider; login; general admission first and the seat map before closing; purchase limit; QR codes and check-in; Compose, container images, CI and continuous delivery. Details in [`stage-1.md`](stage-1.md).

**Exit criteria**

- A buyer completes a purchase from end to end in the browser.
- Invariants 1, 2, 3, 4, 5 and 8 are proven by automated tests.
- The project starts locally with one command.

The evidence of each one is in [S1-25](stage-1.md#s1-25-stage-close). A first measurement under load was also here. The maintainer moved every load test to stage 3, milestone 4.

## Stage 2: events and microservices

**Scope:** Catalog, Booking, Payments and Ticketing as four services, each with its own image and database; the messages between them through Kafka; and the failure of each service, tested. Details in [`stage-2.md`](stage-2.md).

**Exit criteria**

- The failure table passes with the invariants of stage 1: every service stopped at every step of the purchase.
- Each service starts, stops and comes back without intervention.
- The [three versions of the stage](../adr/0014-one-version-per-phase.md) are published. They stay in the registry and [start with `BUTACA_VERSION`](../../infra/README.md#run-a-published-version), so stage 3 can measure them on the same computer, one after the other.

## Stage 3: observability and lab

**Milestones, in order**

1. Metrics, dashboards, SLIs and SLOs.
2. Waiting Room: draw, batches, admission token and live position.
3. Rate limits and load shedding.
4. Controlled load and failure tests, under the limits in [`load-testing.md`](load-testing.md). They include the first measurement under load of the targets in [`performance.md`](../engineering/performance.md), and the comparison of `v0.1.1`, `v0.2.0` and `v0.3.0`.
5. Lab: predefined scenarios on disposable shows, one at a time.
6. Organizer panel.
7. Balancing comparison and vertical scaling experiment.
8. Hosting decision, continuous deployment to staging, video and publication.

**Decision needed before milestone 8: where the demo runs.** It does not block anything earlier.

- The website and the API can live in different places. Their addresses are configuration.
- A website served over HTTPS cannot call an API over plain HTTP, because browsers block mixed content. The API needs HTTPS, or a proxy on the website's side.
- If a proxy is used, test the live updates through it: long connections are often limited.
- If no option is convincing, the project is published with a video and the local version.

**Exit criteria**

- Invariant 6 is proven, also when a request skips Waiting Room.
- The lab works, and each scenario restores itself.
- The README shows measured results with their hardware and conditions.

## Stage 4: Kubernetes

Local cluster, Helm, OpenTofu, Istio with mTLS, autoscaling, rolling update, blue-green and canary. Three Kafka brokers and a PostgreSQL replica. It runs on a development machine or a temporary cloud, with only the necessary components active at a time because of memory.

**Exit criterion:** a faulty canary rolls back on its own, based on metrics.

## Stage 5: extras

Resale, real provider in test mode, sharding, feature flags, A/B testing and shadow deployment. In that order, except that feature flags come before resale because resale uses them.

**Exit criterion:** each one has an ADR with the problem, the cost and the result.

## Left for later

These were in stage 2 and have no date. Each one needs a reason to come back, and an ADR if it is costly to reverse.

- **Payments:** a second provider, with its circuit breaker and [fallback](../architecture/flows.md#4-unknown-payment-outcome). [ADR 0005](../adr/0005-payment-outcomes-and-fallback.md) expected it in stage 2.
- **Shows:** [cancelling one](../architecture/flows.md#5-show-cancellation-choreographed-no-date), and the time zone of the venue.
- **Entry:** API Gateway, BFF and client-side discovery.
- **Messages:** Debezium and Protobuf.
- **Reads:** a copy of the availability in Catalog.
- **Traces** between services. Until then, the correlation id joins the logs of a purchase.

## If time runs short

Reduce depth, never the invariants or their tests. In this order:

1. Organizer panel: sales summary and show creation only.
2. Load balancing comparison: one scenario and one table.
3. Lab: three excellent scenarios instead of many.
4. Seat map: a regular grid instead of custom venue shapes.

Never cut: concurrency and failure tests, idempotency, unknown payment outcomes, accessibility, security, or the guided code review.

## Learning

The maintainer knows the concepts in theory and wants practice with real code. So:

- **No PR waits for the maintainer.** It depends on CI and on the review, so what follows comes after the merge.
- Every critical task has a **guided code review**, in Spanish and in chat: the path of a request, the key lines, what would break without them, and likely interview questions.
- The maintainer practises on the code that is already merged: a test, or a piece of the logic written again.
- Each stage closes with a summary of patterns, costs and interview questions.
