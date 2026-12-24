# Risks

Reviewed when each stage closes.

| # | Risk | Warning sign | Mitigation |
|---|---|---|---|
| 1 | **Code is integrated faster than it is understood.** AI agents produce more than one person can review | PRs wait for days, or are approved without questions | At most 2 tasks at once until S1-06 is merged and 3 afterwards. One critical task at a time. Guided review before merging |
| 2 | **Stage 3 takes too long and nothing is published.** It is large and is published complete | Its first three milestones take longer than all of stage 2 | Fixed order of milestones; reduce depth as listed in [`roadmap.md`](roadmap.md) |
| 3 | **Duplicate charge through a badly resolved fallback** | An unknown attempt and a second provider in the same payment | [ADR 0005](../adr/0005-payment-outcomes-and-fallback.md), independent ledger and alert |
| 4 | **Concurrency tests that pass by luck** | Intermittent failures, or a test that passes after the protection is removed | Repetition, barriers, and checking that the test fails without the protection |
| 5 | **Saturating the main computer** | High memory use or a slow system | Limits and automatic stop in [`load-testing.md`](load-testing.md) |
| 6 | **Spaghetti code despite the rules** | Growing exceptions in the architecture tests | Rules enforced by CI; an exception needs an ADR |
| 7 | **Overengineering to complete the concept matrix** | A concept without a problem to solve | Smallest honest version, or a comparison in an ADR |
| 8 | **Very recent versions with incompatibilities** | A library without support for Spring Boot 4.2 or Angular 22 | Versions checked on 2026-12-24; check again when each stage starts |
| 9 | **A secret or private detail is published** | Scanner alert | Three barriers in [ADR 0010](../adr/0010-secrets-and-public-repository.md); revoke first |
| 10 | **The public lab becomes an attack surface** | Unexpected parameters or repeated runs | Fixed scenarios, one at a time, with limits. No access to the Docker socket; faults are injected in the network |
| 11 | **The demo has nowhere to run** | Stage 3 is close to its end without a decision | Decision set before its last milestone; video and local version as an alternative |
| 12 | **Exaggerated results** | A number without hardware or conditions | Publication rules in [`load-testing.md`](load-testing.md) |
| 13 | **Agents misread a task and invent requirements** | Files or features outside the task | Closed tasks with files and criteria; stop and ask when in doubt |
| 14 | **The replication slot fills the disk**, from stage 2 | The write-ahead log grows while Debezium is stopped | Size limit and alert |
