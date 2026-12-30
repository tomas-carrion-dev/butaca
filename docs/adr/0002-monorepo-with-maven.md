# 0002. Monorepo with Maven modules

- **Status:** Accepted. [0012](0012-four-services-one-database-server.md) adds two technical modules to what the services share. The rest still holds
- **Date:** 2026-12-24

## Context

Backend, frontend, contracts and infrastructure change together, and a reader should understand the project from one place.

## Options

1. **One repo per service.** Real independence. Contract changes need several coordinated PRs.
2. **Monorepo with Maven.** One PR covers a complete change. Needs path filters so CI stays fast.
3. **Monorepo with Gradle.** Better build cache. More flexible than this project needs.

## Decision

Option 2, with the Maven Wrapper and one parent POM that centralises versions. The frontend uses npm in its own folder.

- CI runs only what the changed paths affect. A change in `contracts`, `shared-kernel` or the parent POM runs everything.
- Services never depend on another service's module. They share only `contracts` and `shared-kernel`. The build enforces it.
- The whole repo has one version.

## Consequences

- Cross-cutting changes are simple to review.
- One version per repo hides that services could be released separately. Images are still built and deployed one by one.

## Revisit when

The full pipeline takes more than 15 minutes even with path filters.
