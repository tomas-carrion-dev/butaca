# Local environment

All of Butaca in containers: the website, the API, the payment provider simulator, Keycloak, PostgreSQL and Kafka. One command starts it, and everything is at `http://localhost:8090`.

It needs Docker with Compose. Run every command from the root of the repo.

| Command | What it does |
|---|---|
| `docker compose -f infra/compose.yaml up -d --wait` | Builds what changed, starts everything and waits until it is ready. The first time it downloads and builds for some minutes |
| `docker compose -f infra/compose.yaml down` | Removes the containers and keeps the data |
| `docker compose -f infra/compose.yaml down --volumes` | Also deletes the data and the passwords |
| `docker compose -f infra/compose.yaml logs core` | Shows the logs of the API |
| `bash infra/verify.sh` | Checks the environment on a disposable copy, in a few minutes. It also needs Node.js and curl. On Windows, use Git Bash. With `BUTACA_VERSION` before it, checks the images of that published version. Use the script of its tag: a newer one also checks what that version does not have |

## Addresses and accounts

| What | Where |
|---|---|
| Website | `http://localhost:8090` |
| API | `http://localhost:8090/api/v1` |
| Realm | `http://localhost:8090/auth/realms/butaca` |
| Keycloak console | `http://localhost:8090/auth/admin`, user `admin` |

The fictional accounts are `buyer`, `organizer` and `gate-staff`. Each one has the role of the same name, and all share one password.

The passwords are generated on the first start and never leave Docker. To read them:

```shell
docker compose -f infra/compose.yaml exec keycloak sh -c 'cat /run/butaca/demo-password'
docker compose -f infra/compose.yaml exec keycloak sh -c 'cat /run/butaca/admin-password'
docker compose -f infra/compose.yaml exec postgres sh -c 'cat /run/butaca/core-password'
```

The website logs in with the client `butaca-web`: public, with PKCE. Keycloak only returns to `/signed-in`, `/silent-login` and, after a logout, `/`. They must be of this website or of `http://localhost:4200`, where `npm start` listens. Its access tokens last 5 minutes and are for the audience `butaca-api`.

To change a port, copy [`.env.example`](../.env.example) to `infra/.env`.

## Run a published version

It downloads the images instead of building them. In Bash, with a version from the [releases](https://github.com/tomas-carrion-dev/butaca/releases) and the repo at its tag:

```shell
git checkout v0.1.0
export BUTACA_VERSION=0.1.0
docker compose -f infra/compose.yaml -f infra/compose.published.yaml up -d --wait
```

Use both files with `down` too. It has the same name, port and volumes as the environment built from the sources, so it replaces it and uses its data. The images are only for `amd64`.

Do not go back from `0.2.0` to `0.1.1` with the same data. The update gives the unfinished messages to the listener that sends to Kafka, which `0.1.1` does not have, so it would never deliver them.

They are ready to deploy, but this environment is not: see [development mode](#how-it-is-built).

## Publish a version

Only the coordinating agent does it, at the end of a phase and with every check green: [ADR 0014](../docs/adr/0014-one-version-per-phase.md). [`release.yml`](../.github/workflows/release.yml) follows [ADR 0009](../docs/adr/0009-git-flow-and-build-once.md): the images are built once, in the PR to `main`, and the merge gives the version to the ones that passed.

1. Create `release/0.1.0` from `develop`, and change the version of the backend and of the frontend in one commit:

   ```shell
   version=0.1.0
   (cd backend && ./mvnw -q org.codehaus.mojo:versions-maven-plugin:2.26.0:set -DnewVersion="$version" -DgenerateBackupPoms=false)
   (cd frontend && npm version "$version" --no-git-tag-version)
   ```

2. Open its PR to `main`. `Release candidate` builds the images, uploads them, downloads them by digest on two other machines, scans them, and runs `verify.sh` and the [end-to-end tests](../docs/engineering/testing.md#end-to-end-tests). A fix goes to the same branch and makes another candidate.
3. With every check green, merge it with a merge commit. The images get the tag `0.1.0`, and GitHub the tag `v0.1.0` and a release with the digests.
4. Bring `main` back to `develop` with a PR from `backport/0.1.0`, and change the version to `0.2.0-SNAPSHOT` in it, in the same way. With that name, CI skips what is the same as in `main`, because it was already tested.

An urgent fix does the same from `main`, as `hotfix/0.1.1`.

In the registry, `candidate-` images were only built and `tested-` ones passed. Both end with the hash of the content of the repo, which is how `main` finds the images of its own content. If the last step fails halfway, run it again: it repeats the same tags.

## PostgreSQL and Kafka from outside Docker

By default nothing outside the `data` network reaches PostgreSQL or Kafka. A backend that runs on the computer needs their ports, so add the second file:

```shell
docker compose -f infra/compose.yaml -f infra/compose.host-db.yaml up -d --wait postgres kafka keycloak nginx
```

The names at the end leave out the `core` of the containers, so yours is the only one that uses the database and receives the messages. If it was already running, stop it with `docker compose -f infra/compose.yaml stop core`.

PostgreSQL listens on `localhost:5433`: database `butaca`, user `butaca_core`. Kafka listens on `localhost:9094`. To change a port, use `infra/.env`. Running `up` without the second file closes both again. Use both files with `down` too, or an empty network stays behind.

It is a separate file because of what it costs. With Docker Desktop, a container of the `edge` network can then reach both through `host.docker.internal`. Only the password protects PostgreSQL, and nothing protects Kafka.

### Run `core` against them

In Bash, from the root. Git Bash on Windows. `java` must be version 25.

```shell
(cd backend && ./mvnw -pl core -am clean package -DskipTests)
BUTACA_DB_PASSWORD="$(docker compose -f infra/compose.yaml exec -T postgres sh -c 'cat /run/butaca/core-password')" \
BUTACA_TICKET_SIGNING_KEY="$(openssl rand -base64 32)" \
BUTACA_SAMPLE_DATA=true \
  java -jar backend/core/target/core-*.jar
```

It listens on `http://localhost:8091` and runs its migrations when it starts. Without `BUTACA_DB_PASSWORD` the start fails with `no password was provided`: the command above reads it. It also needs `BUTACA_TICKET_SIGNING_KEY`, which signs the QR codes. The command creates another key on each start, so the codes from before stop being valid. `BUTACA_SAMPLE_DATA=true` publishes fictional shows, only if the database has none.

## Messages that failed

A message that a service cannot handle goes to the dead-letter topic of its group, `<consumer-group>.dlq`, with an `ERROR` in the logs. It stays there until a person acts. [The rules](../docs/engineering/data-messaging.md#failures) say which ones arrive there. Today the groups are `booking`, `payments` and `ticketing`. The commands below use the first one.

To see which ones there are, where they come from and what failed, without their content, which can have names and payment tokens:

```shell
docker compose -f infra/compose.yaml exec -e KAFKA_HEAP_OPTS=-Xmx64m kafka \
  /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka:9092 --topic booking.dlq --from-beginning \
  --timeout-ms 10000 --formatter-property print.headers=true --formatter-property print.value=false
```

After fixing the cause, this returns all of them to the topics that they came from, with the same key, content and headers, and removes them from the dead-letter topic:

```shell
docker compose -f infra/compose.yaml exec core \
  java -Xmx64m -cp app.jar com.butaca.messaging.ReturnFailedMessages kafka:9092 booking.dlq
```

- One that fails again comes back to the dead-letter topic.
- Every group that reads the original topic receives them again. All of them accept repeated messages.
- If it stops in the middle, run it again.

On Windows, in Git Bash, write `MSYS_NO_PATHCONV=1` before the first command. Otherwise it changes the path of the program.

## Add a service

CI, the releases and `verify.sh` read the list of services from `compose.yaml`, with [`own-services.mjs`](own-services.mjs). To add one, change only this:

1. [`compose.yaml`](compose.yaml): the service, with `build`, `<<: *own-service` and a health check with `<<: *own-healthcheck`. Its image is `butaca-<service>`.
2. [`compose.published.yaml`](compose.published.yaml): its image, with `<<: *published` and `build: !reset null`. If you forget one, CI fails.
3. [`backend/Dockerfile`](../backend/Dockerfile): its `pom.xml`, its layers and its target, with the name of the service.
4. Its configuration: `spring-boot-starter-actuator` and the `readiness` group, [as in `core`](../backend/core/src/main/resources/application.yaml). With an API, `backend/web` already lets anyone read `/actuator/health/readiness`. Without one, it needs no security, and goes only in the `data` network.
5. Its database and its password: [`postgres/`](postgres) and [`secrets/generate.sh`](secrets/generate.sh), and `all_passwords` in `verify.sh`.
6. If the browser calls it, its path in [`website.conf.template`](nginx/website.conf.template).

## Review an update of Dependabot

[`dependabot.yml`](../.github/dependabot.yml) opens a PR to `develop` for the actions, the dependencies and the images. It does not see these, so change them by hand:

| When it changes | Change also, in the same PR |
|---|---|
| `postgres` in `compose.yaml` | The tests of `core`, `messaging` and the simulator, and the README of the simulator: `git grep 'postgres:18'` |
| `apache/kafka` in `compose.yaml` | The tests of `core`, with `apache/kafka-native`, the ones of `messaging`, and the table of versions of `java-spring.md`: `git grep 'apache/kafka'` |
| `maven` in `backend/Dockerfile` | The Maven wrapper, in `backend/.mvn/wrapper` |

Nothing updates the tools that CI downloads: Gitleaks, OSV-Scanner, CycloneDX and `diff-cover`. A major version of PostgreSQL is never proposed, because its data has to be migrated.

## How it is built

```mermaid
flowchart LR
    browser[Browser] -->|localhost:8090| nginx
    subgraph edge[edge network]
        nginx[Nginx, with the website] -->|/auth| keycloak[Keycloak]
    end
    subgraph data[data network, no way out]
        simulator[Provider simulator] --> postgres[(PostgreSQL)]
        kafka[(Kafka)]
    end
    nginx -->|/api| core[core, in both networks]
    core --> postgres
    core <-->|messages between modules| kafka
    core -->|payments| simulator
    core -->|keys of the tokens| keycloak
```

- **Passwords.** `secrets` runs first and creates the missing ones. Each application has a volume with only its own, as files, so `docker inspect` does not show them. The key that signs the QR codes is there too, so the codes stay valid after a restart.
- **Database of the simulator.** `provider-database` runs on each start and creates the role and the database if they are missing. That way an environment from before the simulator is updated with `up`, and keeps its data.
- **The simulator** has no authentication, so it is only in the `data` network and has no port.
- **Kafka** has no authentication either, so it is also only in the `data` network. It is one node, without copies, and keeps the messages for 7 days in its own volume. It does not create topics by itself: each service creates its own. `core` waits for it only when Compose starts both, so the sample shows go on sale soon. They can take a moment more after `up` ends. After that, `core` works and starts again without it, and its messages leave when it answers.
- **Database role.** The application uses `butaca_core`, which owns the database and is not a superuser.
- **Keycloak keeps nothing.** The realm file is the only source. The identifiers of the accounts are fixed there, so the data of a buyer still belongs to them after a restart.
- **Changes to the realm** apply when the container is created again: `docker compose -f infra/compose.yaml up -d --wait --force-recreate keycloak`. Changes made in the console are lost.
- **Development mode.** Keycloak runs with `start-dev` and without TLS. This environment is not meant to be published: every port listens only on this computer.
- **Images.** [`backend/Dockerfile`](../backend/Dockerfile) makes the two of Java and [`nginx/Dockerfile`](nginx/Dockerfile) the one of the website. They do not run as root and their file system is read-only, except the folders in memory. A change in a class only changes the last layer.
- **BusyBox in the Java images.** It is there only for the health check, as `wget`. Whoever already runs code inside the container can also use it as a shell. The scan does not see it, so its version is checked by hand when its digest changes.
- **One image for any address.** Nginx receives the ones of the API and of Keycloak when it starts, and writes the public one of Keycloak in the page. It also adds the [content policy](../docs/adr/0008-browser-authentication.md).
- **Logs.** The Java containers write one JSON object per line. Each request has a `correlationId`, which is also in its answer, as `X-Correlation-Id`, in its messages and in the logs of whoever receives them.
- **Health.** The Java services answer at `/actuator/health/readiness`, in their own port and only inside Docker: it says if they are ready and if their database answers, without details. It does not ask for Kafka, because they also work without it.
- **Stopping.** A service first stops receiving, then finishes what it has, and then closes its database. Docker waits longer than all of that before it kills it: [`compose.yaml`](compose.yaml) says how long and why.
- **Vulnerabilities.** CI scans the images with [`scan-image.sh`](scan-image.sh) and fails with a critical one that has a fix.
- **Memory.** The limits follow the budget of [`load-testing.md`](../docs/planning/load-testing.md), without swap. Kafka has 1 GB, half of it for its heap. At rest it used 397 MiB: `docker stats`, one minute after its first start, alone, without topics or clients, on Docker Desktop with 16 CPUs. Its highest point, with the health check, was 498 MiB.
