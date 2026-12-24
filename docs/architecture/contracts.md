# Contracts

The design of the contracts. Once the code exists, the OpenAPI snapshot and the `.proto` files are the exact reference, and this file explains intent.

## HTTP API, stage 1

Base path `/api/v1`. JSON. Denied by default. The exact fields are in the [OpenAPI snapshot](../../backend/contracts/openapi/butaca-v1.json), which a test compares with the code.

- What belongs to another account answers `404`, as if it did not exist. So does a show that is not published.
- Lists use a cursor: `limit` is 20 by default and 100 at most. The last page has no `nextCursor`.
- An empty optional field is left out of the JSON.

| Method and path | Role | Owner | Notes |
|---|---|---|---|
| `GET /shows` | Public | Catalog | Paginated, text search |
| `GET /shows/{showId}` | Public | Catalog | Sections, prices, sales policy |
| `POST /shows` | Organizer | Catalog | Creates a draft. `maxTicketsPerBuyer` is required, and at least one section. At most 5,000 numbered seats |
| `PUT /shows/{showId}/sales-policy` | Organizer | Catalog | Own shows only |
| `POST /shows/{showId}/publication` | Organizer | Catalog | Creates the inventory |
| `GET /shows/{showId}/availability` | Public | Booking | Moves to a Catalog projection in stage 2 |
| `GET /shows/{showId}/allowance` | Buyer | Booking | Tickets the buyer can still get. Used by `validateHttp` |
| `POST /holds` | Buyer | Booking | Seats, or section and quantity |
| `GET /holds/{holdId}` | Buyer | Booking | Includes the expiry |
| `DELETE /holds/{holdId}` | Buyer | Booking | Releases an active hold |
| `POST /orders` | Buyer | Booking | Requires `Idempotency-Key`. Returns `202` |
| `GET /orders/{orderId}` | Buyer | Booking | Status for polling |
| `GET /orders` | Buyer | Booking | Paginated |
| `GET /tickets` | Buyer | Ticketing | Paginated |
| `GET /tickets/{ticketId}/credential` | Buyer | Ticketing | Content of the QR code. Never cached or logged |
| `POST /check-ins` | Gate staff | Ticketing | |

### Idempotency

- The key belongs to one buyer and one operation.
- Same key and same content: the original response is returned.
- Same key and different content: `422`.
- Two simultaneous requests with the same key: one order. The second receives the first result or `409` with `Retry-After`.

### Errors

Problem Details with a stable `type`, such as `/problems/not-enough-stock`. It is a path, so it does not depend on where the API is hosted.

- A request that cannot be read, such as broken JSON or a wrong identifier, is `400`. One that can be read but has invalid values is `422`.
- Errors that say nothing beyond their status, such as `400`, `401`, `403`, `404` and `500`, have no `type`.

| Type | Status | Meaning |
|---|---|---|
| `not-enough-stock` | 409 | The section has fewer places than requested |
| `seats-unavailable` | 409 | Lists the seats that are taken |
| `purchase-limit-exceeded` | 422 | Includes the limit and the remaining quantity |
| `hold-expired` | 409 | The hold can no longer be paid |
| `idempotency-key-reused` | 422 | Same key, different content |
| `ticket-already-used` | 409 | Includes the time of the first entry |
| `validation-failed` | 422 | Lists the fields |

## Messages

They live in `backend/contracts`: Java records in stage 1, Protobuf on Kafka from stage 2, with the same names and meaning. Each package holds the messages that one context publishes. The exact fields are in the code.

### Commands

| Command | From | To | Key |
|---|---|---|---|
| `AuthorizePayment` | Booking | Payments | `orderId` |
| `CapturePayment` | Booking | Payments | `orderId` |
| `VoidPayment` | Booking | Payments | `orderId` |
| `RefundPayment` | Booking | Payments | `orderId` |

### Events

| Event | From | Consumers | Key | Stage |
|---|---|---|---|---|
| `ShowPublished` | Catalog | Booking | `showId` | 1 |
| `SalesPolicyChanged` | Catalog | Booking, Waiting Room | `showId` | 1 |
| `ShowCancelled` | Catalog | Booking, Payments, Ticketing | `showId` | 2 |
| `AvailabilityChanged` | Booking | Catalog | `showId` | 2 |
| `OrderConfirmed` | Booking | Ticketing, organizer sales view | `orderId` | 1 |
| `PaymentAuthorized`, `PaymentDeclined`, `PaymentUnavailable` | Payments | Booking | `orderId` | 1 |
| `PaymentCaptured`, `PaymentCaptureFailed` | Payments | Booking | `orderId` | 1 |
| `PaymentVoided`, `PaymentRefunded` | Payments | Booking | `orderId` | 1 |
| `TicketsIssued`, `TicketIssueFailed` | Ticketing | Booking | `orderId` | 1 |
| `TicketCheckedIn` | Ticketing | Organizer sales view | `showId` | 3 |

- `PaymentUnavailable` means that no provider processed the request. It never means "unknown".
- `PaymentVoided` means that nothing was charged and nothing can be charged any more.
- Payment commands carry `showId`, so Payments can refund a whole show on its own.
- `OrderConfirmed` carries attendee names, which are personal data. Its topic has a limited retention time.
- `ShowPublished` and `OrderConfirmed` carry the title, venue, date, section names and seats, because their consumers cannot ask the context that owns them.
- `SalesPolicy` has a version that grows with every change. Messages have no guaranteed order, so a consumer ignores a version lower than the one it knows.
- `AuthorizePayment` carries a `paymentToken`, never a card number. Each test card of the provider simulator has a fixed token.
- The text form of a message leaves out attendee names and payment tokens, so they cannot reach a log by accident.

### Topics, stage 2

| Topic | Key | Content |
|---|---|---|
| `catalog.show-events` | `showId` | Catalog events |
| `booking.inventory-events` | `showId` | Availability |
| `booking.order-events` | `orderId` | `OrderConfirmed` |
| `booking.payment-commands` | `orderId` | Commands, shared out by one consumer group |
| `payments.events` | `orderId` | Payment results |
| `ticketing.order-events` | `orderId` | Issuing results |
| `ticketing.show-events` | `showId` | Check-ins |
| `<consumer-group>.dlq` | Original key | Messages that could not be processed |

### Headers

`message-id`, `message-type`, `schema-version`, `occurred-at`, `correlation-id`, `causation-id`, `traceparent`.

In stage 1 there is no transport to carry them, so each message has a `MessageHeaders` with the ones already in use: `message-id`, `occurred-at` and `correlation-id`. The rest arrive with Kafka.

## Versioning

- **HTTP:** additive changes stay in `v1`. A breaking change creates `v2`, and both live together during the migration.
- **Messages:** only backwards-compatible changes. The Protobuf rules are in [`data-messaging.md`](../engineering/data-messaging.md).
- An incompatible change of meaning is a new message type, not a new version.
- Consumers ignore what they do not know.
- Stage 2 includes one real evolution of `OrderConfirmed`: a field is added while the old version of Ticketing keeps working, with a test that proves it.
