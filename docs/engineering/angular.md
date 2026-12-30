# Angular guide

Read before touching `frontend/`. It adds to [`standards.md`](standards.md) and does not repeat it.

## Versions

Checked against the npm registry and the Angular source on 2026-12-24.

| Component | Version | Note |
|---|---|---|
| Angular | 22.3 | Zoneless is the default since v21, `OnPush` since v22 |
| TypeScript | 6.0.x | Angular 22 requires `>=6.0 <6.1`. **Do not install 7.x**, even though npm marks it as latest |
| Node.js | 24.15 or later in the 24 line | |
| RxJS | 7.8 | |
| Test runner | Vitest 5 with Testing Library | Supported by the Angular build |

Signal Forms `validateHttp`, `resource`, `rxResource` and `httpResource` are public API in 22. The debounce options of `resource` are still experimental: do not use them.

## Structure

```text
src/app
├── core/        singletons: auth, HTTP, configuration, telemetry
├── shared/      presentational components and pure utilities
└── features/    shows, checkout, tickets, check-in, organizer, lab
```

- A feature never imports from another feature. Shared needs move to `core` or `shared`. [CI: lint]
- `shared` never imports from `core` or `features`, and `core` never imports from `features`. [CI: lint]
- The boundaries are declared in `eslint.config.mjs`, and `tools/lint-rules.test.mjs` proves that violations are detected.
- Selectors use the `butaca` prefix. [CI: lint]
- Create a folder when its first file exists. Do not add empty layers.
- Each feature is lazy loaded with `loadComponent` or `loadChildren`.

## Components

- Standalone, small and focused. Pages coordinate; presentational components receive inputs and emit outputs.
- `input()`, `output()` and `model()` are the default. `@Input` and `@Output` appear only in the comparison of [ADR 0011](../adr/0011-angular-alternatives-not-used.md).
- No HTTP calls and no business rules in components.
- No function calls in templates for derived data: use `computed`.
- `@for` always tracks a stable id.

## State

Choose the first option that fits:

1. `signal` inside the component.
2. A service provided by the route, for state shared within one flow such as checkout.
3. A root service, only for the session and configuration.

- Expose read-only signals. Change state through named methods.
- Update immutably.
- `effect` is for side effects outside Angular. Never use it to copy one signal into another: use `computed` or `linkedSignal`.
- No state library. Adding one needs an ADR.

## Data

- `httpResource` for reads. `HttpClient` for writes.
- API types are generated from the OpenAPI snapshot into `core/api/butaca-v1.ts`. Do not write them by hand and do not edit that file. After a change of the snapshot, run `npm run api:types`. [CI: lint]
- Import them by name and only as types: `import type { HoldDetails } from '../../core/api/butaca-v1'`. Add no barrel, alias or hand-written model on top.
- Dates and ids are `string`. Amounts in minor units are `number`.
- Each specific `...Problem` type has a literal `type`, so a `switch` can tell them apart. Leave the generic `ProblemDetail` out of that union: its `type` is any string and stops the narrowing.
- RxJS is for streams over time: the queue position, reconnection and search. Signals are for state.
- Convert at the edge with `toSignal` and `toObservable`.
- Avoid manual `subscribe`. If it is needed, use `takeUntilDestroyed`.
- Every view handles loading, empty, error and success.
- The server is the authority on prices, limits, stock and expiry. The interface only displays them.

## Forms

- Signal Forms with a typed model.
- Client validation helps the user; the server validates again.
- `validateTree` rejects repeated attendees. `validateHttp` checks the remaining ticket allowance for the show.

## Security

- Tokens stay in memory. Never in `localStorage`, `sessionStorage` or a URL. See [ADR 0008](../adr/0008-browser-authentication.md).
- Never bypass Angular's sanitisation.
- The interceptor adds the token only to calls to our own API.

## Accessibility and design

- Target WCAG 2.2 AA. Everything works with the keyboard and has visible focus.
- The seat map has an equivalent list view. Colour is never the only signal.
- Announce the countdown and queue changes politely, without flooding screen readers.
- Respect `prefers-reduced-motion`.
- Design for a 360 px screen first.
- Colours, spacing and type come from design tokens. No raw values in components.
- All interface text is in English.

## Performance

- `@defer` for the seat map and the charts.
- `NgOptimizedImage` for images, with explicit dimensions.
- Budgets are in [`performance.md`](performance.md) and enforced in `angular.json`.
