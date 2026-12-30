# 0011. Angular alternatives compared and not used

- **Status:** Accepted
- **Date:** 2026-12-27

## Context

The [concept matrix](../planning/concept-matrix.md) lists three pieces of Angular that solve no problem in the code of stage 1. The matrix asks for a comparison in that case, not for code that only fills a row.

## Options

### 1. `@Input` and `@Output`, or `input()` and `output()`

[`seat-row.ts`](../../frontend/src/app/features/checkout/seat-map/seat-row.ts) receives a row and the chosen seats, and derives what it draws. The same component in both ways, shortened:

```ts
// Ours: an input is a signal, so what depends on it is computed again only when it changes
readonly row = input.required<Row>();
readonly seats = computed(() => this.row().seats.map(toSeat));

// With the decorator: a plain property, so we must say when to calculate again
@Input({ required: true }) row!: Row;
seats: SeatView[] = [];
ngOnChanges() { this.seats = this.row.seats.map(toSeat); }
```

- **What the decorators would give:** the same binding. The template of the parent does not change.
- **What they cost here:** a signal cannot follow a plain property, and the component can overwrite its own input by mistake.
- **Outputs:** [`seat-map.ts`](../../frontend/src/app/features/checkout/seat-map/seat-map.ts) has `toggled = output<string>()`. `@Output` needs an `EventEmitter`, which is an RxJS `Subject`. We only need to emit.

### 2. `InjectionToken` with `useValue` for the address of the API

- **What it would give:** one place to change the address in each environment.
- **What we use:** relative addresses, such as `/api/v1/shows` in [`show-queries.ts`](../../frontend/src/app/core/api/show-queries.ts). They are the same everywhere, because [Nginx](../../infra/nginx/website.conf.template) and the [development server](../../frontend/proxy.conf.json) forward `/api`. A token would hold a value that never changes.
- **The only token,** `USER_MANAGER` in [`user-manager.ts`](../../frontend/src/app/core/auth/user-manager.ts), uses a factory: it creates an object with the address of Keycloak that comes in the page.

### 3. `Subject` as a bus for notifications

- **What it would give:** any component could notify any other without knowing it.
- **What we use:** in [`seats-form.ts`](../../frontend/src/app/features/checkout/seat-map/seats-form.ts), `notices` is a signal that its own template shows, and `check = output()` tells the page to ask for the free seats again. [`choose-places-page.ts`](../../frontend/src/app/features/checkout/choose-places-page.ts) listens in its template, so the path of each notification can be read.
- **What a bus costs:** nobody sees who listens, and a message sent before someone subscribes is lost.

## Decision

Use none of the three. Keep `input()` and `output()`, relative addresses, and signals with outputs for notifications.

## Consequences

- One way to do each thing, and no code without a use.
- The matrix links the three rows to this comparison and to the code that we use instead.

## Revisit when

- **Decorators:** a library that we need requires them.
- **Token:** the website and the API have different addresses. That is part of the hosting decision of [stage 3](../planning/roadmap.md). The [interceptor](../../frontend/src/app/core/auth/auth-interceptor.ts), which adds the token of the user only to our own origin, would change too.
- **Subject:** something without a common parent must notify several parts of the page, such as the live connection of stage 3.
