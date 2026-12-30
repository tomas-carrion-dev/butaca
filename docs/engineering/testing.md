# Testing guide

Read before writing tests. The tests that prove each invariant are listed in [`invariants.md`](../architecture/invariants.md).

## Levels

| Level | Tool | Proves | Runs |
|---|---|---|---|
| Domain | JUnit | Rules and state transitions | Every PR |
| Architecture | ArchUnit, Spring Modulith | Boundaries and cycles | Every PR |
| Integration | Testcontainers | SQL, security, listeners | Every PR |
| Concurrency | JUnit, Testcontainers | Invariants under races | Every PR |
| Failure | Provider simulator, Toxiproxy from stage 3 | Invariants under faults | Every PR. Long runs by hand |
| Contract | OpenAPI snapshot and, from stage 2, [stored examples of the messages](data-messaging.md#format-of-the-messages-from-stage-2) | Compatibility | Every PR |
| Component | Vitest, Testing Library | Interface behaviour | Every PR |
| End to end | Playwright, axe | A few complete journeys and the accessibility of each page | Every PR that changes code, and the candidate of a version |
| Load | k6 | Capacity and limits | By hand, from stage 3. See [`load-testing.md`](../planning/load-testing.md) |

## Coverage

- Changed lines need at least 80% coverage. Domain packages need at least 90% branch coverage.
- Coverage finds untested code; it does not prove quality. Invariant tests come first.

## Concurrency tests

- Start all threads together with a barrier.
- Repeat with different interleavings. One pass proves little.
- Assert the final state in the database, not only the responses.
- Always check both sides: exactly one winner, **and** every loser received a clear answer.
- Print the seed when the test uses randomness.

- End with the check of the invariants, for the shows of the test: `assertEverythingAddsUp` in Booking, `assertChargedOnce` in Payments and `assertTicketsAddUp` in Ticketing. If it finds data that the test wrote by hand, correct that data and never the rule. Only a ticket of an order that the test invented is declared, with `CheckedShow.withInventedOrder`.

## Random runs

`RandomPurchasesTest` buys at random with everything real, while things fail. `verify` does one short run with a new seed. From `backend/`:

| Command | What it does |
|---|---|
| `./mvnw test -pl core -am -Dtest=RandomPurchasesTest -Dsurefire.failIfNoSpecifiedTests=false -Dinvariants.runs=20` | 20 runs, each with its own seed |
| The same with `-Dinvariants.seed=<seed> -Dinvariants.runs=5` | 5 runs with that seed |

- A failure prints its seed and the exact command to repeat it.
- **A seed repeats what each buyer decides, not the exact order between threads.** Which listener fails and which message is repeated also depend on that order. So a seed may need several runs to fail again, and a run that passes proves nothing about the one that failed.
- Never repeat a failure until it passes. Keep the seed and the rows, and find the cause.
- Do not run more than two processes at once. With a loaded computer, the times of the simulator no longer hold and the result says nothing.

## Failure tests

- The provider simulator keeps its own ledger. It is the independent witness for "at most one effective charge".
- Cover both ambiguous cases: the provider processed the request and the answer was lost, and the request never arrived.
- Restart tests stop the process after each persisted step and check that the order finishes.
- In stage 2, the [failure table](../planning/stage-2.md#s2-17-failure-table-and-stage-close) covers each service stopped at each step of the purchase.

## Tests with several programs

The classes are in `com.butaca.core.programs`, in the tests of `core`. Each program runs in the process of the test, with its own database and its own Kafka.

| Class | What it does |
|---|---|
| `Program` | Starts a program, stops it and starts it again with the same data, while the others go on |
| `Butaca` | Joins the programs that form Butaca, and knows which one has each module. Today all are in `core` |
| `ModuleDatabases` | Says where to read the tables of each module. A query reads only one module |
| `MessagesOnTheirWay` | The only place that decides whether a message is still on its way |

- **When a module leaves `core`,** change which program and database it has in `Butaca`. The checks of the invariants stay the same.
- **Give each program its own configuration name and migration folder,** as `provider-simulator` does. Otherwise, one reads the files of the other, because they share the classpath.
- **`backend/messaging` configures every program that shares the classpath.** One without the event registry excludes `EventRegistryAutoConfiguration` in its own configuration. `backend/web` does the same with every API: one that is not of Butaca excludes `WebAutoConfiguration`.
- **Spring Modulith ignores the test classes.** An invented program of a test cannot use it.
- **Never check the name of the program in the logs.** There is one for the whole process, so it can be the one of another program.
- **An empty event registry is not enough with Kafka.** A message leaves it when Kafka confirms it, before anyone handles it. `MessagesOnTheirWay` also asks Kafka for the progress of every group that the programs declare in their `IncomingMessages`. A message in the dead letters counts as not handled.
- **A test that needs two services in its classpath** goes to `backend/system-tests`, a module that depends on all of them and that no other one uses. It does not exist yet: today only `core` has modules of Butaca, and its jar is executable, so no other module can use it as a library.

`SeveralProgramsTest` is the example: two programs with two databases, and one of them stops and starts again.

## Tests with Kafka

The ones of `core` prove what a message does. The ones of `backend/messaging` prove what happens when Kafka itself fails.

In `core`:

- **A context that sends or receives messages has `@KafkaTest`.** The others do not start Kafka or look for one, so what they publish for it does not leave.
- **One Kafka for each database, never one for all.** Two programs with the same Kafka share the consumer group, and a message would end in the database of the other. `Butaca.start` receives the Kafka of its database. If that database belongs to a context that is running, give it another Kafka: `RestartAtEveryStepTest` does it.
- `MessageFaults` fails and holds what arrives through Kafka. There, a failure at the end is outside the transaction: the work is saved, and Kafka does not know it.
- A group handles one message at a time. Holding one also holds the ones behind it. To hold several, use `holdNextOnItsWay` or `holdAllOnTheirWay`: they stop each message before it leaves for Kafka, in its own thread.
- A message that fails stops its group during its wait, 1 second at first. A test with many failures needs a shorter `butaca.messaging.shortest-wait`, and more attempts if they are random.
- To repeat a message at once, give each copy its own id. Modulith takes equal messages that leave at the same time for the same one, and the rows of the others stay unfinished.
- A message in the dead letters counts as not handled for ever. A test that sends one there creates that topic again when it ends, as `TicketingLogsTest` does. Otherwise, the next tests of its context would wait in vain.
- `MessageExamplesTest` fails if `core` declares a message without its [stored example](data-messaging.md#format-of-the-messages-from-stage-2).
- The image is `apache/kafka-native`, only for these tests: the same version, compiled to start sooner.

In `backend/messaging`:

- `Servers` has one Kafka and one PostgreSQL for all of them, with fixed ports: a test can stop one and start it again at the same address.
- Each test has its own topic and group, from the name of its service.
- A process that dies does not close its consumer, and Kafka waits 10 seconds for it. Give more than that to a test that starts it again.

## End-to-end tests

They are in `frontend/e2e/`, and a real browser goes through the website, `core`, the payment provider simulator, Keycloak and PostgreSQL in their containers. The first time, run `npm ci` and `npx playwright install chromium` from `frontend/`. Then, from the root, in Bash (Git Bash on Windows):

| Command | What it does |
|---|---|
| `bash frontend/e2e/run.sh` | Builds the images, runs every test once on a disposable copy of the environment and deletes it |
| `bash frontend/e2e/run.sh door --repeat-each=10` | Only one file, 10 times. Playwright receives every argument |
| `BUTACA_VERSION=0.1.0 bash frontend/e2e/run.sh` | Tests the images of a published version, without building anything |

- **It never uses your environment.** The copy has its own name, `butaca-e2e`, and port, 8097. The tests do not start without the variables that the script gives them.
- **In CI, a PR that changes `frontend/e2e/` runs each test 10 times.** Any other runs them once. There are no retries.
- Each test creates its own show, with a title that nobody else has. The buyer is the same in all, so look for a purchase by the title of its show.
- Look for elements as a person does: by role, label or text. Wait for a condition, never for a time.
- The console of the browser stays empty. Anything that a page writes there fails the test, such as an error of the content policy. Only the answers with an error are allowed, because some tests want one.
- `accessibility.spec.ts` has the list of the pages and states that axe checks, at 360 and 1280 px, with the rules A and AA of WCAG 2.0, 2.1 and 2.2. The pages of Keycloak are not ours, so they are not checked. axe finds only part of the problems: it does not replace a keyboard or a screen reader.

To read a failure, run `npx playwright show-report` from `frontend/`. The report has the error, a screenshot and a trace, which shows the page and the requests at each step. The logs of the containers are next to it, in `playwright-report/containers.log`. In CI, download `end-to-end-report` from the page of the run, unzip it and pass its folder to the same command.

## Test data

- Use builders with valid defaults. Each test states only what matters to it.
- Tests never depend on order or on data from another test.
- All names, documents and emails are fictional.

## Flaky tests

A flaky test in inventory or payments is treated as a possible invariant bug. Investigate it before merging. Do not add automatic retries to hide it.
