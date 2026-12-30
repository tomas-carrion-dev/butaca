# Flows

Terms are in [`glossary.md`](../product/glossary.md) and messages in [`contracts.md`](contracts.md).

## 1. Seat hold

```mermaid
stateDiagram-v2
    [*] --> ACTIVE: seats reserved
    ACTIVE --> LOCKED: buyer pays
    ACTIVE --> EXPIRED: time runs out
    ACTIVE --> RELEASED: buyer leaves
    LOCKED --> SOLD: payment captured
    LOCKED --> RELEASED: order cancelled
    SOLD --> RELEASED: order refunded
    EXPIRED --> [*]
    RELEASED --> [*]
```

- An active hold expires by time. **A locked hold does not**: from then on the order decides.
- "Pay" and "expire" compete for the same row with conditional updates, so exactly one wins.
- `EXPIRED` and `RELEASED` return the stock and the buyer allowance in the same transaction.
- Initial hold duration: 10 minutes, configurable.

## 2. Order process

The saga starts when the buyer pays. Its first step locks an existing hold. The transitions of a cancelled show are [for later](#5-show-cancellation-choreographed-no-date).

```mermaid
stateDiagram-v2
    [*] --> AUTHORIZING: hold locked
    AUTHORIZING --> CAPTURING: PaymentAuthorized
    AUTHORIZING --> CANCELLED: PaymentDeclined or PaymentUnavailable
    AUTHORIZING --> VOIDING: deadline or show cancelled
    CAPTURING --> ISSUING: PaymentCaptured
    CAPTURING --> VOIDING: PaymentCaptureFailed
    CAPTURING --> REFUNDING: PaymentCaptured, show cancelled
    ISSUING --> COMPLETED: TicketsIssued
    ISSUING --> REFUNDING: TicketIssueFailed or show cancelled
    COMPLETED --> REFUNDING: show cancelled
    VOIDING --> CANCELLED: PaymentVoided
    REFUNDING --> REFUNDED: PaymentRefunded
    CANCELLED --> [*]
    REFUNDED --> [*]
```

| Step | Type | Compensation |
|---|---|---|
| Lock the hold | Compensable | Release the seats |
| Authorize | Compensable | Void |
| Capture | **Pivot** | From here the order moves forward or is refunded |
| Mark seats as sold | Retryable | Return the seats to stock if the order is refunded |
| Issue tickets | Retryable | If definitively impossible: refund, return the seats and alert |

Rules:

1. **Seats become sold in the same transaction that records the capture.** The hold is locked, so there is no business reason for this to fail.
2. **The deadline applies only before the capture is requested.** Afterwards it raises an alert and changes nothing.
3. **Seats are never released while the payment outcome is unknown.** If a provider is down, the seats stay blocked. We prefer an unsold seat to a double sale.
4. **Booking only sees definite outcomes.** Payments resolves unknown ones.
5. `PaymentRefunded` is accepted in any state after the capture, because it can arrive before `ShowCancelled`.
6. Repeated or late messages that do not match the state are recorded and ignored.
7. Every transition is persisted together with the message it produces, so a restart resumes from the last state.
8. Initial order deadline: 2 minutes, configurable.

## 3. Purchase, happy path

```mermaid
sequenceDiagram
    actor Buyer
    participant Booking
    participant Payments
    participant Provider
    participant Ticketing

    Buyer->>Booking: Create hold
    Booking-->>Buyer: Hold and expiry
    Buyer->>Booking: Pay (Idempotency-Key)
    Booking->>Booking: Lock hold, create order
    Booking-->>Buyer: 202 Accepted, order id
    Booking-)Payments: AuthorizePayment
    Payments->>Provider: authorize(key)
    Provider-->>Payments: approved
    Payments-)Booking: PaymentAuthorized
    Booking-)Payments: CapturePayment
    Payments->>Provider: capture(key)
    Provider-->>Payments: captured
    Payments-)Booking: PaymentCaptured
    Booking->>Booking: Seats sold, order ISSUING
    Booking-)Ticketing: OrderConfirmed
    Ticketing-)Booking: TicketsIssued
    Buyer->>Booking: Check order status
    Booking-->>Buyer: COMPLETED
```

## 4. Unknown payment outcome

A timeout does not mean that the request failed.

Today there is one provider. Provider B, its circuit and the fallback are [for later](../planning/roadmap.md#left-for-later), and these are the rules that they must follow.

```mermaid
sequenceDiagram
    participant Payments
    participant A as Provider A
    participant B as Provider B

    Payments->>Payments: Save attempt as REQUESTED
    Payments->>A: authorize(key)
    A--xPayments: timeout
    Payments->>Payments: Mark attempt UNKNOWN
    loop until the answer is definite
        Payments->>A: find(key)
    end
    alt approved
        A-->>Payments: approved
        Note over Payments: Continue with provider A
    else definitively not processed
        A-->>Payments: not processed
        Payments->>B: authorize(new key)
    end
```

**Provider B is used only if no earlier attempt of this payment is unresolved, and** one of these is true:

- Provider A refused the connection, so the request was never sent.
- Provider A's circuit is open, so the request was never sent.
- Provider A confirmed that it did not process the request.

An open circuit says nothing about earlier attempts. That is why the first condition always applies.

More rules:

- "Not found" is definite only after the provider's maximum processing time. Before that, the request may still be on its way.
- Capture, void and refund always go to the provider that authorized. They are retried with the same key and never fall back.
- An attempt that stays unknown for too long raises an alert for manual reconciliation. It is never closed automatically.

## 5. Show cancellation, choreographed (no date)

This is the design. It is [for later](../planning/roadmap.md#left-for-later).

Catalog publishes `ShowCancelled` and each context reacts on its own.

| Context | Reaction |
|---|---|
| Booking | Stops selling, releases active holds, moves open orders forward as in section 2 |
| Payments | Refunds every captured payment of the show |
| Ticketing | Voids every ticket of the show |

- **Payments is the only one that refunds.** Booking asks for a refund only when issuing is impossible. Both paths share the payment id, so there is at most one refund.
- **Each context stores that the show is cancelled.** Messages keyed by `showId` and by `orderId` have no order between them, so a capture may complete after the cancellation:

```mermaid
sequenceDiagram
    participant Catalog
    participant Booking
    participant Payments
    participant Provider

    Booking-)Payments: CapturePayment
    Catalog-)Payments: ShowCancelled
    Payments->>Payments: Store the cancelled show
    Payments->>Provider: capture(key)
    Provider-->>Payments: captured
    Payments-)Booking: PaymentCaptured
    Payments->>Provider: refund(key)
    Provider-->>Payments: refunded
    Payments-)Booking: PaymentRefunded
```

- If Ticketing receives `OrderConfirmed` for a cancelled show, it issues nothing.

## 6. Check-in

1. The scanner sends the content of the QR code.
2. Ticketing verifies the signature, the show and the credential version.
3. One conditional update moves the ticket from `VALID` to `USED`.
4. One updated row means entry. Zero means rejection, with the reason and the time of the first entry.

Scanning requires a connection. If the answer is lost and staff scan again, the response shows that the same device made the first check-in a moment ago.

## 7. Queue and admission (stage 3)

- Buyers who arrive before the opening time are drawn at random. Later ones are served in order of arrival.
- Admission happens in batches. Their size and frequency drop when Booking slows down.
- The position is streamed with SSE. A reconnection keeps the place.
- **Booking verifies the admission token when the hold is created**, not at payment. An admitted buyer with a valid hold is never expelled because the payment took long.

## 8. Resale (stage 5)

- The holder lists a ticket at or below the maximum price.
- The new buyer's payment follows the same rules as an order.
- One update changes the holder and increases the credential version. The previous QR code stops being valid at the same instant.
- Open questions, to be settled in an ADR: how the seller is paid, who is refunded if the show is cancelled, and how resale counts towards the purchase limit.
