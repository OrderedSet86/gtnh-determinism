#!/usr/bin/env bash
# Measurement chain for GTNH 2.9.2. Every step appends one line to $OUT/progress.
#
# Usage: measure.sh
#
# Builds the fix and probe jars from the working tree, deploys them to v292 and to copies of v290 and verify-284,
# checkpoints one CRIU image per level type, then runs:
#   - rows and spiral at radius 8, PROBE_SEARCH=true, seeds -777 42 1234567890 8675309, RWG2_CONTINENTS and rwg
#   - rows and spiral at radius 16, RWG2_CONTINENTS, the five seeds of the oil and stone results
#   - a cold launch pair on -777, radius 8, for each level type
#   - one cold boot at radius 4 on the 2.9.0 and 2.8.4 copies
set -uo pipefail
REPO=$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)
TOOLS=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
C=$HOME/.cache/gtnh-determinism
OUT=$C/v292-runs/measure
mkdir -p "$OUT"
export PROBE_JAVA=$HOME/.gradle/jdks/azul_systems__inc_-21-amd64-linux.2/bin/java
TRACES="-Djava.awt.headless=true -Dgtnhdet.dungeontrace=true -Dgtnhdet.oiltrace=true -Dgtnhdet.stonetrace=true"
step() { echo "$(date +%T) $*" >> "$OUT/progress"; }
errors() { grep -c 'ERROR\] \[mixin\]' "$@" 2>/dev/null | paste -sd' '; }

step "start"
for copy in v290-c292:v290 v284-c292:verify-284; do
  dst=${copy%%:*}; src=${copy#*:}
  [ -d "$C/$dst" ] || rsync -a --exclude World --exclude world --exclude backups --exclude logs --exclude crash-reports \
    --exclude .criu-ctl "$C/$src/" "$C/$dst/"
done
"$REPO/scripts/build-jar.sh" fix --deploy "$C/v292" "$C/v290-c292" "$C/v284-c292" > "$OUT/build-fix.log" 2>&1 \
  || { step "FAIL build fix"; exit 1; }
"$REPO/scripts/build-jar.sh" probe --deploy "$C/v292" "$C/v290-c292" "$C/v284-c292" > "$OUT/build-probe.log" 2>&1 \
  || { step "FAIL build probe"; exit 1; }
step "built fix $(grep md5 "$OUT/build-fix.log") probe $(grep md5 "$OUT/build-probe.log")"

for lt in RWG2_CONTINENTS rwg; do
  img=$OUT/criu-$lt
  for attempt in 1 2 3; do
    rm -rf "$img"
    LEVEL_TYPE=$lt PROBE_EXTRA_ARGS="$TRACES" env -u DISPLAY -u WAYLAND_DISPLAY \
      "$REPO/scripts/criu-harness.sh" "$C/v292" "$img" checkpoint > "$OUT/checkpoint-$lt-$attempt.log" 2>&1 && break
    step "checkpoint $lt attempt $attempt failed: $(tail -1 "$OUT/checkpoint-$lt-$attempt.log")"
    pid=$(cat "$C/v292/.criu-ctl/ready" 2>/dev/null); [ -n "$pid" ] && kill -9 "$pid" 2>/dev/null; sleep 3
  done
  [ -f "$img/mutable.pristine.tar" ] || { step "FAIL checkpoint $lt"; exit 1; }
  step "checkpoint $lt ok, boot mixin errors $(errors "$img/boot.log")"
done

for lt in RWG2_CONTINENTS rwg; do
  PROBE_SEARCH=true "$TOOLS/pairs.sh" "$OUT/criu-$lt" "$OUT/r8-$lt" 8 -777 42 1234567890 8675309 \
    > "$OUT/r8-$lt.log" 2>&1
  step "r8 $lt done, fails $(grep -c FAIL "$OUT/r8-$lt.log"), arm mixin errors $(errors "$OUT"/r8-"$lt"/*/fml.log)"
done
"$TOOLS/pairs.sh" "$OUT/criu-RWG2_CONTINENTS" "$OUT/r16" 16 42 8218033039576139462 8675309 -1297854885530077460 \
  1234567890 > "$OUT/r16.log" 2>&1
step "r16 done, fails $(grep -c FAIL "$OUT/r16.log"), arm mixin errors $(errors "$OUT"/r16/*/fml.log)"

cold() { # cold <name> <server> <seed> <radius> [LEVEL_TYPE]
  local name=$1 server=$2 seed=$3 radius=$4 lt=${5:-}
  mkdir -p "$OUT/cold/$name"
  LEVEL_TYPE=$lt PROBE_SEARCH=true PROBE_EXTRA_ARGS="$TRACES" env -u DISPLAY -u WAYLAND_DISPLAY \
    "$REPO/scripts/run-probe.sh" "$server" "$seed" rows "$OUT/cold/$name/probe.json" "$radius" \
    > "$OUT/cold/$name/run.log" 2>&1
  local status=$?
  cp "$server/logs/fml-server-latest.log" "$OUT/cold/$name/fml.log" 2>/dev/null
  cp -a "$server/World" "$OUT/cold/$name/World" 2>/dev/null
  step "cold $name exit $status mixin errors $(errors "$OUT/cold/$name/fml.log")"
}
cold launch-RWG2_CONTINENTS-a "$C/v292" -777 8 RWG2_CONTINENTS
cold launch-RWG2_CONTINENTS-b "$C/v292" -777 8 RWG2_CONTINENTS
cold launch-rwg-a "$C/v292" -777 8 rwg
cold launch-rwg-b "$C/v292" -777 8 rwg
cold boot-290 "$C/v290-c292" -777 4
cold boot-284 "$C/v284-c292" -777 4
step "end"
