# Local environment

PostgreSQL, Keycloak and Nginx for development. The website and the API join as containers in S1-22; until then they run outside Docker.

It needs Docker with Compose. Run every command from the root of the repo.

| Command | What it does |
|---|---|
| `docker compose -f infra/compose.yaml up -d --wait` | Starts everything and waits until it is ready |
| `docker compose -f infra/compose.yaml down` | Removes the containers and keeps the data |
| `docker compose -f infra/compose.yaml down --volumes` | Also deletes the data and the passwords |
| `bash infra/verify.sh` | Checks the environment on a disposable copy, in about a minute. On Windows, use Git Bash |

## Addresses and accounts

| What | Where |
|---|---|
| Realm | `http://localhost:8090/auth/realms/butaca` |
| Keycloak console | `http://localhost:8090/auth/admin`, user `admin` |

The fictional accounts are `buyer`, `organizer` and `gate-staff`. Each one has the role of the same name, and all share one password.

The passwords are generated on the first start and never leave Docker. To read them:

```shell
docker compose -f infra/compose.yaml exec keycloak sh -c 'cat /run/butaca/demo-password'
docker compose -f infra/compose.yaml exec keycloak sh -c 'cat /run/butaca/admin-password'
docker compose -f infra/compose.yaml exec postgres sh -c 'cat /run/butaca/core-password'
```

The website logs in with the client `butaca-web`: public, with PKCE. Keycloak only returns to `/signed-in`, `/silent-login` and, after a logout, `/` of `http://localhost:4200`. Its access tokens last 5 minutes and are for the audience `butaca-api`.

To change a port, copy [`.env.example`](../.env.example) to `infra/.env`.

## PostgreSQL from outside Docker

By default nothing outside the `data` network reaches PostgreSQL. A backend that runs on the computer needs its port, so add the second file:

```shell
docker compose -f infra/compose.yaml -f infra/compose.host-db.yaml up -d --wait
```

It listens on `localhost:5433`: database `butaca`, user `butaca_core`. Running `up` without the second file closes the port again. Use both files with `down` too, or an empty network stays behind.

It is a separate file because of what it costs. With Docker Desktop, a container of the `edge` network can then reach PostgreSQL through `host.docker.internal`. Only the password protects it.

### Run `core` against it

In Bash, from the root. Git Bash on Windows. `java` must be version 25.

```shell
(cd backend && ./mvnw -pl core -am package -DskipTests)
BUTACA_DB_PASSWORD="$(docker compose -f infra/compose.yaml exec -T postgres sh -c 'cat /run/butaca/core-password')" \
BUTACA_TICKET_SIGNING_KEY="$(openssl rand -base64 32)" \
BUTACA_SAMPLE_DATA=true \
  java -jar backend/core/target/core-0.1.0-SNAPSHOT.jar
```

It listens on `http://localhost:8091` and runs its migrations when it starts. Without `BUTACA_DB_PASSWORD` the start fails with `no password was provided`: the command above reads it. It also needs `BUTACA_TICKET_SIGNING_KEY`, which signs the QR codes. The command creates another key on each start, so the codes from before stop being valid. `BUTACA_SAMPLE_DATA=true` publishes fictional shows, only if the database has none.

## How it is built

```mermaid
flowchart LR
    browser[Browser] -->|localhost:8090| nginx
    subgraph edge[edge network]
        nginx[Nginx] -->|/auth| keycloak[Keycloak]
    end
    subgraph data[data network, no way out]
        postgres[(PostgreSQL)]
    end
    secrets[secrets, runs once] -.->|passwords| keycloak
    secrets -.->|passwords| postgres
```

- **Passwords.** `secrets` creates the missing ones in two volumes, so Keycloak never sees those of PostgreSQL.
- **Database role.** The application uses `butaca_core`, which owns the database and is not a superuser.
- **Keycloak keeps nothing.** The realm file is the only source. The identifiers of the accounts are fixed there, so the data of a buyer still belongs to them after a restart.
- **Changes to the realm** apply when the container is created again: `docker compose -f infra/compose.yaml up -d --wait --force-recreate keycloak`. Changes made in the console are lost.
- **Development mode.** Keycloak runs with `start-dev` and without TLS. This environment is not meant to be published: every port listens only on this computer.
- **Memory.** The limits follow the budget of [`load-testing.md`](../docs/planning/load-testing.md), without swap.
