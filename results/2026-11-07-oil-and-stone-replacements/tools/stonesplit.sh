#!/usr/bin/env bash
# Balance split of the GT stone fix: one CRIU image per arm, 12 seeds on rows at radius 16, oil fix off in every
# balance arm. Then rows against spiral at radius 16 on five seeds with the default jar. One line per step in
# $LOG/progress.
set -uo pipefail
REPO=$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)
TOOLS=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
C=$HOME/.cache/gtnh-determinism
OS=$C/oilstone
LOG=$OS/split; mkdir -p "$LOG"
export PROBE_JAVA=$HOME/.gradle/jdks/azul_systems__inc_-21-amd64-linux.2/bin/java
step() { echo "$(date +%T) $*" >> "$LOG/progress"; }
checkpoint() { # checkpoint <image> <flags>
  local image=$1 flags=$2
  for attempt in 1 2 3; do
    rm -rf "$OS/$image"
    PROBE_EXTRA_ARGS="-Djava.awt.headless=true $flags" env -u DISPLAY -u WAYLAND_DISPLAY \
      "$REPO/scripts/criu-harness.sh" "$C/v290" "$OS/$image" checkpoint > "$LOG/$image-$attempt.log" 2>&1 && break
    step "$image attempt $attempt failed: $(grep -m1 Error "$LOG/$image-$attempt.log")"
    pid=$(cat "$C/v290/.criu-ctl/ready" 2>/dev/null); [ -n "$pid" ] && kill -9 "$pid" 2>/dev/null; sleep 3
  done
  [ -f "$OS/$image/mutable.pristine.tar" ] || { step "FAIL checkpoint $image"; return 1; }
  step "$image ok, mixin errors $(grep -c 'ERROR\] \[mixin\]' "$OS/$image/boot.log")"
}
step "start"
"$REPO/scripts/build-jar.sh" fix --deploy "$C/v290" "$C/verify-284" > "$LOG/build-fix.log" 2>&1 || { step "FAIL build fix"; exit 1; }
step "built $(grep md5 "$LOG/build-fix.log")"
SEEDS="101 102 103 104 105 106 107 108 109 110 111 112"
cd "$OS"
arm() { # arm <name> <flags>
  checkpoint "criu-split-$1" "-Dgtnhdet.oilpin=false $2" || return
  ORDERS=rows "$TOOLS/pairs.sh" "criu-split-$1" "split-$1" 16 $SEEDS > "$LOG/$1.log" 2>&1; step "arm $1 done"
}
arm off "-Dgtnhdet.stonepin=false"
arm centre-pk "-Dgtnhdet.stoneprobe=centre"
arm centre-nopk "-Dgtnhdet.stoneprobe=centre -Dgtnhdet.stonepockets=false"
arm any-pk ""
arm any-nopk "-Dgtnhdet.stonepockets=false"
checkpoint criu-split-route "-Dgtnhdet.stonetrace=true" && {
  "$TOOLS/pairs.sh" criu-split-route split-route 16 42 8218033039576139462 8675309 -1297854885530077460 1234567890 \
    > "$LOG/route.log" 2>&1; step "route pairs done"; }
step "end"
