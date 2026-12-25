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
- The client library is `oidc-client-ts` 3.5.0.

### Why `oidc-client-ts`

- It has two separate stores: one for what a login needs during the trip to Keycloak, in `sessionStorage`, and one for the tokens, in memory.
- It does not depend on the version of Angular. In exchange, we write the interceptor and the guards.
- `angular-auth-oidc-client` 22.0.4 keeps everything under a single key, so we would have to write a store that separates the tokens.
- `keycloak-js` 26.2.5 is smaller, 37 kB against 69 kB minified, but it only works with Keycloak and uses `localStorage` during the login.

### Details of the login

- The refresh token also lives in memory. It renews the session without a hidden frame; the frame is only for a reload.
- The roles for the interface come from the ID token. The access token is only for the API, so the website never reads it.
- The logout is a form sent with `POST`. The library would put the ID token in the address.

## Consequences

- Little infrastructure, and the authentication flow is visible.
- Security depends more on avoiding script injection than with option 3.
- The website and the API can be hosted on different origins, with an explicit CORS list.

## Revisit when

The buyer BFF arrives in stage 2. Moving to option 3 is evaluated then.
