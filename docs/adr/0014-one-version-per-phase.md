# 0014. One version for all the images, one release per phase

- **Status:** Accepted. It replaces the version numbers of [0009](0009-git-flow-and-build-once.md)
- **Date:** 2026-12-29

## Context

[ADR 0009](0009-git-flow-and-build-once.md) gives one version to each stage. Stage 2 also required a version before and another after each extraction, to compare them in stage 3. The three extractions are done in parallel, and until now only the maintainer could merge into `main` and publish.

## Options

1. **One version for each service.** Services are released alone. The compatible combinations must be recorded and tested.
2. **One version for all, before and after each extraction.** Each move can be measured alone. The extractions would have to be done one after the other, with a release between them.
3. **One version for all, at the end of each phase.**

## Decision

Option 3. Every image has the same version number, also the ones that did not change.

| Version | What it has |
|---|---|
| `v0.2.0` | The messages through Kafka, still in one program |
| `v0.3.0` | The four services |
| `v0.4.0` | The failures of each service, tested |

- Stage 3 compares `v0.1.1`, `v0.2.0` and `v0.3.0`. `v1.0.0` still closes that stage.
- **Who publishes.** The maintainer delegated the merges into `develop` and `main`, and the releases, to the coordinating agent. Every check must be green. No other agent merges or publishes.
- **No PR waits for the maintainer.** It depends on CI and on the review.

The branches, the candidate that is built once and the promotion by digest of ADR 0009 do not change.

## Consequences

- There is only one combination of images to test and to run.
- A change in one service releases all of them.
- The comparison shows the cost of Kafka and the cost of the split. **It does not show the cost of each extraction alone.**
- The maintainer may learn how a change works after it is published. [`roadmap.md`](../planning/roadmap.md#learning) says how that is recovered.

## Revisit when

A service needs to be released alone, or a published version has a problem that a person would have stopped.
