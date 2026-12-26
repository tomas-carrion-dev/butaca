#!/usr/bin/env bash
# Installs OSV-Scanner on a GitHub runner, for the next steps of the job.
# The only place with its version, for ci.yml and release.yml.
set -euo pipefail

version=2.8.1
sha256=57f5f728d1d2e5fe74c38e9e900d3ce707316b206360cfc3a798eb997d183b1f

mkdir -p "$RUNNER_TEMP/bin"
curl -fsSL --retry 3 -o "$RUNNER_TEMP/bin/osv-scanner" \
  "https://github.com/google/osv-scanner/releases/download/v$version/osv-scanner_linux_amd64"
echo "$sha256  $RUNNER_TEMP/bin/osv-scanner" | sha256sum --check
chmod +x "$RUNNER_TEMP/bin/osv-scanner"
echo "$RUNNER_TEMP/bin" >> "$GITHUB_PATH"
