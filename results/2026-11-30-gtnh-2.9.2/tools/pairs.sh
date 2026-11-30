#!/usr/bin/env bash
# Run rows and spiral (or the orders in ORDERS) for each seed from one CRIU image, and keep the world, the
# probe JSON and the server logs of every arm.
#
# Usage: pairs.sh <images-dir> <out-root> <radius> <seed>...
# Env: SERVER (default v292), ORDERS (default "rows spiral"), PROBE_SETTLETICKS, PROBE_SEARCH, TAG (subdir suffix)
set -euo pipefail
REPO=$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)
SERVER=${SERVER:-$HOME/.cache/gtnh-determinism/v292}
IMAGES=$(realpath "$1"); mkdir -p "$2"; ROOT=$(realpath "$2"); RADIUS=$3; shift 3
export PROBE_JAVA=$HOME/.gradle/jdks/azul_systems__inc_-21-amd64-linux.2/bin/java
for seed in "$@"; do
  for order in ${ORDERS:-rows spiral}; do
    arm="$ROOT/$seed-$order${TAG:+-$TAG}"
    if [ -f "$arm/probe.json" ]; then echo "skip $arm"; continue; fi
    rm -rf "$arm"; mkdir -p "$arm"
    status=0
    "$REPO/scripts/criu-harness.sh" "$SERVER" "$IMAGES" run "$seed" "$order" "$arm/probe.json.tmp" "$RADIUS" > "$arm/harness.log" 2>&1 || status=$?
    cp "$IMAGES/boot.log" "$arm/stdout.log"
    cp "$SERVER/logs/fml-server-latest.log" "$arm/fml.log" 2>/dev/null || true
    if [ "$status" -ne 0 ]; then echo "FAIL $arm"; tail -3 "$arm/harness.log"; continue; fi
    cp -a "$SERVER/World" "$arm/World"
    mv "$arm/probe.json.tmp" "$arm/probe.json"
    echo "done $arm $(grep -c '\[oiltrace\] built' "$arm/stdout.log" || true) oil builds"
  done
done
