# Progress

The current state of the project and how it got here. Read it first when resuming work.

- The status of each task is in [`stage-2.md`](stage-2.md), or in [`stage-1.md`](stage-1.md) for the ones of stage 1, and the status of each concept in [`concept-matrix.md`](concept-matrix.md).
- Every PR that finishes a task marks it there and adds an entry to the log below.

## Now

| | |
|---|---|
| **Stage** | 2, phase 2. Phase 1 is finished. Stage 1 is finished: [each exit criterion has its evidence](stage-1.md#s1-25-stage-close). Two checks by the maintainer are pending |
| **Finished** | S1-01, S1-02, S1-03, S1-04, S1-05, S1-06, S1-07, S1-08, S1-09, S1-10, S1-11, S1-12, S1-13, S1-14, S1-15, S1-16, S1-17, S1-18, S1-19, S1-20, S1-21, S1-22, S1-23, S1-24, S1-25 (documents), S1-26, S1-27, S2-01, S2-02, S2-03, S2-04, S2-05, S2-06, S2-07, S2-08, S2-09 |
| **Published** | [`v0.2.0`](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.2.0), in `main`. `develop` has `0.3.0-SNAPSHOT` |
| **Next** | Phase 2, the three moves: [S2-10](stage-2.md#s2-10-payments) |
| **What works** | Both bases build and check themselves, locally and in CI. One command starts everything in containers: the website, `core`, the payment provider simulator, Keycloak, PostgreSQL and Kafka. A published show and its sales policy reach Booking through Kafka, and so do the commands and the results of each payment, the paid orders and the result of issuing their tickets. `core` starts without it. `core` runs against PostgreSQL, and its 16 endpoints check the role and validate the request. An organizer creates and publishes shows and changes their sales policy, and anyone can search them. Holds of numbered seats and in general admission sections, with the purchase limit of each buyer, availability, orders, the ticket list, the QR content and check-in work. Payments charges each order against the payment provider simulator. An order whose authorization does not arrive in time is given up without a charge, and one that was interrupted at any step goes on. The tests cover whole purchases with Booking, Payments, Ticketing and the simulator, also many at random with failures and restarts, and compare them with the ledger of the provider. The website logs in and out with Keycloak, and has the list of shows, with search, and the page of each show. A buyer can hold places in a section without numbered seats, or choose seats on a map or in a list, name each person, pay with a test card and follow the purchase to its end. They see their tickets, with the QR code of each one, and their purchases. The gate staff choose a show and check its tickets. The pages read `core`, which can start with fictional shows |

## Open items

| # | Item | Closes with |
|---|---|---|
| 1 | Nothing updates the tools that CI downloads, such as Gitleaks and OSV-Scanner. Dependabot runs since `v0.2.0`. Its first PRs also propose Node 26, Java 27 for the image of Maven and another line of Nginx, which are not simple updates | A decision about the tools and about those versions |
| 2 | Rules marked **[CI: test]** need features to test: pagination, idempotency, query counts | The task that adds each feature |
| 4 | The project uses PostgreSQL 18, and 19 is already out. It no longer waits for Debezium, which is not used | A decision about the upgrade |
| 5 | The maintainer has not yet confirmed being able to explain S1-02, S1-03 and S1-04 without notes. None is critical, so no guided review was required | A walkthrough, when wanted |
| 6 | The local environment has memory limits but does not pin the CPU, which load tests require | Stage 3, before its first load test |
| 7 | `package.json` overrides the TypeScript peer of `openapi-typescript`, which asks for version 5 | A release of the generator that accepts TypeScript 6 |
| 9 | The API does not say the time zone of the venue, so the website shows the times in the one of the browser, and says which one it is | Without a date: it is [for later](roadmap.md#left-for-later) |
| 11 | The list of shows leaves out the ones that started, so the gate staff cannot choose one after that. The address of its check-in page still works, and the page says it | [S2-16](stage-2.md#s2-16-shows-that-already-started) |
| 12 | Two concepts of stage 1 are still *In progress* in the [matrix](concept-matrix.md): the interceptors only add the token, and no service is provided by a route | A decision by the maintainer: which stage needs them, or a comparison in an ADR |
| 13 | The guided code reviews of the critical tasks S1-08, S1-10, S1-11, S1-12, S1-13, S1-14 and S1-23 are pending, although their PRs are merged | The maintainer, with the explanation that S1-25 asks for |

## Log

Newest first.

### 2026-12-30. Version 0.2.0

[Release](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.2.0), [PR #55](https://github.com/tomas-carrion-dev/butaca/pull/55)

- **Done:** the version that closes phase 1 of stage 2, in `main` and in the registry. Every message between the modules goes through Kafka, and `core` is still one program. `develop` goes on with `0.3.0-SNAPSHOT`.
- **Evidence:** the steps of `release.yml` that read the list of services ran on GitHub for the first time, and passed. The three published digests are the ones that were tested. From a clean clone of the tag, without an account and with the images downloaded from the registry, `verify.sh` passed its 48 checks.
- **Found:** the first build of the candidate failed because Maven Central rejected the downloads of that runner with a 429. The same commit passed when it ran again. Nothing changed in `release.yml`, so it can happen again.
- **Known limits:** going back to `v0.1.1` with the same data is not supported. [`infra/README.md`](../../infra/README.md#run-a-published-version) says why.
- **Next:** phase 2, first Payments (S2-10), when the maintainer asks for it.

### 2026-12-30. S2-06, messages between Booking and Ticketing

[PR #54](https://github.com/tomas-carrion-dev/butaca/pull/54)

- **Done:** `OrderConfirmed`, `TicketsIssued` and `TicketIssueFailed` go through Kafka. No message of the purchase stays inside the process, and `core` is still one program.
- **The update from `v0.1.1`:** a migration gives the messages that were left unfinished to the listener that sends to Kafka. Without it, an order that was already paid would never have its tickets.
- **Names:** `OrderConfirmed` has the names of the attendees. When PostgreSQL rejects a ticket, its error has the whole row. A test makes that happen and checks that no name reaches the logs, also with Spring at `DEBUG`.
- **Tests:** `MessageFaults` no longer has a place for listeners of the process, because there are none.
- **Evidence:** the protections were removed in disposable copies and their tests failed. The details are in the PR.
- **Next:** phase 2, the services leave `core` one by one, first Payments (S2-10).

### 2026-12-30. S2-09, CI and Compose ready for more services

[PR #53](https://github.com/tomas-carrion-dev/butaca/pull/53)

- **Done:** CI, the releases and `verify.sh` read [one list of services](../../infra/README.md#add-a-service), and CI fails if a published version would not have all of them. The Java services have a readiness check that asks for the database and not for Kafka. When `core` stops, it finishes the messages that it is handling before it closes the database. When it starts, a message of the registry that cannot be read no longer stops it.
- **Dependabot:** it covers the actions, Maven, npm, the two `Dockerfile` and Compose, once a week and towards `develop`. **It has not run yet**, because GitHub only reads its configuration from `main`. [What it does not change](../../infra/README.md#review-an-update-of-dependabot) is written for whoever reviews its PRs.
- **Found and fixed:**
  - When a service stopped, Modulith read every unfinished message again, and Spring logged the error of an unreadable one with its content. It could be a name or the payment token. Now the error only has its type.
  - Kafka gives several messages at once, and a consumer that was stopping still handled the ones that it had read. Now it ends the current one.
  - Dependabot could not change the image of PostgreSQL, because an anchor of YAML was between `image:` and its name.
  - `FailedMessagesTest` failed sometimes: it now saves its messages by hand, instead of making them fail first.
- **Evidence:** each protection was removed in a disposable copy and its test failed. The details are in the PR.
- **Known limits:** the steps of `release.yml` ran here with the real list, but without a registry. The first version that uses them is `v0.2.0`.
- **Next:** the messages between Booking and Ticketing (S2-06).

### 2026-12-30. S2-05, messages between Booking and Payments

[PR #52](https://github.com/tomas-carrion-dev/butaca/pull/52)

- **Done:** the 4 commands and the 7 results of a payment go through Kafka. `core` is still one program.
- **A slow provider does not stop the others:** a group handles one message at a time, so whoever receives a command only saves the attempt, and another thread calls the provider. The turn still comes before the attempt is saved, so a request never waits with its time running.
- **The update from `v0.1.1`:** a migration gives the messages that were left unfinished to the listener that sends to Kafka. Without it, a purchase that was halfway would never end.
- **Tests:** a message can also be held before it leaves for Kafka, so a test can stop many orders at once.
- **Evidence:** `RandomPurchasesTest` passed with 5 different seeds. Each protection was removed in a disposable copy and its test failed. The details are in the PR.
- **Learned:** a message that fails stops its whole group while it waits for another attempt. With 1 in 12 failing on purpose, the random purchases did not end in time until the test shortened that wait.
- **Next:** the messages between Booking and Ticketing (S2-06).

### 2026-12-30. S2-08, messages between Catalog and Booking

[PR #51](https://github.com/tomas-carrion-dev/butaca/pull/51)

- **Done:** `ShowPublished` and `SalesPolicyChanged` go through Kafka. `core` is still one program. The tests of `core` have [a Kafka for each database](../engineering/testing.md#tests-with-kafka), and S2-05 and S2-06 only have to add their messages.
- **The update from `v0.1.1`:** a migration gives the messages that were left unfinished to the listener that sends to Kafka. Without it, nobody would deliver them and those shows would never go on sale.
- **Environment:** `core` waits for Kafka in the first start, so the sample shows go on sale at once. To run `core` outside Docker, [the second file](../../infra/README.md#postgresql-and-kafka-from-outside-docker) now publishes Kafka too, only for this computer.
- **Evidence:** a show published while Kafka does not answer goes on sale later without a restart, a message that was handled but not confirmed leaves one inventory, and the largest show that the API accepts fits. Each protection was removed in a disposable copy and its test failed. The details are in the PR.
- **Found:** `FailedMessagesTest` can fail by itself. Its job can read a failed message just before the test marks it as being handled, and deliver it afterwards. It is older than this change, and it is not fixed here.
- **Next:** the messages of the purchase (S2-05 and S2-06).

### 2026-12-30. S2-07, common web part

[PR #50](https://github.com/tomas-carrion-dev/butaca/pull/50)

- **Done:** [`backend/web`](../engineering/java-spring.md#the-web-module) validates the token, and has the current account, the errors and the correlation id, for any service with an API. Catalog, Booking and Ticketing declare their own permissions, so each table can leave `core` with its module. The API did not change: the OpenAPI file is the same, and `PermissionsTest` passes with the same table.
- **Order:** it goes before S2-06, not after.
- **Decided:** a service that does not say its audience does not start. A request has to meet every rule that matches it, in place of the first one, so a module cannot open what another one declares, in any order, and a permission cannot have wildcards.
- **Moved to `messaging`:** what carries the correlation id to another thread, because a service without an API needs it too.
- **Evidence:** the protections were removed one by one in disposable copies, and their tests failed. The rest is in the PR.
- **Learned:** Spring Boot sorts its automatic configuration by name first, so ours went before the one of Spring by luck. A test adds another one that breaks that luck.
- **Next:** the messages between the modules, through Kafka (S2-05, S2-06 and S2-08).

### 2026-12-30. S2-04, tests with several programs

[PR #49](https://github.com/tomas-carrion-dev/butaca/pull/49)

- **Done:** the tests that prove the invariants read each module from its own database, and use the program that has it. Today that is always `core`, and [one class](../engineering/testing.md#tests-with-several-programs) says so. No production code changed.
- **The three queries that joined two modules** are now two readings and a comparison in Java. Two new rules find a payment or a ticket whose order does not exist. All the `always-` rules still hold at any moment.
- **Evidence:** `InvariantQueriesTest` gives each module a database with only its tables, and every rule finds its own damage. `SeveralProgramsTest` starts two programs with two databases, and stops and starts one of them. The rest of the evidence is in the PR.
- **Learned:** `RandomPurchasesTest` did not find an unknown result that is taken as a charge. It repeated every call so early that the retry had already charged. Now half of the calls end before their retry, and it finds it.
- **Not done:** `backend/system-tests`. Only `core` has modules of Butaca, and its jar is executable, so another module cannot use it. The first service that leaves `core` creates it.
- **Not verified:** the messages that a consumer group has not handled count as being on their way, but only with invented numbers. Nothing reads them from a real Kafka until a message of the purchase uses it.
- **Next:** the messages between the modules, through Kafka (S2-05, S2-06 and S2-08).

### 2026-12-29. S2-03, Kafka and the common messaging module

[PR #48](https://github.com/tomas-carrion-dev/butaca/pull/48)

- **Done:** Kafka runs in the local environment, only in the data network. [`backend/messaging`](../engineering/data-messaging.md#the-messaging-module) sends and receives messages for any service, with the three kinds of failure and a dead-letter topic for each group. [A command](../../infra/README.md#messages-that-failed) returns the failed messages. `FailedMessagesJob` moved there from `core`, with its tests. No message of the purchase changed its path.
- **Evidence:** against a real Kafka and PostgreSQL that stop, freeze and come back, a message leaves after its process dies, waits while Kafka is stopped, and is not a dead letter because of a stopped database. The protections of the acceptance criteria were removed one by one in disposable copies, and their tests failed. `verify.sh` has five new checks. The memory of Kafka at rest is [in the environment guide](../../infra/README.md#how-it-is-built).
- **Decided:** our own error handler instead of `DefaultErrorHandler`, which chooses the wait from the Java class of the first error. PostgreSQL has the same class for a stopped database and for a broken constraint.
- **Learned:** with Kafka stopped, the clients wrote more than a thousand lines in a second, because they look for the addresses again without a pause. They no longer do it.
- **Not done:** a group handles one message at a time. [S2-05](stage-2.md#s2-05-messages-between-booking-and-payments) decides how a slow provider does not delay the rest.
- **Next:** tests with several programs (S2-04).

### 2026-12-29. S2-02, plan and decisions of stage 2

[PR #47](https://github.com/tomas-carrion-dev/butaca/pull/47)

- **Done:** the [backlog of stage 2](stage-2.md), with 17 tasks, and ADR [0012](../adr/0012-four-services-one-database-server.md), [0013](../adr/0013-messages-through-kafka.md) and [0014](../adr/0014-one-version-per-phase.md). The documents described another plan, with Protobuf, Debezium, a gateway, a BFF and Catalog inside `core`. Only documents changed: nothing of stage 2 works yet.
- **Decided by the maintainer:** what the three ADR say, and [what is left for later](roadmap.md#left-for-later).
- **Left out too:** the evolution of `OrderConfirmed` with two versions of Ticketing alive. All the services are released together, so that case does not exist.
- **Evidence:** the versions of Kafka in the Java guide exist in Maven Central and Docker Hub, and Spring Boot 4.2.1 manages those two. A disposable script found no broken relative link or anchor in the documents.
- **Not verified:** the memory budget is still an estimate. Without the containers that are not used, it is lower.
- **Next:** Kafka and the common messaging module (S2-03).

### 2026-12-29. Version 0.1.1

[Release](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.1.1), [PR #45](https://github.com/tomas-carrion-dev/butaca/pull/45)

- **Done:** the version that closes stage 1, in `main` and in the registry. It has the end-to-end tests and the documents of the close, without changes in the production code. `develop` goes on with `0.2.0-SNAPSHOT`.
- **Evidence:** the end-to-end tests of `release.yml` ran on GitHub for the first time, against the downloaded images, and the 10 passed. The three published digests are the ones that were tested. From a clean clone of the tag, without an account and with the images downloaded from the registry, `verify.sh` passed its 37 checks.
- **Pending, by the maintainer:** the two checks of [S1-25](stage-1.md#s1-25-stage-close) without a mark.
- **Next:** the list of tasks of stage 2.

### 2026-12-27. S1-25, stage close

[PR #44](https://github.com/tomas-carrion-dev/butaca/pull/44)

- **Done:** the three exit criteria of stage 1 have [a table with their evidence](stage-1.md#s1-25-stage-close). The rows of stage 1 in the concept matrix were compared with the code. [ADR 0011](../adr/0011-angular-alternatives-not-used.md) compares three pieces of Angular that we do not use. Only documents changed.
- **Decided by the maintainer:** no load test runs before stage 3, so the first measurement under load leaves the exit criteria of stage 1. In stage 2, each extraction needs a published version from before and another from after, and stage 3 measures them. ADR 0001 does not change: its measurements are done later. The cost is that a design that is slow under load would be found late.
- **Evidence:** the tests of each invariant exist with the name that [`invariants.md`](../architecture/invariants.md) gives, and passed in the CI of `develop`. The images that passed `verify.sh` have the digests of `v0.1.0`. A disposable script found no broken relative link in the documents.
- **Corrected:** the testing guide said that long runs are nightly, and nothing runs at night.
- **Pending, by the maintainer:** someone who does not know the project starts it with only the README, and the maintainer explains the purchase and its failures without notes. Also `v0.1.1`.
- **Not done:** any new measurement.
- **Next:** the list of tasks of stage 2, and `v0.1.1` when the maintainer asks for it.

### 2026-12-27. S1-24, end-to-end tests

[PR #43](https://github.com/tomas-carrion-dev/butaca/pull/43)

- **Done:** `bash frontend/e2e/run.sh` starts a disposable copy of the environment, goes through it with a real browser and deletes it. The journeys are a purchase of standing places, one of numbered seats with the keyboard at 360 px, a declined card, an expired hold, the limit of a buyer and the door. axe checks the 11 pages and their states, at 360 and 1280 px. `CI result` needs these tests, and so does `Release candidate`, with the downloaded images. A PR that changes them runs each one 10 times, without retries. No production code changed.
- **Evidence:** the 10 rounds are in the CI of the PR. On Windows, one round passes with the images built from the sources and another with the ones of `0.1.0`, and nothing of the copy stays in Docker. In disposable copies, these made the right test fail: a map that does not scroll to the seat with the focus, the names sent in another order, the job that ends the holds turned off, a repeated code that says "Let them in" and a field without a label. The lint rejects a forgotten `await`.
- **Learned:**
  - A show can be published and not be on sale yet: Booking creates its places when the message arrives, a moment later. The first run in CI held a place before that and got a `404`. The tests now wait until the availability answers.
  - Playwright adds a style to take a screenshot, and WebKit reports it in the console as an error of our content policy. Without screenshots and traces, it says nothing.
- **Other browsers, once and outside CI:** in WebKit the 10 tests pass, without screenshots and traces. It is the engine of Safari, but on Windows it is not Safari. In Firefox, the journeys also reach their end, but each test fails in the check of the console, because Firefox writes a warning about its own empty page. There, Tab stops at the map before it stops at the seat.
- **Not verified:** the new job of `release.yml` on GitHub, which is first seen with `v0.1.1`. Its download script and the tests ran on Windows with the images of `0.1.0`. A real screen reader, a real phone and Safari.
- **Next:** the close of the stage (S1-25).

### 2026-12-26. CI skips what a backport did not change

[PR #39](https://github.com/tomas-carrion-dev/butaca/pull/39)

- **Done:** in a PR from `backport/`, CI compares with `main` instead of `develop`, without counting the next version, which must be right in every file. Only the areas that are different run. Secrets, commit messages and the analysis of the workflows always run, and so does all of CI after the merge.
- **Evidence:** the script ran on shallow copies of the real history. [The backport of `v0.1.0`](https://github.com/tomas-carrion-dev/butaca/pull/38), which had run everything, skips the four long jobs. In 19 more cases, such as a change in the code, in a dependency or in a workflow, a file that kept the old version, or new code in `develop`, the right areas run.
- **Learned:** the first way put the old version back and compared. A module that kept it by mistake was the same as `main`, so CI skipped a build that did not work. The automatic review found it. Now each file must be the one of `main` with the next version.
- **Decided by the maintainer:** this change, and that `v0.1.1` closes stage 1. The numbers of the other stages do not move.
- **Not verified:** a backport that skips the jobs on GitHub. It needs this change in `main`, so it is first seen after `v0.1.1`.

### 2026-12-26. Version 0.1.0

[Release](https://github.com/tomas-carrion-dev/butaca/releases/tag/v0.1.0), [PR #37](https://github.com/tomas-carrion-dev/butaca/pull/37)

- **Done:** the first version, in `main` and in the registry. The status in the README said that no feature worked, so it was corrected in the release. `develop` goes on with `0.2.0-SNAPSHOT`.
- **Evidence:** the last step of continuous delivery ran on GitHub for the first time and passed. The three published digests are the ones that were tested. From a clean clone of the tag, without an account and with the images downloaded from the registry, `verify.sh` passed its 37 checks.
- **Decided by the maintainer:** publish before the stage closes. ADR 0009 expected `v0.1.0` at the end of stage 1, and S1-24 and S1-25 are missing.
- **Pending:** the number of the version that closes the stage, a decision of the maintainer.
- **Next:** the end to end tests (S1-24).

### 2026-12-26. S1-27, continuous delivery

[PR #35](https://github.com/tomas-carrion-dev/butaca/pull/35)

- **Done:** a PR from `release/x.y.z` or `hotfix/x.y.z` to `main` builds the three images once and uploads them. Another machine downloads them by digest, scans them and runs `infra/verify.sh` with them. The merge does not build: it finds the tested images by the hash of the content of `main`, gives them the version and makes the release. `main` now requires `Release candidate` too, and accepts only merge commits. The backend and the frontend have the same version.
- **Evidence:** two rehearsals with real PR to `main`, closed without merging. [The healthy one](https://github.com/tomas-carrion-dev/butaca/pull/33) passed the 37 checks. In [the other](https://github.com/tomas-carrion-dev/butaca/pull/34), the website ran as root: only that check failed, and `Release candidate` with it. All of CI was green, and GitHub blocked the merge. In the registry, only the healthy images have the mark of tested, with the digest that was tested. The scripts of the workflow also ran against a disposable registry, with 14 cases that they must reject, a repeated run that must change nothing and one that must finish what is missing. `verify.sh` passes on Windows in both modes.
- **Measured:** `Release` took 225 and 233 seconds, and CI, at the same time, 372 and 419. For CI, almost all the code is new in the first PR to `main`: the backend and the frontend cover 99% of those lines, and the minimum is 80%.
- **Decided by the maintainer:** a version starts only when they ask for it, and they decide each merge into `main`. The images are public, and can be downloaded without an account. It moves from stage 2 to stage 1, so `v0.1.0` is the first version that uses it.
- **Learned:**
  - `docker buildx imagetools create` can change the digest when it only adds a tag: it wraps an image without an index in a new one. `--prefer-index=false` avoids it, and the workflow compares the digests anyway.
  - GitHub accepts a skipped check as if it had passed. `Release candidate` always runs and looks at the others.
- **Known limits:** the images are only for `amd64`. They are not signed. Nothing deletes the candidates from the registry.
- **Not verified:** the last step on GitHub. Its script was only run against the disposable registry, without the real release. It is first seen with `v0.1.0`.
- **Next:** the end to end tests (S1-24), which also test the candidate.

### 2026-12-26. S1-23, invariant suite

[PR #32](https://github.com/tomas-carrion-dev/butaca/pull/32)

- **Done:** 15 SQL queries recalculate invariants 1, 2, 3, 4, 5 and 8 from the data, and a comparison in Java checks the ledger of the provider. `RandomPurchasesTest` runs 16 buyers at once with everything real, while the provider and the listeners fail, messages are repeated, deadlines pass and `core` stops twice. The concurrency and failure tests of Booking, Payments and Ticketing end with the same check. No production code changed.
- **Evidence:** 20 runs in a row with different seeds and no failure: 7,428 orders, 5,425 charges, 1,537 refunds, 7,480 repeated messages, and 40 restarts that found 1,255 orders halfway. Each query found its own damage. In disposable copies, 12 protections were removed one at a time and a test failed each time. The random test found 11 of them. It did not find the early return of the places when the deadline passes, which `DeadlineVersusAuthorizationTest` and `OrderStateTest` do.
- **Added after the review:** two more bugs, put in disposable copies, passed without a failure: a purchase in the ledger whose order does not exist, and a completed order whose places stay locked. A comparison that starts from the ledger and a query that compares each order with its hold now find them, in 3 of 3 runs each. 5 more runs in a row, with new seeds, had no failure: 1,913 orders, 1,361 charges, 376 refunds, 1,931 repeated messages, and 10 restarts that found 330 orders halfway. The 12 copies and the 20 runs are from before this and were not repeated.
- **Learned:**
  - A check that starts from our orders cannot see what the provider has in excess. It must also start from the other side.
  - A seed repeats the decisions, not the order between threads. With a protection removed, the command that a failure prints failed again 4 times out of 5 in one case, and only once out of 5 in another.
  - `makeDue`, in the tests of Payments, locked every attempt of a payment in any order, and CI failed once with a deadlock. It now touches only the unresolved attempt.
- **Known limits:** a refund or a void that the provider rejects waits for a person for ever. Those purchases go to a show of their own, where only the rules that always hold are checked, and the charges in the ledger.
- **Pending:** the guided code review by the maintainer.
- **Next:** the end to end tests (S1-24).

### 2026-12-26. S1-20, seat map

[PR #31](https://github.com/tomas-carrion-dev/butaca/pull/31)

- **Done:** a buyer chooses numbered seats on a map or in a list, with one selection for both. The seats, the total and the button to hold them stay in view. Losing a seat takes out only that one and explains it. While we do not know if the seats are held, the page only offers to try the same again, and does not ask which seats are free: its own would look taken. Then each name is written next to its seat. The limit message now says that tickets held and not paid count too, in both kinds of section.
- **Evidence:** lint, 341 tests and the build pass. The initial bundle has 399.73 kB, so its warning went from 400 to 410 kB. In Chrome against the real containers, four purchases only with the keyboard, on the map and in the list, at 360 and 1280 px: in `GET /tickets`, each name was in its seat, with seats of two rows chosen out of order. With two buyers, the one who lost a seat held the other one. After a lost answer, the database had one hold. axe found nothing in any state, and nothing scrolls sideways, also with the text at 200% at 360 px. In disposable copies, six protections were removed one at a time and a test failed each time.
- **Measured:** in headless Chrome at 360 px with the CPU slowed 4 times, on a Ryzen 7 8845HS with 28 GB. With 1,000 seats, the slowest key or click took 88 ms, and the target is 200. With 5,000, the medians were between 24 and 144 ms, and the slowest was 408 ms.
- **Learned:**
  - `minmax(100%, max-content)` never grows, so the map could not scroll sideways and most seats could not be reached. The tests and axe passed. Only moving through the map in a real browser showed it.
  - An availability asked before the hold can arrive after it, with the buyer's own seats as taken. Not asking again is not enough: the page also keeps the last one while it waits.
  - Chrome does not scroll to a focused seat that is already partly in view, so some stayed cut at the edge of the map. The map now asks for it, and at 360, 390 and 1280 px each seat of a row and its focus were whole, in both directions.
- **Known limits:** the API does not say where the stage is, so the map does not either. A seat that was lost can be free again later.
- **Not verified:** a real screen reader, a real phone, Firefox and Safari.
- **Next:** the end to end tests (S1-24).

### 2026-12-26. S1-19, orders and tickets

[PR #30](https://github.com/tomas-carrion-dev/butaca/pull/30)

- **Done:** two pages for buyers. "My tickets" groups the tickets by purchase and shows the code of one at a time, as a QR code and as text. "Your purchases" leads to each order. The code is asked for when it opens, lives only in memory and leaves the page when it closes. The pages of a list moved from the shows to `paged-list.ts`, which the three lists use, now with a time limit of 10 seconds.
- **Evidence:** lint, 294 tests and the build pass. The initial bundle has 389.62 kB. The QR library is in a file of its own, which loads with the first code. In Chrome against the real containers, `jsQR` read the code from a screenshot 360 px wide, at densities 1 and 2, and the door accepted it. It also accepted the code copied as text. After loading the list again, both tickets said "Already used". A ticket and an order given to another buyer answered `404` and left the lists. At 360 and 1280 px, also at 360 px with the text at 200%, no state scrolls sideways and axe finds nothing. In disposable copies, a test failed with a code kept after closing it, with two codes open, with the answer of another ticket, and with a purchase repeated between pages.
- **Decided:** yellow is only for the tickets. The list of purchases is white, because it is a record of payments and not something to use at the door.
- **Known limits:** if the QR library does not load, the retry works in Chrome. Another browser may remember the failure until the page is loaded again. The code as text works in both cases.
- **Not verified:** a real phone in front of a real reader, a screen reader, Firefox and Safari.
- **Next:** S1-20, the seat map.

### 2026-12-26. S1-18, general admission checkout

[PR #29](https://github.com/tomas-carrion-dev/butaca/pull/29)

- **Done:** three pages for buyers: choose how many places, name each person and pay, and follow the purchase. Each one recovers from its address after a reload, and stores nothing in the browser. The id of the hold is the idempotency key of the order, so a repeated payment gives the same order. A lost answer is tried again 3 times with the same content, and after that the page says that it does not know. The clock counts from the time of the server. The prices, the zone and the queries of the shows moved to `shared` and `core`.
- **Evidence:** lint, 261 tests and the build pass. The initial bundle has 388.50 kB. In Chrome against the real containers, `GET /orders` had one order after a double click, after a lost answer with a retry, and after a lost answer with a reload. The four test cards ended as expected, and the places of the two that failed went back on sale. With the clock of the device one hour ahead, the time left was right. At 360 and 1280 px, also with the text at 200%, no page scrolls sideways and axe finds nothing. In a disposable copy, seven protections were removed one at a time and a test failed each time.
- **Learned:**
  - A negative margin does not shrink a grid row, so an empty live region leaves a double gap. In a flex column it works.
  - When a checked hold comes back still active with the clock at zero, the page needs a pause. Otherwise it asks again without stopping.
- **Known limits:** the API does not say which order pays which hold, or why a hold was released. The page then shows the latest orders for that show. Numbered seats cannot be chosen until S1-20.
- **Not verified:** a real screen reader, Firefox and Safari.
- **Next:** S1-19, orders and tickets, and S1-20, the seat map.

### 2026-12-26. S1-21, check-in page

[PR #28](https://github.com/tomas-carrion-dev/butaca/pull/28)

- **Done:** two pages only for the gate staff. One finds the show and the other reads codes, typed or from a USB or Bluetooth reader. Each answer has its own word and shape. Without a clear answer, the page says that it could not check the ticket, never that it is invalid.
- **Evidence:** lint, tests and build pass, with a test for each answer. In Chromium at 360 and 1280 px, against the real containers: tickets just bought, read again on the same device and on another, changed, for another show, and with the answer lost after the server handled it. axe found no errors, and nothing scrolls sideways with the text at 200%. In disposable copies, a test failed without the role guard, with a lost connection shown as an invalid code, and when a code read before the previous answer was dropped.
- **Learned:** a reader types faster than the page renders. The field is emptied in the same event that sends the code, or the next code would be joined to it.
- **Decided:** codes read before the answer wait and go one by one. Their results stay together on the page, because a rejection could disappear behind the next person before anyone sees it.
- **Known limits:** no reading with the camera and no work without connection.

### 2026-12-25. S1-14, deadline and recovery (PR 3 of 3)

[PR #27](https://github.com/tomas-carrion-dev/butaca/pull/27)

- **Done:** an order that waits too long for its authorization asks Payments to void it, and keeps its places until Payments confirms it. A message whose listener failed is delivered again without a restart, with a wait that doubles up to 5 minutes. From the tenth attempt, each failure is an error for a person. What a stopped process left halfway counts as failed after 2 minutes. An order that waits more than 5 minutes for Payments or Ticketing is logged as an error, once for each status.
- **Evidence:** `./mvnw verify` passes and the OpenAPI snapshot did not change. With the real modules and simulator, the process stopped at each of the 14 messages of a purchase, every listener failed once before and once after its work, and every message was delivered again while it was being handled: each order finished with one charge at most. The deadline passed with each behaviour of the provider and with the provider down. Two instances ran their jobs at once. In disposable copies, each protection was removed and a test failed: the job that delivers again, its large batch, its limit for each run, reading each message first, the ages of the unfinished messages, keeping the places until the void, the version of the order, and the mark of a reported order. With 1,000,000 orders, each search used its partial index: 0.4 ms for a batch of 100 late orders, and 5.7 ms to mark 100 stuck ones.
- **Learned:**
  - Modulith takes the oldest failed messages up to the size of the batch, and only then applies the filter. With a small batch, a few messages that always fail hide the rest for ever.
  - Without the ages of `staleness`, a message that a stopped process was handling stays like that until the next start.
  - An unreadable message ended the whole run, because Modulith reads it again while it handles the first failure. The review found it. The filter now reads each message first, and leaves out and reports the ones that it cannot read.
  - A test that stops the process must ignore the interruption of an orderly shutdown. Otherwise the listener fails and marks its message, which a real stop never does.
- **Known limits:** a message is not discarded after any number of failures: a person must act. Each run delivers up to 100 failed messages. One can wait up to 5 minutes more after its cause is gone.
- **Pending:** the guided code review by the maintainer.
- **Next:** S1-18, the checkout, and S1-23, the invariants suite.

### 2026-12-25. S1-22, container images

[PR #26](https://github.com/tomas-carrion-dev/butaca/pull/26)

- **Done:** one command starts the website, `core`, the simulator, Keycloak and PostgreSQL at one address. The Java images are distroless and in layers, and Nginx serves the website with a strict content policy. The addresses arrive when the containers start. Passwords and the signing key are files that `docker inspect` does not show. In the containers the logs are JSON, and each request has a correlation id that reaches its messages and their listeners. CI scans the three images.
- **Evidence:** `./mvnw verify`, `npm run verify` and `infra/verify.sh` pass. In a browser: list, show, login, reload with the session, and logout, without any violation of the policy; a script added by hand did not run. An environment made with the version before was updated with `up` and kept its data and passwords. A change in one class changed 1 of the 40 layers of `core` and none of the simulator. In disposable copies, each protection was removed and its check failed.
- **Learned:**
  - The official Nginx image came with a critical vulnerability in `zlib` that already had a fix, so ours updates that package. The scan found it on its first run.
  - Nginx tried the rule of the static files before the one of Keycloak. `^~` prevents it.
  - Nginx starts before the other containers. If the DNS of Docker fails at that moment, Nginx waits `resolver_timeout` before it looks again: 30 seconds by default, with everything already healthy and the API answering 502. It is 5 seconds now.
  - The names of Angular chunks have lower case letters, `_` and `-`. A pattern with only capitals left them out of the long cache.
- **Known limits:** `core` logs almost nothing at `INFO`, so today the id is mostly in errors. An error that escapes every filter, such as Keycloak not answering, is logged by Tomcat without the id. A message delivered again after a restart keeps its id, but the logs of its listener do not have it.
- **Next:** S1-24, the end-to-end tests, against these images.

### 2026-12-25. S1-13, payments

[PR #25](https://github.com/tomas-carrion-dev/butaca/pull/25)

- **Done:** Payments authorizes, captures, voids and refunds against the provider, and always tells Booking a definite result. It saves each attempt before the call, and its id is the idempotency key. A job resolves what stayed without an answer, also after a stop of the process: it asks what happened with an authorization, and repeats the other requests with the same key. Every void is answered, also when it arrives before the authorization or while that one is unresolved.
- **Evidence:** `./mvnw verify` passes. The tests use the real simulator, and its ledger is the witness. In disposable copies, each protection was removed and a test failed: saving the attempt before the call, the same key in each repetition, the condition of the state when resolving, the time before a "not found" is definite, the void that waits for the authorization, the deadline to send a saved request, the limit of calls at once, and no transaction during a call. With 1,000,000 attempts and 164 unresolved, taking the next one uses the partial index and took 1.4 ms.
- **Learned:**
  - The time of a "not found" starts at the last moment when the request could leave, not when it was saved. So a call takes its turn before saving the attempt, and a saved request that is late is never sent.
  - An answer can arrive when the payment is already in its next operation. Without the condition of the state, a late answer to the capture ended the refund.
  - Spring runs every fixed-delay job in one thread. A slow provider would have stopped the expiry of the holds, so the reconciliation runs at a fixed rate. Then Spring no longer waits for the run before, and the runs could pile up without limit: the review found it.
  - Inside the tests of `core`, the simulator finds JPA, which keeps a connection for each request without an answer. After eight of them it had none left. The tests turn that option off.
- **Known limits:** the process can still stop between the last look at the clock and the call, for longer than the whole deadline. The funds would stay reserved, and it is logged as an error for a person. The local environment does not include the simulator until S1-22, so without it running every authorization ends as unavailable.
- **Pending:** the guided code review by the maintainer.
- **Next:** PR 3 of S1-14 adds the deadline of the order and the recovery.

### 2026-12-25. S1-14, persistence and messages (PR 2 of 3)

[PR #24](https://github.com/tomas-carrion-dev/butaca/pull/24)

- **Done:** a buyer pays a hold, and the order moves on its own with the answers of Payments and Ticketing until it ends. Each change is saved together with the places and the messages it produces. Every message is recorded, also the ones that change nothing. A buyer sees their orders, and a hold with an order can no longer be released.
- **Evidence:** `./mvnw verify` passes and the OpenAPI snapshot did not change. The tests complete purchases of both section types with the real Ticketing, and give the answers of Payments themselves. In disposable copies, each protection was removed and its tests failed: the version in the update of the order, the active status when locking the hold, the record of the message, not counting numbered seats as sold, and returning a refund from the sold places. With 1,000,000 orders, a page of the list uses only indexes.
- **Learned:**
  - At `DEBUG`, Spring writes the rejected values of a request, so an invalid payment token or name reached the log. That logger now has a level of its own.
  - With JPA in the application, Spring wraps an `IllegalStateException` that leaves any repository, also the ones that use `JdbcClient`.
  - A sold seat keeps its hold, which already makes it unavailable. Counting it in the section too would take it twice.
- **Known limits:** nothing ends an order whose authorization never arrives, and a message whose handling failed is delivered again only after a restart. Both come in PR 3. Until S1-13, `core` has no Payments, so no order gets past its first state outside the tests.
- **Pending:** the guided code review by the maintainer.
- **Next:** PR 3 adds the deadline, the alert and the recovery.

### 2026-12-25. S1-07, catalog

[PR #23](https://github.com/tomas-carrion-dev/butaca/pull/23)

- **Done:** an organizer creates a draft, publishes it and changes its sales policy. Anyone lists the shows that have not started, searches them by title or venue, and opens them. Booking receives the inventory and each change of the policy. With `BUTACA_SAMPLE_DATA=true`, `core` publishes 24 fictional shows in an empty catalog. The website reads them, so its sample server is gone, and it says the time zone next to each time.
- **Evidence:** `./mvnw verify` and `npm run verify` pass, and the OpenAPI snapshot did not change. In disposable copies, each protection was removed and its test failed: the lock of the show, the organizer in the query, the escape of the search and the id in the order of the list. The packaged `core` started twice with the sample data and kept 24 shows. The website was checked against it at 360 and 1280 px.
- **Learned:**
  - Spring names a bean after its class without the package. Booking already had a `ChangeSalesPolicy`, so the use case of Catalog is `SetSalesPolicy`.
  - PostgreSQL keeps microseconds and Java nanoseconds. Dates are cut when they arrive. Otherwise the same policy sent twice looked like a change.
  - An SQL update of a row that Hibernate has in memory leaves the old values there, and the next change writes them back. The review found it: a show published and changed in one transaction became a draft again.
  - The date pipe of Angular leaves out the minutes of a zone, and India is at GMT+5:30. The website asks the browser instead.
- **Known limit:** a search of one or two letters cannot use the index of the text. With 200,000 shows, one without results read the whole table in 26 ms.
- **Next:** S1-18 adds the purchase.

### 2026-12-25. S1-08, payment provider simulator

[PR #22](https://github.com/tomas-carrion-dev/butaca/pull/22)

- **Done:** a separate application that authorizes, captures, voids, refunds and answers what happened with a key, with a ledger of its own. The payment token chooses how each purchase fails: declined, slow, late, answer lost or request lost. Its [README](../../backend/provider-simulator/README.md) has the API, the tokens and the maximum processing time.
- **Evidence:** `./mvnw verify` passes. The packaged application answered each behaviour to `curl`, against a disposable PostgreSQL. In disposable copies, each protection was removed and its test failed: the primary key of the operation, the lock of the authorization, the unique movement of each type, the single end of a hold, and saving which keys lost their first request.
- **Learned:**
  - Started inside the tests of `core`, the simulator finds Spring Security in the classpath and answers `401`. Its configuration excludes that part. It was checked in a disposable copy, and S1-13 will test it for good.
  - The statement that waits for a lock still sees the ledger from before the wait, so the movements are read in another one.
  - Spring cuts long values in its `DEBUG` logs. A test that looked for the token there passed without the protection until the request was made shorter.
- **Known limit:** it has no authentication, because it moves no real money. It must never be published.
- **Pending:** the guided code review by the maintainer. Its image and its database in Compose come with S1-22.
- **Next:** S1-13.

### 2026-12-25. S1-14, order states (PR 1 of 3)

[PR #21](https://github.com/tomas-carrion-dev/butaca/pull/21)

- **Done:** the rules of a purchase as plain Java. A state and a message give the new state and the actions to do, in order, or the message is ignored. An order that ends badly always has its reason. Nothing uses it yet: there are no tables, endpoints or messages.
- **Evidence:** `./mvnw verify` passes, with every branch of the new classes covered. One test checks every state with every message, and another sends random messages to 10,000 orders and prints its seed. In disposable copies, returning the places at the deadline, accepting an authorization while voiding, and voiding a paid order each made both tests fail. A new message or a new state did not compile.
- **Learned:** each state names the messages it ignores. With a `default` branch, a new message would be ignored without anybody deciding it.
- **Known limits:** rule 5 of [`flows.md`](../architecture/flows.md) needs `ShowCancelled`, so it comes in stage 2. Until then a refund is accepted only while refunding. The alert of rule 2 does not exist yet either. In PR 3, a scheduled job logs once each order that stays too long in `CAPTURING`, `VOIDING`, `ISSUING` or `REFUNDING`.
- **Pending:** the guided code review by the maintainer.
- **Next:** PR 2 saves the state with its messages and records the ignored ones. PR 3 adds the deadline, the alert and the recovery.

### 2026-12-24. S1-12, numbered seat holds

[PR #20](https://github.com/tomas-carrion-dev/butaca/pull/20)

- **Done:** a buyer can hold specific seats of a numbered section, all or none. The error lists the taken seats, and availability says which ones are taken. Releasing and expiring free them. Booking also keeps the title, the venue and the names of the sections from `ShowPublished`, because S1-14 needs them and that message is not repeated.
- **Evidence:** `./mvnw verify` passes and the OpenAPI snapshot did not change. In disposable copies, each protection was removed and its test failed: the condition of a free seat, the ordered lock with `SKIP LOCKED`, the rollback when a seat is missing, the return when expiring and when releasing, and the three unique keys of the seats.
- **Learned:**
  - Locking the seats one by one in random order ended in deadlocks and lock timeouts. In one statement, with `ORDER BY id` and `SKIP LOCKED`, there was none.
  - The seat is its own inventory. A counter in the section would make the buyers of different seats wait for each other.
- **Known limit:** a seat can be reported as taken while its hold is about to be undone, so two crossed requests can both be rejected. [ADR 0004](../adr/0004-inventory-concurrency.md) accepts it.
- **Pending:** the guided code review by the maintainer.
- **Next:** S1-14, after S1-13.

### 2026-12-24. S1-15, ticketing

[PR #18](https://github.com/tomas-carrion-dev/butaca/pull/18)

- **Done:** Ticketing issues the tickets of an order from `OrderConfirmed`, all or none, and answers with `TicketsIssued` or `TicketIssueFailed`. A buyer lists their tickets and gets the signed content of the QR code. Gate staff check it in, and each ticket lets one person enter. `core` now needs `BUTACA_TICKET_SIGNING_KEY` to start.
- **Evidence:** `./mvnw verify` passes and the OpenAPI snapshot did not change. In disposable copies, each protection was removed and its test failed: the `VALID` condition of the check-in, the comparison of the whole text, the order of the seats, both unique constraints, the deletion when a seat is taken, the buyer of the credential, and the order of the error handler. The packaged `core` started with a key, and refused to start without one or with a short one.
- **Learned:**
  - Comparing the decoded signature is not enough. Base64 ignores some bits of the last character, so some altered codes were accepted. The code is written again and compared as text.
  - Orders that ask for the same seats must insert them in the same order. Without it, PostgreSQL reported deadlocks.
  - Spring prints the value of a property that fails its validation. The signing key is checked by its adapter, whose message never has the key.
- **Known limit:** changing the key makes every earlier code invalid. S1-22 sets a stable key for each environment.
- **Next:** S1-14 publishes `OrderConfirmed`, S1-19 draws the QR code and S1-21 adds the check-in page.

### 2026-12-24. S1-17, show pages

[PR #17](https://github.com/tomas-carrion-dev/butaca/pull/17)

- **Done:** the list of shows, with search and pages, the page of one show, with its sections, prices, places left and limit, and the header of the website. Each one has its loading, empty, error and success states. A small server with fictional shows answers instead of `core` until S1-07, which deletes it.
- **Evidence:** `npm run verify` passes. The initial bundle grew to 381 kB, 19 kB under the warning; the list adds 63 kB and the page of a show 6 kB. In Chrome, 18 states at 360 and 1280 px, with normal text and at 200%, had no horizontal scroll and no axe violations. In disposable copies, each protection was removed and its test failed: cancelling the previous search, emptying the list when the search changes, keeping what is typed while the address changes, not cancelling the visit to a chosen show, and the tokens test with a raw colour in `features/`.
- **Learned:**
  - The address is the only source of the search, but it arrives late. If the field simply copied it, it would delete the letters typed in the meantime.
  - A search that waits for a pause can start after the buyer chose a show, and cancel that visit while the page is still loading.
- **Decided by the maintainer:** the list does not say that a show is sold out, because `ShowSummary` does not include it. The page of the show does. The list adds it in stage 2, with `AvailabilityChanged`.
- **Not included:** holds, quantity and seats belong to S1-18 and S1-20. It was not tried with a real screen reader, Firefox or Safari.
- **Next:** S1-07 replaces the sample data, and S1-18 adds the purchase.

### 2026-12-24. S1-11, purchase limit

[PR #19](https://github.com/tomas-carrion-dev/butaca/pull/19)

- **Done:** Booking counts the tickets of each buyer in each show, in the same transaction as the hold, and rejects what exceeds `maxTicketsPerBuyer`. Releasing and expiring return the allowance. `SalesPolicyChanged` changes the limit and the opening of the sale, and the allowance endpoint says what a buyer can still get.
- **Evidence:** `./mvnw verify` passes and the OpenAPI snapshot did not change. In disposable copies, each protection was removed and its test failed: the two conditions of the limit, the order of the allowances, the return when expiring and when releasing, and the version of the policy.
- **Learned:**
  - A sweep locks all its allowances in order, and then all its sections in order. Without the first order, parallel sweeps and buyers ended in deadlocks or lock timeouts.
  - `FOR UPDATE` on a section also blocks the foreign key check of a new hold. An `UPDATE` of its counter does not, so a test that imitates one uses `FOR NO KEY UPDATE`.
- **Known limit:** two requests of one buyer for the same show wait for the same allowance row. More than 2 seconds answers `500`, with everything rolled back, as with the row of the section.
- **Pending:** the guided code review by the maintainer.
- **Next:** S1-12.

### 2026-12-24. S1-10, general admission holds

[PR #14](https://github.com/tomas-carrion-dev/butaca/pull/14)

- **Done:** Booking creates its inventory from `ShowPublished`. A buyer can place, read and release a hold in a general admission section, and a job returns the places of expired holds. Availability takes one query. Seats of a numbered section still answer `501`.
- **Evidence:** `./mvnw verify` passes and the OpenAPI snapshot did not change. In disposable copies, each protection was removed and its test failed: the capacity condition, with and without the `CHECK`; the active status when releasing and when expiring; the order of the sections; the unique key; and the order of the error handler.
- **Learned:**
  - Expiry jobs that update several sections must always do it in the same order. Without it, parallel jobs ended in deadlocks or lock timeouts.
  - Spring has no exception of its own for a lock timeout of PostgreSQL. The adapter checks the SQLState `55P03`.
- **Known limit:** a request that waits more than 2 seconds for the row of its section answers `500`, with everything rolled back. Stage 3 measures it.
- **Pending:** the guided code review by the maintainer.
- **Next:** S1-11.

### 2026-12-24. S1-16, visual direction

[PR #16](https://github.com/tomas-carrion-dev/butaca/pull/16)

- **Done:** the maintainer chose the "Ticket" direction, with another page background and the seat shape of the other proposal. It is in [`design.md`](../product/design.md), as tokens, two self-hosted fonts and six components: button, field, message, dialog, ticket card and seat.
- **Evidence:** `npm run verify` passes. A test calculates the contrast of every allowed pair, and another one rejects raw values in the shared components; both failed with a wrong value. The components were checked in Chrome at 360 and 1280 px, with the keyboard and with axe.
- **Known limit:** jsdom has no modal dialogs, so the focus and the Escape key were checked in Chrome with a script that is not in the repository. S1-24 can automate it.
- **Next:** S1-17 builds the show pages with these components.

### 2026-12-24. S1-09, identity and permissions

[PR #15](https://github.com/tomas-carrion-dev/butaca/pull/15)

- **Done:**
  - API: it validates the tokens of Keycloak, has one table of permissions and denies everything else. `401`, `403` and the errors outside the controllers are Problem Details.
  - Website: login with PKCE through `oidc-client-ts`, tokens in memory, session recovered after a reload, renewal, logout, interceptor and guard by role.
  - Tests of other modules use `Accounts` to act as a buyer, an organizer or gate staff.
- **Evidence:** a test walks through every registered endpoint with each role, and another sends six kinds of wrong token to the real server. In Chromium, against Compose and the packaged `core`, the three accounts logged in, reloaded, renewed and logged out. No token was in the storage, the addresses or the logs. Each protection was removed in a disposable copy and its test failed. The initial bundle grew from 193 kB to 308 kB.
- **Learned:**
  - Spring Security also filters the internal error page. If it is denied, a `400` of the server becomes a `401`.
  - When the keys of Keycloak cannot be read, Spring answers `500` and not `401`, but without Problem Details. Our own error page adds them.
  - The logout of the library puts the ID token in the address. We send a form instead.
  - Keycloak does not put the roles in the ID token unless the client asks for it.
  - Spring Security waits up to 30 seconds for the keys of Keycloak, and the requests wait in line. With an address that never answered, the second one took 60 seconds. The limit is now 2 seconds.
  - After the computer sleeps, the warning before the expiry of a token and the expiry arrive together. Ending the session at the expiry deleted the refresh token that the renewal needed.
- **Review:** each finding was reproduced before changing anything. Fixed: the two points above, a logout without an address, which sent the ID token to our own website, a failed logout without a message, and wildcards in the return addresses of Keycloak.
- **Decided by the maintainer:** CI accepts one finding of CodeQL, "CSRF protection disabled", only in `SecurityConfiguration`. The API uses no cookies and no session. The exception goes away if the API ever accepts cookies.
- **Not included:** registration, pages for each role, the Content Security Policy and the configuration per environment. The last two belong to S1-22.

### 2026-12-24. S1-26, persistence base

[PR #12](https://github.com/tomas-carrion-dev/butaca/pull/12)

- **Done:** `core` connects to PostgreSQL with statement and lock timeouts, runs one migration folder per module and persists Modulith's event registry, which deletes completed publications. Integration tests use Testcontainers. The JVM runs in UTC. No business tables yet.
- **Evidence:** `./mvnw verify` passes. The packaged jar started against the Compose database as `butaca_core`, and a second start ran no migration. In a disposable copy, removing each protection made its test or the start fail.
- **Next:** each module adds its tables from `V2` on.

### 2026-12-24. Cache of the dependency check

[PR #10](https://github.com/tomas-carrion-dev/butaca/pull/10)

- **Done:** the **Dependencies** job of CI keeps its own Maven cache. When a `pom.xml` changes, it starts from the previous cache and downloads only what is new.
- **Why:** Maven Central answered `429` to that job after #8 and #9. It downloaded the CycloneDX plugin on every run, because the job that saved the shared cache never uses it.
- **Evidence:** with the cache restored, the job took 18 s instead of 35 s.
- **Known limit:** GitHub deletes a cache after 7 days without use. The next run then downloads everything and can get a `429` again; run the job again.

### 2026-12-24. S1-06, contracts

[PR #7](https://github.com/tomas-carrion-dev/butaca/pull/7), [PR #8](https://github.com/tomas-carrion-dev/butaca/pull/8), [PR #9](https://github.com/tomas-carrion-dev/butaca/pull/9), [PR #11](https://github.com/tomas-carrion-dev/butaca/pull/11)

- **Done:**
  - #7: money, six identifiers and the 16 messages of stage 1.
  - #8: errors as Problem Details, the current account, the OpenAPI snapshot and the HTTP contract of Catalog.
  - #9: the HTTP contract of Booking and Ticketing, with 12 new types of problem. The snapshot covers the 16 endpoints of stage 1. The controllers validate and answer `501`.
  - #11: the frontend types, generated from the snapshot with `openapi-typescript`. `npm run lint` fails if they do not match it.
- **Evidence:** tests compare the snapshot with the code, and the real JSON with the snapshot. Each protection was removed in a disposable copy and its test failed. In #9 there were 58 violations, plus one for each fix of its review. In #11 the lint failed with a changed snapshot and with an edited generated file, and a wrong use of a type failed the build.
- **Learned:**
  - Without a resolver for the current account, Spring filled the buyer from the query string, and anyone could act as another person.
  - A validation of several fields runs even when some are missing. Assuming the contrary caused a `500` in #8.
  - springdoc drops the successful response of an operation that declares its errors. Three operations of #9 had none until a test noticed.
  - Without an idempotency key, a lost answer of `POST /holds` would spend the allowance of the buyer until the hold expires. The planned contract only required the key for orders.
  - `openapi-typescript` 7.13.0 asks for TypeScript 5 as a peer and the project uses 6, so `npm` refuses to install it. An override in `package.json` solves it. Remove it when the generator accepts TypeScript 6.
- **Review:** each finding was reproduced before changing anything. One of #9 changed an approved contract, so the maintainer decided it: `show-not-on-sale` also covered a show that had started, and that is now `sales-closed`.
- **Decided by the maintainer:** the names and contracts, and splitting the task into four PRs.
- **Not included:** HTTP services, interceptors, error handling and pages. Roles, and gate staff for `POST /check-ins`, belong to S1-09.

### 2026-12-24. S1-04, local environment

[PR #6](https://github.com/tomas-carrion-dev/butaca/pull/6)

- **Done:** PostgreSQL 18, Keycloak with an imported realm, and Nginx, with one command. Two networks, health checks, memory limits, volumes and passwords generated on the first start.
- **Evidence:** the 17 checks of `infra/verify.sh` pass on a disposable copy, with Docker Desktop on Windows. Broken copies failed as expected: PostgreSQL in the edge network or with a published port, a database role that is a superuser, has another password or does not own the database, an extra account, a role without an account, a written password, regenerated passwords, a missing volume and a redirect to the wrong port.
- **Learned:**
  - With Docker Desktop, a port published only for this computer can also be reached from a container of another network, through the host. PostgreSQL is therefore not published by default, and a second file does it on purpose.
  - The first version of the network check passed with PostgreSQL inside the edge network, because it only tried the address of the other network. It now tries its name and all its addresses.
  - Compose looks for `.env` next to `compose.yaml`, not in the folder where the command runs.
  - A temporary folder of a container keeps the permissions of the image, so Nginx could not write as a normal user until they were set.
  - The PostgreSQL image accepts any password over the loopback address. A check of the password has to use the network address.
- **Review:** each finding was reproduced before changing anything. Fixed: Nginx redirected to the port of the container, an interrupted start could leave a wrong password forever, and three checks passed without proving anything. Not applied: larger buffers for the headers of Keycloak. The largest response of a browser login measured 2.3 kB, and the limit is 4 kB.
- **Decided by the maintainer:** CI does not run `infra/verify.sh`. Whoever changes `infra/` runs it by hand. Until S1-24 runs in CI, nothing starts this environment on Linux.
- **Not included:** Nginx only serves the login. The website and the API join in S1-22. The client that the website uses to log in belongs to S1-09.

### 2026-12-24. S1-05, continuous integration

[PR #4](https://github.com/tomas-carrion-dev/butaca/pull/4)

- **Done:** one workflow that runs only the changed areas: tests, coverage of changed lines, SAST, dependencies, secrets and commit messages. Local hooks for secrets and commit messages. The rules of `develop` and `main` require the `CI result` check.
- **Evidence:** the first run passed on Linux in 91 seconds. The same commands failed on a disposable clone with a broken test, uncovered code, a fake secret, vulnerable dependencies and wrong commit messages. CodeQL detected a deliberate injection in Java and in TypeScript. Its analysis of the workflows was only seen passing.
- **Learned:**
  - A required check from a workflow with path filters never starts, which blocks the merge. One job that always runs gives the result instead.
  - JaCoCo writes no report for a module without tests, so its new code would not count. CI merges the coverage of all modules.
  - OSV-Scanner cannot resolve a Maven build with several modules. Maven lists the dependencies and the scanner reads that list.
  - OSV-Scanner looks for exceptions only next to each scanned file. CI passes it the `osv-scanner.toml` of the root, when there is one.
- **Review:** each finding was reproduced before changing anything. Fixed: exceptions for vulnerabilities, commits titled "Merge", dependencies of an unchanged area, the JDK that CodeQL uses, unpinned Python packages, and jobs skipped by mistake.
- **Exception:** `frontend/package.json` was outside the task. The maintainer approved adding the coverage provider.
- **Decided by the maintainer:** `src/main.ts` does not count for coverage, because no unit test can load it. `app.config.ts` does count.

### 2026-12-24. S1-03, frontend base

[PR #2](https://github.com/tomas-carrion-dev/butaca/pull/2)

- **Done:** Angular 22 workspace with one lazy page, import boundaries, accessibility rules, strict types, format and size budgets.
- **Evidence:** on a clean copy, 8 lint rule tests, 1 page test and the build pass. Deliberate violations of boundaries, types, templates and budgets fail. The page opened in Chromium without console errors or warnings. Initial size: 193 kB, 54 kB compressed.
- **Learned:** Angular measures budgets uncompressed, and `performance.md` expressed them compressed. The limits are now 400 kB for the warning and 500 kB for the error.

### 2026-12-24. S1-02, backend base

[PR #1](https://github.com/tomas-carrion-dev/butaca/pull/1)

- **Done:** Maven build with JDK 25, `shared-kernel`, `contracts` and `core` with four empty modules. Architecture, format, lint, compiler and coverage checks.
- **Evidence:** 24 tests pass, also on a clean copy with Maven running on Java 21. Each kind of check was seen failing with a deliberate violation.
- **Learned:**
  - The format check depended on each computer's Git settings. It now always uses LF.
  - `standards.md` claimed that CI detected shared tables and boolean parameters. No tool does, so both are now checked in the review.

### 2026-12-24. S1-01, public repo base

- **Done:** licence, README, templates, line endings and ignored files. Public repo with `main` and `develop`, branch rules, secret scanning and push protection.
- **Evidence:** the private notes are in no commit, and Gitleaks found no secrets in the history.
- **Learned:** the branch rules required four checks that do not exist in this repo, which blocked every PR. They were removed until S1-05 adds the real ones.
- **Exception:** the first four commits went directly to `main` and `develop`, because there was no branch to compare with. Everything since then goes through a PR.
- **Decided by the maintainer:** the rule of `develop` keeps its exception for administrators, because the maintainer is the only one. `main` has no exceptions. AI agents still never push to either branch.

### 2026-12-24. Planning

- **Done:** vision, architecture, contracts, invariants, engineering guides, ten accepted ADRs, roadmap, risks and the stage 1 backlog of 25 tasks.
- **Evidence:** versions checked against official registries. Links, diagrams and task dependencies checked automatically.
- **Decided by the maintainer:**
  - Stage 3 is not split: it is published complete.
  - The purchase limit per buyer is configurable for each show. It became invariant 8 and replaced discount coupons.
  - Load tests have strict limits and never start on their own.
  - Hosting is decided before stage 3 closes.
- **Corrected in the original idea:**

| Problem | Solution | Where |
|---|---|---|
| An open circuit allowed a second provider even with an unresolved attempt, which could charge twice | No fallback while any attempt is unresolved | [ADR 0005](../adr/0005-payment-outcomes-and-fallback.md) |
| The deadline could release a seat whose payment outcome was unknown | It asks the provider; seats wait for a definite answer | [`flows.md`](../architecture/flows.md) |
| A refund did not return the seats already marked as sold | The refund returns them to stock | [`flows.md`](../architecture/flows.md) |
| Two services could refund the same cancelled purchase | Only Payments refunds, once per payment | [`flows.md`](../architecture/flows.md) |
| Staging and production would have received different images | The release candidate is built once | [ADR 0009](../adr/0009-git-flow-and-build-once.md) |
| Booking and Ticketing formed a dependency cycle | Messages live in `contracts` | [ADR 0006](../adr/0006-events-in-process-first.md) |
| Tracing arrived after the saga that needs it | Basic traces move to stage 2 | [`roadmap.md`](roadmap.md) |

## Entry template

```markdown
### YYYY-MM-DD. S1-00, title

[PR #0](link)

- **Done:**
- **Evidence:** what was run and its result
- **Learned:** surprises and corrected mistakes, or omit
```
