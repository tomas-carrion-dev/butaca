#!/usr/bin/env bash
# Runs the end-to-end tests against a disposable copy of the environment, with its own name, port and
# volumes. With BUTACA_VERSION it tests the images of that version. Without it, it builds them.
# Playwright receives the arguments: bash frontend/e2e/run.sh --repeat-each=10
# Needs Docker, and in frontend/: npm ci, and npx playwright install chromium.
set -euo pipefail
cd "$(dirname "$0")/.."

project=butaca-e2e
export BUTACA_PORT=8097
files=(--file ../infra/compose.yaml)
if [ -n "${BUTACA_VERSION:-}" ]; then files+=(--file ../infra/compose.published.yaml); fi

# Git Bash on Windows would change the paths of the containers
docker() { MSYS_NO_PATHCONV=1 command docker "$@"; }
compose() { docker compose --project-name "$project" "${files[@]}" "$@"; }
remove_everything() { compose --progress quiet down --volumes --rmi local; }

finish() {
  local code=$?
  # Next to the report, which Playwright has already written
  if [ "$code" -ne 0 ]; then
    mkdir -p playwright-report
    compose logs --no-color --timestamps > playwright-report/containers.log 2>&1 || true
  fi
  remove_everything
  exit "$code"
}

remove_everything
rm -rf playwright-report test-results
trap finish EXIT
compose --progress quiet up --detach --wait

export BUTACA_E2E_SITE=http://localhost:$BUTACA_PORT
export BUTACA_E2E_PROJECT=$project
BUTACA_E2E_PASSWORD=$(compose exec -T keycloak cat /run/butaca/demo-password)
export BUTACA_E2E_PASSWORD

npx playwright test --config e2e/playwright.config.ts "$@"
