# 0005. Unknown payment outcomes and provider fallback

- **Status:** Accepted
- **Date:** 2026-12-24

## Context

A provider can charge and lose the answer. Treating a timeout as a failure and trying another provider may charge the buyer twice.

## Options

1. **Fall back after any error.** Highest approval rate, with a risk of duplicate charges.
2. **Never fall back.** Safe, but one provider's outage stops the sale.
3. **Fall back only when it is certain that nothing was processed.**

## Decision

Option 3. The full rules are in [`flows.md`](../architecture/flows.md#4-unknown-payment-outcome).

- An attempt is saved as `REQUESTED` before the call. After a restart, an attempt without an answer is treated as unknown.
- An unknown attempt blocks every other provider, **even if the circuit is open**. An open circuit proves that the current call was not sent, not that a previous one was not processed.
- Authorization and capture are separate. Capture is the only step that charges.
- The provider simulator is a separate application with its own ledger. It can approve, decline, delay, lose the answer or lose the request.

An unknown authorization would only reserve funds twice, not charge twice. We block the fallback anyway: the rule is simpler to verify, and a double reservation also harms the buyer.

## Consequences

- During an outage with unknown attempts, those orders wait and their seats stay blocked.
- Stage 1 uses one provider. The second one and the circuit breaker arrive in stage 2.
- A real provider must offer idempotency keys and lookup by key. Without them it does not qualify.

## Revisit when

A real provider is integrated: its processing time and lookup rules replace the simulated ones.
