#!/usr/bin/env bash
# Final verification chain for the oil and stone fixes. Every step appends one line to $LOG/progress.
set -uo pipefail
REPO=$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)
C=$HOME/.cache/gtnh-determinism
OS=$C/oilstone
LOG=$OS/final; mkdir -p "$LOG"
export PROBE_JAVA=$HOME/.gradle/jdks/azul_systems__inc_-21-amd64-linux.2/bin/java
step() { echo "$(date +%T) $*" >> "$LOG/progress"; }
step "start"
"$REPO/scripts/build-jar.sh" fix --deploy "$C/v290" "$C/verify-284" > "$LOG/build-fix.log" 2>&1 || { step "FAIL build fix"; exit 1; }
"$REPO/scripts/build-jar.sh" probe --deploy "$C/v290" "$C/verify-284" > "$LOG/build-probe.log" 2>&1 || { step "FAIL build probe"; exit 1; }
step "built $(grep md5 "$LOG/build-fix.log") probe $(grep md5 "$LOG/build-probe.log")"
for attempt in 1 2 3; do
  rm -rf "$OS/criu-final"
  PROBE_EXTRA_ARGS="-Djava.awt.headless=true -Dgtnhdet.oiltrace=true -Dgtnhdet.stonetrace=true -Dgtnhdet.deepslatetrace=true" \
    env -u DISPLAY -u WAYLAND_DISPLAY "$REPO/scripts/criu-harness.sh" "$C/v290" "$OS/criu-final" checkpoint > "$LOG/checkpoint-$attempt.log" 2>&1 && break
  step "checkpoint attempt $attempt failed: $(grep -m1 Error "$LOG/checkpoint-$attempt.log")"
  # a failed dump leaves the JVM stopped; the harness wrote its pid to the control dir
  pid=$(cat "$C/v290/.criu-ctl/ready" 2>/dev/null); [ -n "$pid" ] && kill -9 "$pid" 2>/dev/null; sleep 3
done
[ -f "$OS/criu-final/mutable.pristine.tar" ] || { step "FAIL checkpoint"; exit 1; }
step "checkpoint ok, mixin errors $(grep -c 'ERROR\] \[mixin\]' "$OS/criu-final/boot.log")"
cd "$OS"
PROBE_SETTLETICKS=1200 TAG=settle tools/pairs.sh criu-final r16final 16 8675309 > "$LOG/settle.log" 2>&1; step "settle pair done"
tools/pairs.sh criu-final r16final 16 8675309 > "$LOG/nosettle.log" 2>&1; step "unsettled pair done"
SEEDS="101 102 103 104 105 106 107 108 109 110 111 112"
ORDERS=rows tools/pairs.sh criu-final bal-fix 16 $SEEDS > "$LOG/bal-fix.log" 2>&1; step "balance fix done"
ORDERS=rows tools/pairs.sh criu-trace-1 bal-base 16 $SEEDS > "$LOG/bal-base.log" 2>&1; step "balance base done"
cold() { # cold <name> <seed> <radius> [LEVEL_TYPE] [server]
  local name=$1 seed=$2 radius=$3 lt=${4:-} server=${5:-$C/v290}
  mkdir -p "$OS/cold/$name"
  LEVEL_TYPE=$lt PROBE_EXTRA_ARGS="-Djava.awt.headless=true" env -u DISPLAY -u WAYLAND_DISPLAY \
    "$REPO/scripts/run-probe.sh" "$server" "$seed" rows "$OS/cold/$name/probe.json" "$radius" > "$OS/cold/$name/run.log" 2>&1
  local status=$?
  cp "$server/logs/fml-server-latest.log" "$OS/cold/$name/fml.log" 2>/dev/null
  cp -a "$server/World" "$OS/cold/$name/World" 2>/dev/null
  step "cold $name exit $status mixin errors $(grep -c 'ERROR\] \[mixin\]' "$OS/cold/$name/fml.log" 2>/dev/null) selected $(grep -oE 'OilGenPinMixin|GtStonePinMixin|gtStoneShape.unsupported' "$OS/cold/$name/fml.log" | sort -u | tr '\n' ' ')"
}
cold launch-777-a -777 12; cold launch-777-b -777 12
cold launch-8675309-a 8675309 12; cold launch-8675309-b 8675309 12
cold boot-rwg -777 4 rwg
cold boot-284 -777 4 "" "$C/verify-284"
step "end"
