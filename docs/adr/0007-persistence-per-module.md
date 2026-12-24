# 0007. JPA in Catalog, explicit SQL elsewhere

- **Status:** Accepted
- **Date:** 2026-12-24

## Context

The modules have different needs. Catalog manages shows with sections and seats. Booking, Payments and Ticketing depend on atomic updates, locks and exact control of each statement.

## Options

1. **JPA everywhere.** One familiar tool. Conditional updates bypass the persistence context, which makes critical code harder to reason about.
2. **`JdbcClient` everywhere.** One explicit tool. Catalog's nested data needs more manual mapping.
3. **One tool per module, according to its needs.**

## Decision

Option 3. Catalog uses Spring Data JPA. The others use `JdbcClient` and records.

- No module mixes both.
- JPA entities stay in `infrastructure`. The domain does not know them.

## Consequences

- The SQL that protects the invariants is visible in the code and in reviews.
- Two tools to know instead of one. The boundary between modules keeps them apart.
- JPA needs care with lazy loading. Query count tests cover it.

## Revisit when

Catalog's queries become mostly projections, or the manual mapping in another module outweighs its benefit.
