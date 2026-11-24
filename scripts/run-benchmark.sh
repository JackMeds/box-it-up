#!/usr/bin/env bash
# run-benchmark.sh — Launch headless NeoForge server to capture real MSPT scaling curve (1..24 factories)
# and render docs/release/assets/performance_comparison.png directly from measured data.
set -uo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
if [ -z "${FF_LOCK_HELD:-}" ]; then exec env FF_LOCK_HELD=1 flock "$LOCK_FILE" "$0" "$@"; fi

export JAVA_HOME="${JAVA_HOME:-/home/jackmeds/.local/jdks/jdk-25}"

BENCH_DIR="$REPO_ROOT/run/bench"
OUT_JSON="$REPO_ROOT/docs/release/benchmark_data.json"
LOG_DIR="$REPO_ROOT/build/benchmark"
mkdir -p "$BENCH_DIR" "$LOG_DIR" "$(dirname "$OUT_JSON")"

rm -rf "$BENCH_DIR/world"
cat > "$BENCH_DIR/eula.txt" <<'EOF'
eula=true
EOF
cat > "$BENCH_DIR/server.properties" <<'EOF'
online-mode=false
level-type=minecraft\:flat
spawn-monsters=false
spawn-animals=false
spawn-npcs=false
max-tick-time=-1
pause-when-empty-seconds=0
gamemode=creative
difficulty=peaceful
pvp=false
view-distance=10
simulation-distance=10
enable-status=false
EOF

export FF_BENCHMARK=1
export FF_BENCHMARK_OUT="$OUT_JSON"
LOG="$LOG_DIR/server.log"

setsid timeout 300s ./gradlew runServer -Dfreezefactory.benchmark=true --no-daemon </dev/null >"$LOG" 2>&1
rc=$?

if [ $rc -ne 0 ] || ! grep -q 'FF_BENCHMARK_OK' "$LOG" || [ ! -f "$OUT_JSON" ]; then
  echo "BENCHMARK FAIL: exit=$rc (see $LOG)"
  tail -n 40 "$LOG"
  exit 1
fi

python3 "$REPO_ROOT/scripts/render-assets.py" --chart
cat "$OUT_JSON"
echo "run-benchmark OK"
