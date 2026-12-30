# Data and messaging guide

Read before touching SQL, migrations, events or Kafka. It adds to [`standards.md`](standards.md). Message names, topics and keys are in [`contracts.md`](../architecture/contracts.md).

## Inventory SQL

The model is explained in [ADR 0004](../adr/0004-inventory-concurrency.md).

- General admission: one conditional update on the section counter. Zero affected rows means "not enough stock".
- Numbered seats: lock the requested rows ordered by seat id with `FOR UPDATE SKIP LOCKED`. Fewer rows than requested means "not available": roll back at once, do not wait.
- Buyer allowance: one conditional update, before touching inventory.
- Lock order is always order, hold, allowance, inventory. A different order can deadlock.
- Compare expiry with the database clock, not the application clock.
- Background jobs take small batches with `SKIP LOCKED`, so several instances can run together.

## Schema

- Name every constraint. The application maps constraint names to domain errors.
- Index foreign keys and the columns used to filter or sort. Remove unused indexes.
- Use identifiers that sort by time (UUIDv7) to keep indexes compact.
- Large tables use keyset pagination. Small, stable lists may use offset.

## Migrations

- Never edit a migration that has been merged.
- Expand, migrate, contract: add the new shape, move readers and writers, remove the old shape in a later release.
- Create indexes on large tables with `CONCURRENTLY`.
- Each migration must work with the previous application version. Otherwise a rollback fails.
- An unfinished message of the event registry has the name of its listener. If the listener goes away, a migration gives those rows to the one that replaces it, or nobody delivers them.

## Sending, from stage 2

The decision and its costs are in [ADR 0013](../adr/0013-messages-through-kafka.md). How to publish from the code is in [`java-spring.md`](java-spring.md#events).

- The topic and the key of each message are configuration of the service that sends it. `contracts` does not know Kafka or Spring.
- A message is complete only when Kafka confirms it, with `acks=all` and an idempotent producer.
- The longest time to send must be shorter than the time after which the registry sends again. Otherwise the same message leaves twice.
- The service that publishes creates its topics when it starts. The broker does not create them, so a wrong name fails.

## The messaging module

`backend/messaging` applies the rules of this guide in every service. Its tests use invented messages. The messages from Catalog to Booking, and the ones between Booking and Payments, already travel through Kafka. The ones with Ticketing do not yet. A service declares what it sends and what it receives, in the `infrastructure` of each module. Without any of these beans, nothing connects to Kafka. Each group is declared only once in the whole service: Booking adds its messages to the bean of `BookingConfiguration`.

```java
@Bean
OutgoingMessages paymentResults() {
    return OutgoingMessages.to("payments.events")
            .with("PaymentCaptured", PaymentCaptured.class, PaymentCaptured::headers, message -> message.orderId().value());
}

@Bean
IncomingMessages bookingMessages(PaymentResults results) {
    return IncomingMessages.of("booking", "payments.events").with("PaymentCaptured", PaymentCaptured.class, results::on);
}
```

- The content is the whole record in JSON. The [headers](../architecture/contracts.md#headers) repeat its ids, so the logs and the dead letters have them also when the content cannot be read.
- A handler ends its own transaction before it returns. Then the message counts as handled.
- A group handles one message at a time. While one waits for another attempt, the rest of its topics wait too.
- **A handler never waits for a provider.** Payments takes a turn, saves the attempt and returns, and another thread calls. With every turn taken, the group waits for one. If the call fails or the process stops, the reconciliation ends the attempt: nobody sends the command again.
- The service starts without Kafka. It creates its topics and begins to receive when Kafka answers.
- **When a service stops,** each consumer ends the message that it has and leaves the others that it had read. Then the service waits for the listeners that run in other threads, with its database still open. What does not end in time is cut and delivered again. Spring Boot can also wait for them, with `spring.task.execution.shutdown`, but only after it closes the database.
- **When it starts,** it delivers what was left unfinished, without waiting for `staleness`. A message of the registry that cannot be read is reported as an `ERROR`, without its content, and the rest are delivered. Never enable `republish-outstanding-events-on-restart`: with it, that message stops the start.
- It needs `spring.threads.virtual.enabled`. Otherwise the service does not start.
- `spring.modulith.events.staleness.processing` is required, and must be longer than the longest send. Otherwise the service does not start.

| Limit | Value | Where |
|---|---|---|
| Longest send | 10 s until Kafka answers, plus 30 s until it confirms | `butaca.messaging` |
| Attempts of a message that fails | 4, with waits of 1, 2 and 4 s | `butaca.messaging` |
| Wait of a transient failure | From 1 s to 1 min. From attempt 10, an `ERROR` | `butaca.messaging` |
| When it stops, the wait for the listeners in other threads | 10 s, after the up to 10 s of each consumer. [Docker waits longer](../../infra/compose.yaml) | Fixed |
| A consumer that dies without closing keeps its partitions | 10 s, instead of the 45 of Kafka. Until then, nobody receives its messages | Fixed |

## Format of the messages, from stage 2

- Add a field only as optional. Never rename one, or change its type or its meaning: that is a new message type.
- Each message has a stored example, in `backend/contracts/src/test/resources/messages`, and a test requires that it can still be read. A message without one fails another test. Never edit an example to make the test pass.

## Consumers

- Every handler accepts a repeated message. Booking knows it by the message id, Payments by the order and the operation, and Ticketing by the order. The record is saved in the same transaction as the effect.
- The domain also rejects invalid transitions, so a late or repeated message cannot move an order backwards.
- There is no order guarantee, not even for one key: a message that is sent again can arrive after a later one. Each service stores what it must remember.
- One consumer group for each service. Commit the offset after the database transaction, never before.

## Failures

From stage 2, for the messages that arrive through Kafka:

| Failure | What happens |
|---|---|
| **Transient:** the database or the network do not answer | Retried without a limit, with a growing wait up to a maximum. Never goes to the dead-letter topic. If it lasts, an `ERROR`, because a person may have to act |
| **Of the message:** the handler always fails with it, or the error is not known | A few attempts with a growing wait, and then to `<consumer-group>.dlq`, with an `ERROR` |
| **Unreadable,** or of an unknown type | Straight to `<consumer-group>.dlq`, with an `ERROR` |

- Transient is only what the SQL state or the network error says: connection, resources, a server that stops, or a lock. A lost connection and a broken constraint have the same Java class in the driver of PostgreSQL.
- The longest wait must be shorter than `max.poll.interval.ms`, or Kafka takes the consumer for dead.
- A dead-letter message keeps its key, content, headers, topic, partition and offset, plus the type of error.
- The logs never show the content, or the text of an exception that may have a part of it.
- Each service creates its own dead-letter topic when it starts, without an expiry: its messages wait for a person. [A command](../../infra/README.md#messages-that-failed) returns them to their topic.

## One retry owner per hop

Retrying at several layers multiplies the calls.

| Hop | Owner | Everyone else |
|---|---|---|
| Browser to services, through Nginx | The user, with the same idempotency key | Interceptor retries `GET` only |
| Payments to provider | Payments reconciliation, never the adapter | Mesh retries disabled |
| Kafka consumer | The consumer | |
| Service to Kafka | The event registry of the service that sends | |
