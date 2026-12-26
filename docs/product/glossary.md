# Glossary

One term per concept, used in code, messages, documents and the interface. If you need a new term, add it here in the same PR.

## Catalog

| Term | Meaning |
|---|---|
| `Show` | One performance on one date. A play with ten performances is ten shows. Never called "event", which is reserved for domain events |
| `Venue` | Where a show takes place |
| `Section` | An area of the venue with one price. It is either **numbered** or **general admission** |
| `Seat` | A numbered place in a row of a numbered section |
| `Organizer` | Who creates and manages shows |
| `SalesPolicy` | Selling rules of a show: opening time, `maxTicketsPerBuyer` and, from stage 3, whether the queue is active |

## Booking

| Term | Meaning |
|---|---|
| `Buyer` | An authenticated person who buys |
| `SeatHold` | Temporary reservation with an expiry. It covers specific seats, or a quantity in a general admission section |
| `Availability` | Places of a section that nobody holds or owns |
| `Order` | A purchase. It starts when the buyer pays and is created from one `SeatHold` |
| `OrderProcess` | The persisted state machine that coordinates an order. It is our orchestrated saga |
| `OrderDeadline` | The time after which an order without a capture request is abandoned |
| `BuyerAllowance` | Tickets a buyer holds or owns for a show, compared with `maxTicketsPerBuyer` |

## Payments

| Term | Meaning |
|---|---|
| `Payment` | The money side of one order. There is exactly one per order |
| `PaymentAttempt` | One authorization request to one provider |
| `Authorization` | Funds reserved, not charged |
| `Capture` | The effective charge |
| `Void` | Cancels an authorization that was not captured |
| `Refund` | Returns a capture in full. At most one per payment |
| `UnknownOutcome` | We do not know whether the provider processed a request. It is not a failure |
| `PaymentProvider` | An external system that moves money |
| `PaymentToken` | The provider's reference to a payment method. Never a card number |

## Ticketing

| Term | Meaning |
|---|---|
| `Ticket` | The right to enter a show |
| `Holder` | The buyer account that currently owns a ticket |
| `Attendee` | The person named on a ticket. May differ from the holder |
| `TicketCredential` | The signed content of the QR code. It has a version; only the current version is valid |
| `CheckIn` | The single accepted entry of a ticket |
| `GateStaff` | Who scans tickets at the door |
| `Device` | What gate staff scan with. It chooses its own identifier, which only tells a repeated scan from a copied QR code |
| `ResaleListing` | A ticket offered through the official resale. Stage 5 |

## Waiting Room

| Term | Meaning |
|---|---|
| `QueueEntry` | A buyer's place in the queue of a show |
| `AdmissionBatch` | A group of entries admitted together |
| `AdmissionToken` | Short-lived signed pass, tied to one buyer and one show |

## Lab

| Term | Meaning |
|---|---|
| `Scenario` | A predefined load or failure experiment |
| `LabRun` | One execution of a scenario, on its own disposable show |

## Distinctions that matter

- **Hold and order.** The buyer holds seats while filling in the form. The order starts on "Pay".
- **Holder and attendee.** The holder owns the ticket; the attendee enters with it.
- **Void and refund.** A void happens before the charge, a refund after it.
- **Declined and unknown.** A declined payment is a definite answer. An unknown one still needs to be resolved.
