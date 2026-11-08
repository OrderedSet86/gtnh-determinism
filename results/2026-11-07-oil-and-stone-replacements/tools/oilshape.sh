#!/usr/bin/env bash
# Oil sphere A/B: one jar, candidate position pinned in both arms, -Dgtnhdet.oilshape=false in one.
set -uo pipefail
REPO=$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)
C=$HOME/.cache/gtnh-determinism; OS=$C/oilstone; LOG=$OS/shape; mkdir -p "$LOG"
export PROBE_JAVA=$HOME/.gradle/jdks/azul_systems__inc_-21-amd64-linux.2/bin/java
step() { echo "$(date +%T) $*" >> "$LOG/progress"; }
step start
"$REPO/scripts/build-jar.sh" fix --deploy "$C/v290" > "$LOG/build.log" 2>&1 || { step "FAIL build"; exit 1; }
step "built $(grep md5 "$LOG/build.log")"
image() { # image <dir> <extra flags>
  for attempt in 1 2 3; do
    rm -rf "$OS/$1"
    PROBE_EXTRA_ARGS="-Djava.awt.headless=true -Dgtnhdet.oiltrace=true $2" env -u DISPLAY -u WAYLAND_DISPLAY \
      "$REPO/scripts/criu-harness.sh" "$C/v290" "$OS/$1" checkpoint > "$LOG/$1-$attempt.log" 2>&1 && { step "image $1 ok, mixin errors $(grep -c 'ERROR\] \[mixin\]' "$OS/$1/boot.log")"; return 0; }
    pid=$(cat "$C/v290/.criu-ctl/ready" 2>/dev/null); [ -n "$pid" ] && kill -9 "$pid" 2>/dev/null; sleep 3
    step "image $1 attempt $attempt failed"
  done
  return 1
}
SEEDS=$(seq 201 240)
cd "$OS"
image criu-shape-on "" || exit 1
ORDERS=rows tools/pairs.sh criu-shape-on shape-on 16 $SEEDS > "$LOG/on.log" 2>&1; step "shape on: $(ls shape-on | wc -l) arms"
image criu-shape-off "-Dgtnhdet.oilshape=false" || exit 1
ORDERS=rows tools/pairs.sh criu-shape-off shape-off 16 $SEEDS > "$LOG/off.log" 2>&1; step "shape off: $(ls shape-off | wc -l) arms"
step end
