# 0010. Secrets and public repository hygiene

- **Status:** Accepted
- **Date:** 2026-12-24

## Context

The repo is public from the first commit. Anything published must be considered known forever, even if it is deleted later.

## Options

1. **Encrypted secrets in the repo.** Versioned with the code. A leaked key exposes the whole history.
2. **External secret manager.** Strong. Too heavy for a local environment.
3. **Secrets outside the repo, with fictional local values.**

## Decision

Option 3 for stages 1 to 3.

- `.env.example` documents each variable with a fictional value. `.env` is ignored.
- Local passwords are generated on first start and are valid only inside the local network.
- CI uses GitHub secrets. Workflows from forks do not receive them.
- Three barriers: a local pre-commit check, GitHub push protection and a scan of the history in CI.
- Actions are pinned by commit and use minimum permissions. No self-hosted runners.
- Private notes and infrastructure details stay out: no hostnames, addresses, network layout or neighbouring services. Measurements state only CPU, memory and versions.

## Consequences

- Cloning and starting the project needs no secret.
- A leaked secret is revoked first and cleaned from the history afterwards.

## Revisit when

Stage 4 introduces Kubernetes, which needs its own mechanism.
