# Butaca: instructions for AI agents

Ticketing platform for high-demand shows. Portfolio project. Current state and open items: [`docs/planning/progress.md`](docs/planning/progress.md).

## Mandatory reading

1. [`docs/engineering/standards.md`](docs/engineering/standards.md), before any change or review.
2. The guide for the area you touch:

| You touch | Read first |
|---|---|
| `backend/` | [`java-spring.md`](docs/engineering/java-spring.md) |
| `frontend/` | [`angular.md`](docs/engineering/angular.md) |
| SQL, migrations, events, Kafka | [`data-messaging.md`](docs/engineering/data-messaging.md) |
| Tests | [`testing.md`](docs/engineering/testing.md) |
| Hot paths, pools, caches, bundle size | [`performance.md`](docs/engineering/performance.md) |
| Holds, orders, payments, tickets | [`invariants.md`](docs/architecture/invariants.md) and [`flows.md`](docs/architecture/flows.md) |

3. Your task in [`docs/planning/stage-2.md`](docs/planning/stage-2.md). The index of all documents is [`docs/README.md`](docs/README.md).

## Permanent rules

- Everything in this repo is in English. Talk to the maintainer in Spanish.
- Work only on the assigned task and its files. If a requirement is unclear or contradicts a document, stop and ask.
- Never weaken an invariant, a test or a CI check to make progress.
- Never commit secrets or details of private infrastructure. This repo is public.
- Never run load tests on your own initiative. See [`load-testing.md`](docs/planning/load-testing.md).
- Never publish a number that was not measured.
- Branch from `develop` as `feature/` or `fix/`. Never push to `main` or `develop`.
- Only the coordinating agent merges, into `develop` or `main`, and publishes versions, with every check green. The maintainer [delegated it](docs/adr/0014-one-version-per-phase.md). No other agent does it. [The steps](infra/README.md#publish-a-version).
- Conventional Commits in English, small and on one topic. No co-author lines or tool attribution.
- When a task is finished, mark it in `stage-2.md` and add an entry to `progress.md`, in the same PR.
- Say what you did not do or could not verify.

## Reviewing a pull request

Check, in this order: invariants, security, module boundaries, tests, performance, readability. Cite the rule from `standards.md` for each finding. Mark each one as **blocking** or **suggestion**. Do not repeat what CI already reports.

## Commands

Backend, from `backend/`. Requires JDK 25 installed; Maven finds it even if it runs on another version. On Windows use `mvnw.cmd`.

| Command | What it does |
|---|---|
| `./mvnw verify` | Format, lint, compilation, tests, architecture and coverage |
| `./mvnw spotless:apply` | Formats the code |
| `./mvnw test -pl core -am -Dtest=ModulesTest -Dsurefire.failIfNoSpecifiedTests=false` | One test class |
| `./mvnw test -pl core -am -Dtest=RandomPurchasesTest -Dsurefire.failIfNoSpecifiedTests=false -Dinvariants.runs=20` | Random purchases with failures and restarts, 20 seeds. [How to repeat one](docs/engineering/testing.md#random-runs) |
| `./mvnw test -pl core -am -Dtest=OpenApiSnapshotTest -Dsurefire.failIfNoSpecifiedTests=false -Dopenapi.update=true` | Updates the OpenAPI snapshot after a deliberate change of the API |

Frontend, from `frontend/`. Requires Node.js 24.15 or later in the 24 line.

| Command | What it does |
|---|---|
| `npm ci` | Installs the exact versions of the lock file |
| `npm run verify` | API types check, lint, format, lint rule tests, tests and build with budgets |
| `npm run format` | Formats the code |
| `npm run api:types` | Generates the API types again after a change of the OpenAPI snapshot |
| `npm run api:check` | Fails if the API types do not match the snapshot. `npm run lint` runs it first |
| `npm start` | Development server at `http://localhost:4200` |

Local hooks, from the root. They need [Gitleaks](https://github.com/gitleaks/gitleaks#installing) and are enabled once per clone.

| Command | What it does |
|---|---|
| `git config core.hooksPath .githooks` | Checks secrets and the commit message on every commit |

[CI](.github/workflows/ci.yml) runs both `verify` checks for the areas that changed. It also checks the coverage of changed lines, known vulnerabilities, SAST, secrets and commit messages.

[Continuous delivery](.github/workflows/release.yml) runs only for `main`: a PR builds and tests the images of a version, and the merge publishes them.

Local environment, from the root. Requires Docker. Accounts, passwords and design are in [`infra/README.md`](infra/README.md).

| Command | What it does |
|---|---|
| `docker compose -f infra/compose.yaml up -d --wait` | Builds and starts everything, at `http://localhost:8090`, and waits until it is ready |
| `docker compose -f infra/compose.yaml down` | Removes the containers and keeps the data |
| `bash infra/verify.sh` | Checks the environment on a disposable copy. Run it after any change in `infra/` |
| `bash frontend/e2e/run.sh` | Runs the end-to-end tests on another disposable copy. [What it needs](docs/engineering/testing.md#end-to-end-tests) |

To run `core` outside Docker against the local database and Kafka, from the root in Bash (Git Bash on Windows). `java` must be version 25. It listens on `http://localhost:8091`.

```shell
docker compose -f infra/compose.yaml -f infra/compose.host-db.yaml up -d --wait postgres kafka keycloak nginx
(cd backend && ./mvnw -pl core -am clean package -DskipTests)
BUTACA_DB_PASSWORD="$(docker compose -f infra/compose.yaml exec -T postgres sh -c 'cat /run/butaca/core-password')" \
BUTACA_TICKET_SIGNING_KEY="$(openssl rand -base64 32)" \
BUTACA_SAMPLE_DATA=true \
  java -jar backend/core/target/core-*.jar
```

`BUTACA_TICKET_SIGNING_KEY` signs the QR codes. This command creates another key on each start, so the codes from before stop being valid. `BUTACA_SAMPLE_DATA` publishes fictional shows if there are none.

To log in on the website, leave that running and start `npm start` from `frontend/` in another terminal. Open `http://localhost:4200`: it sends `/api` to `core`. The accounts are in [`infra/README.md`](infra/README.md).

To run the payment provider simulator, follow [its README](backend/provider-simulator/README.md#run-it): it uses a disposable PostgreSQL and listens on `http://localhost:8092`.
