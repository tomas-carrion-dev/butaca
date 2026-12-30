# 0013. Messages through Kafka, in JSON, from the event registry

- **Status:** Accepted. It replaces the part of [0006](0006-events-in-process-first.md) about stage 2
- **Date:** 2026-12-29

## Context

With four services, a message has to leave the process without being lost. [ADR 0006](0006-events-in-process-first.md) expected an outbox table published by Debezium, and the messages were going to use Protobuf. In stage 1, the event registry of Spring Modulith already saves each message in the transaction of the state change and delivers it again until it is handled.

## Options

**Transport**

1. **Outbox with Debezium.** It reads the log of PostgreSQL, in the order of the commits. One more container, and the replication slot must be watched: if Debezium stops, the log fills the disk.
2. **The registry of Spring Modulith, which sends to Kafka.** The same mechanism that already works inside `core`.

**Format**

1. **Protobuf, with or without a schema registry.** A tool finds incompatible changes. It needs generated code and another way to read each message.
2. **JSON, with stored examples.** Readable and without new tools. Only our own tests protect it.

## Decision

The registry of Spring Modulith, and JSON without a schema registry.

- **Sending.** The registry saves the message in the same transaction as the state change, and marks it complete when Kafka confirms it. What failed is sent again.
- **Format.** All the services are released with the same version, so producers and consumers change together. A test keeps an example of each message and requires that it can still be read.
- **Topics** and headers are in [`contracts.md`](../architecture/contracts.md#topics-from-stage-2).
- **Retention.** Kafka keeps the messages for 7 days, enough for a service that was stopped to catch up.
- **Access.** `AuthorizePayment` carries the payment token and `OrderConfirmed` the names of people. The broker can only be reached from the data network.
- **Messages that fail.** A transient failure is retried without a limit, because sending every message to a dead-letter topic while the database is down would leave a person to recover them all. A failure of the message itself ends in a dead-letter topic, so it does not stop the ones behind it. Nothing there is deleted by itself. The rules are in [`data-messaging.md`](../engineering/data-messaging.md#failures).

## Consequences

- No Debezium container and no replication slot to watch.
- Each service is responsible for sending again what failed.
- **The order is not guaranteed**, the same as in stage 1: a message that is sent again can arrive after a later one. The order process already tolerates it.
- No external tool warns about an incompatible change. If a message has no stored example, nothing protects it.
- In stage 1 a completed message is deleted at once. In Kafka, a payment token and the names stay for 7 days, and in a dead-letter topic until a person handles them. Whoever enters the data network can read them.

## Revisit when

Services are released with different versions, someone outside this repo reads the messages, or sending from the registry limits the throughput.
