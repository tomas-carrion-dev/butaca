#!/usr/bin/env bash
# Downloads images by digest and gives them the tag `candidate`, for the jobs of release.yml that test them.
# Usage: IMAGES="NAME@DIGEST ..." download-images.sh. Needs GITHUB_ACTOR and GH_TOKEN.
set -euo pipefail

docker login ghcr.io --username "$GITHUB_ACTOR" --password-stdin <<< "$GH_TOKEN"
for image in $IMAGES; do
  docker pull --quiet "$image"
  docker tag "$image" "${image%@*}:candidate"
done
