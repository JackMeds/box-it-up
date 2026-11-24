#!/usr/bin/env bash
# capture-screenshots.sh — 启动真实客户端进入超平坦创造世界并拍摄 6 张 1280x720 原生游戏截图（CR-3）。
set -uo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
if [ -z "${FF_LOCK_HELD:-}" ]; then exec env FF_LOCK_HELD=1 flock "$LOCK_FILE" "$0" "$@"; fi

export JAVA_HOME="${JAVA_HOME:-/home/jackmeds/.local/jdks/jdk-25}"
export __GLX_VENDOR_LIBRARY_NAME=mesa
export LIBGL_ALWAYS_SOFTWARE=1
export GALLIUM_DRIVER=llvmpipe
[ -f /usr/share/vulkan/icd.d/lvp_icd.json ] && export VK_DRIVER_FILES=/usr/share/vulkan/icd.d/lvp_icd.json

OUT_DIR="${FF_SHOWCASE_DIR:-$REPO_ROOT/docs/screenshots}"
mkdir -p "$OUT_DIR" "$REPO_ROOT/run" "$REPO_ROOT/build/showcase"
rm -f "$OUT_DIR"/*.png

OPT="$REPO_ROOT/run/options.txt"
set_opt() {
  local key="$1" val="$2"
  if [ -f "$OPT" ] && grep -q "^${key}:" "$OPT"; then
    sed -i "s|^${key}:.*|${key}:${val}|" "$OPT"
  else
    echo "${key}:${val}" >> "$OPT"
  fi
}
set_opt "onboardAccessibility" "false"
set_opt "tutorialStep" "none"
set_opt "fov" "70"
set_opt "bobView" "false"
set_opt "lang" "zh_cn"
set_opt "guiScale" "3"
set_opt "renderDistance" "8"
set_opt "pauseOnLostFocus" "false"

export FF_SHOWCASE=1
export FF_SHOWCASE_DIR="$OUT_DIR"
LOG="$REPO_ROOT/build/showcase/client.log"

setsid timeout 240s xvfb-run -a -s "-screen 0 1280x720x24 +extension GLX +render -noreset" \
  ./gradlew runClient -Dfreezefactory.showcase=true --no-daemon </dev/null >"$LOG" 2>&1
rc=$?

# Screenshot.grab saves into <dir>/screenshots/<forceName>
if [ -d "$OUT_DIR/screenshots" ]; then
  mv -f "$OUT_DIR/screenshots"/*.png "$OUT_DIR/" 2>/dev/null || true
  rmdir "$OUT_DIR/screenshots" 2>/dev/null || true
fi

if [ $rc -ne 0 ] || ! grep -q 'FF_SHOWCASE_OK' "$LOG"; then
  echo "SHOWCASE FAIL: exit=$rc (see $LOG)"
  tail -n 30 "$LOG"
  exit 1
fi

ls -lh "$OUT_DIR"/*.png
echo "capture-screenshots OK"
