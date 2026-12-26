# Payment provider simulator

A separate application that behaves like a payment provider: it authorizes, captures, voids, refunds and says what happened with a key. It fails on request in realistic ways, and its own ledger proves how much was really charged. It is the witness of [invariant 2](../../docs/architecture/invariants.md#2-one-charge).

It plays another company, so it shares no code with Butaca. A test checks it.

**It has no authentication.** It moves no real money, and nobody outside the private network must be able to reach it.

## Run it

It needs a PostgreSQL 18 of its own. In Bash, from the root of the repo, with a disposable one. Git Bash on Windows. `java` must be version 25.

```shell
export BUTACA_PROVIDER_DB_PASSWORD="$(openssl rand -hex 16)"
docker run --rm -d --name butaca-provider-db -p 127.0.0.1:5434:5432 \
  -e POSTGRES_USER=butaca_provider -e POSTGRES_PASSWORD="$BUTACA_PROVIDER_DB_PASSWORD" postgres:18.7
(cd backend && ./mvnw -pl provider-simulator clean package -DskipTests)
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5434/butaca_provider \
  java -jar backend/provider-simulator/target/provider-simulator-*-exec.jar
```

It listens on `http://localhost:8092`. `docker stop butaca-provider-db` deletes the database.

A test of another module starts it with `ProviderSimulatorApplication.start(...)`, with the port and the database as arguments. Use the plain jar as a dependency: the one that ends in `-exec` only runs.

## API

Every `POST` needs an `Idempotency-Key` header with a UUID.

| Request | Content |
|---|---|
| `POST /v1/authorizations` | `reference`, `amountMinorUnits`, `currency`, `paymentToken`. The reference is the one of the merchant: up to 100 visible ASCII characters |
| `POST /v1/authorizations/{authorizationId}/capture` | None. Always the whole amount |
| `POST /v1/authorizations/{authorizationId}/void` | None |
| `POST /v1/authorizations/{authorizationId}/refund` | None. Always the whole amount |
| `GET /v1/operations/{key}` | The answer of that key, or `404` if it was not processed |
| `GET /v1/ledger?reference=` | The movements of a reference, oldest first: `HOLD`, `CHARGE`, `RELEASE` and `REFUND`. `limit` is 100 by default and at most. With more, `nextCursor` goes in `cursor` to read the next page |

An operation answers `200`, also when it is declined:

```json
{ "operationId": "…", "authorizationId": "…", "status": "DECLINED", "reason": "ALREADY_CAPTURED" }
```

`status` is `APPROVED` or `DECLINED`. Only a declined one has a `reason`:

| Reason | Meaning |
|---|---|
| `DECLINED_BY_ISSUER` | The token asked for it |
| `UNKNOWN_TOKEN` | The token is not one of the list below |
| `NOT_AUTHORIZED` | Capture or void of an authorization that was declined |
| `ALREADY_CAPTURED`, `ALREADY_VOIDED` | Capture or void of a hold that already ended |
| `NOT_CAPTURED`, `ALREADY_REFUNDED` | Refund without a charge, or of one already returned |

Errors use Problem Details:

| Status | Type | Meaning |
|---|---|---|
| 400 | | The request is not valid |
| 404 | `/problems/authorization-not-found` | |
| 404 | `/problems/operation-not-found` | No operation was processed with this key |
| 422 | `/problems/idempotency-key-reused` | The key was used with another content. Nothing changes |

The same key with the same content gets the original answer. A rejection is as definite as an approval: to try again, use another key.

### Maximum processing time

**10 seconds.** After that time, a `404` from `GET /v1/operations/{key}` is definite: the request was not processed and never will be, unless it is sent again. Before, it may still be on its way.

The promise needs a database that answers: an operation has 2 seconds to get a connection and 3 to finish. That is why `late-processing` cannot be longer than 5 seconds: with more, the simulator does not start.

## Tokens

The token decides the behaviour, so each purchase chooses its own. `tok_ok` approves everything. `tok_<operation>_<behaviour>` changes one operation, and the others of that purchase go well. For example, `tok_capture_lose_answer`.

The operation is `authorize`, `capture`, `void` or `refund`.

| Behaviour | What it does |
|---|---|
| `decline` | Answers `DECLINED` |
| `slow` | Processes at once and answers after `slow-answer`, 1 second |
| `late` | Does not answer, and processes after `late-processing`, 3 seconds. Until then the key is not found |
| `lose_answer` | Processes and never answers |
| `lose_request` | Neither processes nor answers |

- `late`, `lose_answer` and `lose_request` happen **only the first time with each key**. This is saved, so it survives a restart. If the simulator stops before a late operation is processed, its request is lost.
- "Never answers" means that the client must give up by itself. After 60 seconds the simulator drops the request with a `503`.
- To change the times: `PROVIDERSIMULATOR_SLOWANSWER` and `PROVIDERSIMULATOR_LATEPROCESSING`, such as `500ms`.

## How it charges once

- The idempotency key is the primary key of the operation. A repeated one waits for the first and reads its result.
- Capture, void and refund lock the authorization first, so only one of them ends a hold.
- In the database, an authorization has at most one movement of each type, and never both a charge and a release. Even wrong code could not charge twice.
- The operation and its movement are saved in one transaction.
