# 0009. Git Flow with artifacts built once

- **Status:** Accepted. [0014](0014-one-version-per-phase.md) replaces the version numbers of stage 2, and [0013](0013-messages-through-kafka.md) the `buf breaking` check. The branches, the image built once and the promotion by digest still hold
- **Date:** 2026-12-24

## Context

The project uses Git Flow and also wants immutable artifacts: what was tested is exactly what gets released. If `develop` builds one image for staging and `main` builds another for production, the released image was never tested.

## Options

1. **Trunk-based development.** Fits continuous deployment best. It does not show Git Flow, which is a goal here.
2. **Git Flow, building on each branch.** Simple, but production receives an untested image.
3. **Git Flow, building the release candidate once.**

## Decision

Option 3.

1. `feature/` and `fix/` start from `develop` and return through a PR.
2. From stage 3, `develop` deploys to staging for early feedback. Those images are never promoted.
3. `release/x.y.z` builds the candidate image. That digest goes through the full test suite.
4. Merging into `main` does not rebuild. CI checks that the content of `main` is identical to the release branch and tags the same digest.
5. `hotfix/` starts from `main`, follows steps 3 and 4, and is merged back into `develop`.

Versions: `v0.1.0` closes stage 1, `v0.2.0` stage 2 and `v1.0.0` stage 3, which is the published version. Later stages are minor versions.

## Consequences

- What runs in production was tested, and its digest proves it.
- More steps than trunk-based development for one person. The process is automated where possible.
- `buf breaking` compares with `main` and with `develop`, because staging holds messages from `develop`.

## Revisit when

Release branches add only waiting time and no findings.
