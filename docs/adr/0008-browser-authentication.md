# 0008. Tokens in memory with PKCE

- **Status:** Accepted
- **Date:** 2026-12-24

## Context

The Angular application needs to call our API as the buyer. Stage 1 has no BFF. In stage 3, live updates use SSE, and the browser's `EventSource` cannot send an `Authorization` header.

## Options

1. **Tokens in `localStorage`.** Survive a reload. Any injected script can steal them.
2. **Authorization Code with PKCE and tokens in memory.** No server-side session. An injected script could still act while the page is open.
3. **Session cookie managed by a BFF.** Tokens never reach the browser, which is the safest option. Requires a BFF from stage 1, session storage and CSRF protection.

## Decision

Option 2 for stage 1.

- Short-lived access tokens. After a reload, the session is recovered through Keycloak.
- A strict Content Security Policy and no third-party scripts.
- SSE uses `fetch` with a streamed response, so the token travels in the header and never in the URL.
- Every service validates the token by itself: signature, issuer, audience and expiry.
- The client library is chosen in task S1-09. `angular-auth-oidc-client` and `angular-oauth2-oidc` both declare support for Angular 22.

## Consequences

- Little infrastructure, and the authentication flow is visible.
- Security depends more on avoiding script injection than with option 3.
- The website and the API can be hosted on different origins, with an explicit CORS list.

## Revisit when

The buyer BFF arrives in stage 2. Moving to option 3 is evaluated then.
