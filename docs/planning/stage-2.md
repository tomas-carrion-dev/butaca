# Stage 2 backlog

**Goal:** the modular monolith becomes four services, without losing a purchase or charging twice. The decisions are in ADR [0012](../adr/0012-four-services-one-database-server.md), [0013](../adr/0013-messages-through-kafka.md) and [0014](../adr/0014-one-version-per-phase.md). Exit criteria are in [`roadmap.md`](roadmap.md#stage-2-events-and-microservices).

## How to use it

- It works like the [backlog of stage 1](stage-1.md#how-to-use-it), with these differences:
  - **No PR waits for the maintainer.** It depends on CI and on the review.
  - The guided code review of a critical task comes [after its merge](roadmap.md#learning).
  - Critical tasks can be done in parallel, as S2-10 and S2-11. They are merged one at a time, each one tested with the others already inside.
- The details of a task are completed when its phase begins, on the code of that moment.
- **Critical:** S2-03, S2-05, S2-10, S2-11 and S2-14.

## Order

```mermaid
flowchart LR
    s01[01 v0.1.1] --> s02[02 Plan]
    s02 --> s03[03 Kafka and messaging]
    s03 --> s04[04 Tests with several programs]
    s04 --> s05[05 Booking and Payments messages]
    s04 --> s06[06 Booking and Ticketing messages]
    s04 --> s08[08 Catalog and Booking messages]
    s04 --> s07[07 Common web part]
    s08 --> s09[09 CI and Compose for more services]
    s05 --> v2{{v0.2.0}}
    s06 --> v2
    s07 --> v2
    s09 --> v2
    v2 --> s10[10 Payments]
    v2 --> s11[11 Ticketing]
    v2 --> s12[12 Catalog]
    s10 --> s13[13 core becomes booking]
    s11 --> s13
    s12 --> s13
    s13 --> v3{{v0.3.0}}
    v3 --> s14[14 Failures of Booking and Payments]
    v3 --> s15[15 Other failures]
    v3 --> s16[16 Shows that started]
    s14 --> s17[17 Failure table and close]
    s15 --> s17
    s16 --> s17
    s17 --> v4{{v0.4.0}}
```

| Phase | Tasks | Version |
|---|---|---|
| 0. Base | 01, 02, 03 and 04, one after the other | None. It goes out with `v0.2.0` |
| 1. Messages through Kafka, still one program | In parallel: 05; 07 and then 06; 08 and then 09 | `v0.2.0` |
| 2. The three moves | In parallel: 10, 11 and 12, merged in that order. Then 13, alone | `v0.3.0` |
| 3. Failures | In parallel: 14, 15 and 16. Then 17, alone | `v0.4.0` |

---

## Phase 0: base

### S2-01. Version 0.1.1
- **Status:** ✅ Done in [PR #45](https://github.com/tomas-carrion-dev/butaca/pull/45)
- **Depends on:** nothing
- **Do:** publish the version that closes stage 1, before `develop` has code of stage 2.
- **Accept when:** the version is in `main` and in the registry, with the digests that were tested.

### S2-02. Plan and decisions
- **Status:** ✅ Done in [PR #47](https://github.com/tomas-carrion-dev/butaca/pull/47)
- **Depends on:** S2-01
- **Files:** `docs/`, `README.md`, `AGENTS.md`, the text of `infra/README.md`
- **Do:** this backlog, ADR 0012 to 0014, and every document that described another plan.
- **Accept when:**
  - Every mention of what was left out is history or says that it is for later.
  - No document says that something of stage 2 already works.

### S2-03. Kafka and the common messaging module
- **Status:** ✅ Done in [PR #48](https://github.com/tomas-carrion-dev/butaca/pull/48)
- **Critical**
- **Depends on:** S2-02
- **Files:** `backend/messaging/`, `backend/`, `infra/`
- **Do:** Kafka in the local environment, and a module that any service uses to send and receive messages. No message of the purchase changes its path yet.
- **Accept when:**
  - A message is not lost if the process stops after saving it, or if Kafka is stopped.
  - The [three kinds of failure](../engineering/data-messaging.md#failures) end where they should, and the messages behind them are handled.
  - A documented command returns a failed message to its topic.
  - No name or payment token reaches the logs.
  - The memory of Kafka is measured, with its conditions.

### S2-04. Tests with several programs
- **Status:** ✅ Done in [PR #49](https://github.com/tomas-carrion-dev/butaca/pull/49)
- **Depends on:** S2-03
- **Files:** the tests of `backend/`
- **Do:** tests that start several programs and check the invariants across several databases.
- **Accept when:** a test starts more than one program, and a deliberate error in the data of any of them is found.

## Phase 1: messages through Kafka

### S2-05. Messages between Booking and Payments
- **Status:** ✅ Done in [PR #52](https://github.com/tomas-carrion-dev/butaca/pull/52)
- **Critical**
- **Depends on:** S2-04
- **Files:** `booking` and `payments` of `backend/core/`, their configuration
- **Do:** the commands and the payment results travel through Kafka. Decide the partitions of the commands and how a slow provider does not delay the orders beyond their deadline.
- **Accept when:**
  - The random purchases pass, with at most one charge for each order in the ledger of the provider.
  - No call to the provider is inside a transaction.
  - A slow provider does not stop the payments of other orders.
  - Each message has its stored example.

### S2-06. Messages between Booking and Ticketing
- **Status:** ✅ Done in [PR #54](https://github.com/tomas-carrion-dev/butaca/pull/54)
- **Depends on:** S2-04. It is merged after S2-05, because both change how Booking publishes
- **Files:** `booking` and `ticketing` of `backend/core/`, their configuration
- **Do:** `OrderConfirmed` and the issuing results travel through Kafka.
- **Accept when:**
  - A repeated or late message does not issue tickets twice.
  - Each message has its stored example.

### S2-07. Common web part
- **Status:** ✅ Done in [PR #50](https://github.com/tomas-carrion-dev/butaca/pull/50)
- **Depends on:** S2-04
- **Files:** `backend/`
- **Do:** what every service with an API needs once: validating the token, the current account, the errors and the correlation id.
- **Accept when:** each service declares its own permissions, and what it does not declare is rejected.

### S2-08. Messages between Catalog and Booking
- **Status:** ✅ Done in [PR #51](https://github.com/tomas-carrion-dev/butaca/pull/51)
- **Depends on:** S2-04
- **Files:** `catalog` and `booking` of `backend/core/`, their configuration
- **Do:** `ShowPublished` and `SalesPolicyChanged` travel through Kafka.
- **Accept when:**
  - A published show goes on sale, also if Kafka was stopped when it was published.
  - An old sales policy never replaces a newer one.
  - Each message has its stored example.

### S2-09. CI and Compose ready for more services
- **Status:** ✅ Done in [PR #53](https://github.com/tomas-carrion-dev/butaca/pull/53)
- **Depends on:** S2-08
- **Files:** `.github/`, `infra/`, the health and the shutdown of `backend/`
- **Do:** one list of images for CI, the releases and the environment. Dependabot for the pinned versions. One health check that every service can use, also without a web API, and a shutdown that finishes or returns the work in progress.
- **Accept when:**
  - Adding a service does not need the same list in several files.
  - The health check does not depend on an endpoint of the business, and a service that is told to stop leaves no work halfway.
  - Dependabot covers actions, images and dependencies, and its commits pass the checks of the repo.

## Phase 2: the three moves

Each move includes a purchase with that service stopped in the middle: when it comes back, the purchase ends well and with at most one charge.

### S2-10. Payments
- **Critical**
- **Depends on:** phase 1
- **Files:** `backend/`, `infra/`
- **Do:** Payments is a service with its own image, database and user. It has no web API.
- **Accept when:** the invariants pass with Payments in another process, and Booking does not reach its database.

### S2-11. Ticketing
- **Critical**
- **Depends on:** phase 1
- **Files:** `backend/`, `infra/`, the API types of `frontend/`
- **Do:** Ticketing is a service with its own image, database and user. Nginx sends it the tickets and the check-ins. The key that signs the QR codes moves with it.
- **Accept when:** the invariants pass with Ticketing in another process, no other service has the signing key, and the website does not notice the change.

### S2-12. Catalog
- **Depends on:** phase 1
- **Files:** `backend/`, `infra/`, the API types of `frontend/`
- **Do:** Catalog is a service with its own image, database and user. Nginx sends it the shows, except the availability and the allowance, which belong to Booking. The sample shows move with it.
- **Accept when:** the purchase works with Catalog stopped, once the show is on sale, and the website does not notice the change.

### S2-13. `core` becomes `booking`
- **Depends on:** S2-10, S2-11, S2-12
- **Files:** `backend/`, `infra/`, `.github/`, the documents that name `core`
- **Do:** what is left in `core` is only Booking, so the program, its image and its database take that name.
- **Accept when:** nothing calls the service `core` any more, and a version from before still starts from its own tag.

## Phase 3: failures and close

### S2-14. Failures of Booking, Payments and the provider
- **Critical**
- **Depends on:** phase 2
- **Files:** the tests of `backend/`, and the code that they show to be wrong
- **Do:** stop Booking, Payments and the provider at each step of the purchase. For Booking, also between saving a message and sending it, between applying one and confirming it to Kafka, and while the deadlines pass.
- **Accept when:** in each case the order ends without intervention after the return, with at most one charge and nothing captured without tickets or a refund.

### S2-15. Other failures
- **Depends on:** phase 2
- **Files:** the tests of `backend/`, and the code that they show to be wrong
- **Do:** the same with Ticketing, Catalog, Kafka and PostgreSQL.
- **Accept when:** in each case the invariants hold, and the services continue without intervention when it comes back.

### S2-16. Shows that already started
- **Depends on:** phase 2
- **Files:** Catalog in `backend/`, the check-in pages of `frontend/`
- **Do:** the gate staff can choose a show that already started, and a show with a past date cannot be published. The list of the buyer does not change.
- **Accept when:** each rule has its test, in the API and in the website.

### S2-17. Failure table and stage close
- **Depends on:** all
- **Files:** `README.md`, `docs/`
- **Do:** the failure table, with each service stopped at each step and its evidence. Update the README, concept matrix, risks and ADR. Summary of patterns, costs and interview questions.
- **Accept when:** each exit criterion of the stage has a link to its evidence.
