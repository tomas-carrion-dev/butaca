# Vision

**Butaca** sells tickets for high-demand shows, with a fair virtual queue, payment, QR admission and official resale.

The name is Spanish for a theatre seat. The core promise: **one seat, one holder**.

> Portfolio project. It is not a commercial service and is not related to any company. It never handles real money.

## Problem

When a popular show goes on sale, the site goes down, a seat is sold twice, people are charged without receiving a ticket, and resellers take the stock.

## Verifiable promise

**No overselling and no duplicate charges, even when parts of the system fail.**

The README may only make this claim once the tests in [`invariants.md`](../architecture/invariants.md) prove it. Duplicate charges are checked against an independent ledger in the payment provider simulator, so the claim covers our system, not a real bank.

## Actors

| Actor | What they do |
|---|---|
| Buyer | Finds shows, waits in the queue, chooses seats, pays, receives a QR code, resells officially |
| Organizer | Creates shows, sections, prices and purchase limits; sees sales; cancels shows |
| Gate staff | Scans the QR code at the door |
| Lab visitor | Runs predefined load and failure scenarios |

## Audience of the project

- **A recruiter** understands what it does and why it matters in under a minute.
- **A technical interviewer** opens the repo and finds the reason behind each decision.

## What makes it different

A **lab mode** on the website. A visitor picks a predefined scenario, such as a rush of buyers, a payment outage or duplicated messages, and watches the system respond live.

The public lab runs small scenarios. Larger runs are recorded on a development machine and labelled as recordings, with their hardware.

## In scope

- Numbered seats and general admission sections.
- A maximum number of tickets per buyer, configurable per show.
- A simulated payment provider, and a second one [without a date](../planning/roadmap.md#left-for-later); a real provider's test environment in stage 5.
- A demo with fictional accounts created in advance.

## Out of scope

- Real payments and tax invoicing.
- Native mobile apps.
- Recommendations.
- Several countries or currencies.
- Offline scanning at the door.
- Open registration in the public demo.

## Known limits

- The purchase limit applies per account. It does not stop one person with several accounts.
- A copied QR code admits whoever arrives first. The second attempt is rejected.
