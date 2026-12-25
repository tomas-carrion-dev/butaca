#!/usr/bin/env bash
# Fails if an image has a critical vulnerability (CVSS 9 or more) with a fix. The others are only counted.
# Usage: scan-image.sh IMAGE:TAG. Needs osv-scanner and jq.
set -euo pipefail

image=$1
report=$(mktemp)
trap 'rm -f "$report"' EXIT

code=0
osv-scanner scan image --verbosity error --format json --output-file "$report" "$image" || code=$?
# 1 means that it found something. Any other is a scan that did not work
[ "$code" -le 1 ] || exit "$code"

critical=$(jq -r '
  [.results[].packages[] | .package as $package | .vulnerabilities as $all
    | .groups[] | select((.max_severity | tonumber? // 0) >= 9) | .ids as $ids | .max_severity as $score
    | $all[] | select(.id | IN($ids[]))
    # Each version of a distribution has its own fixes
    | {id, fixed: [.affected[]?
        | select(.package.name == $package.name and .package.ecosystem == $package.ecosystem)
        | .ranges[]?.events[].fixed // empty]}
    | select(.fixed != [])
    | "\($package.name) \($package.version): \(.id), CVSS \($score), fixed in \(.fixed | unique | join(", "))"
  ] | unique[]' "$report")
total=$(jq '[.results[].packages[].groups[].ids[0]] | unique | length' "$report")

echo "$image: $total known vulnerabilities"
if [ -n "$critical" ]; then
  echo "Critical, with a fix:"
  echo "$critical"
  exit 1
fi
