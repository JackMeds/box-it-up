#!/usr/bin/env bash
# smoke-client.sh — 客户端启动冒烟（PLAN §4.5）。只看日志，不做视觉判断。
# PASS: 退出码 0 + 含 FF_SMOKE_OK + 无 Mixin 错误/崩溃报告; FF_EXPECT_JADE=1 时还须含 FF_JADE_PLUGIN_OK。
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
if [ -z "${FF_LOCK_HELD:-}" ]; then exec env FF_LOCK_HELD=1 flock "$LOCK_FILE" "$0" "$@"; fi
export JAVA_HOME="${JAVA_HOME:-/home/jackmeds/.local/jdks/jdk-25}"
export __GLX_VENDOR_LIBRARY_NAME=mesa LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe
mkdir -p "$REPO_ROOT/run"; OPT="$REPO_ROOT/run/options.txt"
if [ -f "$OPT" ]; then grep -q '^onboardAccessibility:' "$OPT" && sed -i 's/^onboardAccessibility:.*/onboardAccessibility:false/' "$OPT" || echo 'onboardAccessibility:false' >> "$OPT"; else echo 'onboardAccessibility:false' > "$OPT"; fi
[ -f /usr/share/vulkan/icd.d/lvp_icd.json ] && export VK_DRIVER_FILES=/usr/share/vulkan/icd.d/lvp_icd.json
export FF_SMOKE=1   # 防止 ./gradlew 未把 -D 转发给子进程
LOG="${FF_SMOKE_LOG:-$REPO_ROOT/build/smoke/client.log}"; mkdir -p "$(dirname "$LOG")"
setsid timeout 180s xvfb-run -a -s "-screen 0 1280x720x24 +extension GLX +render -noreset" ./gradlew runClient -Dfreezefactory.smoke=true --no-daemon </dev/null >"$LOG" 2>&1
rc=$?
[ "${FF_ACCEPT_CAPTURE:-}" = 1 ] && cat "$LOG"
bad=0
[ $rc -eq 0 ] || { echo "SMOKE FAIL: exit code $rc$([ $rc -eq 124 ] && echo ' (timeout 180s)')"; bad=1; }
grep -q 'FF_SMOKE_OK' "$LOG" || { echo "SMOKE FAIL: FF_SMOKE_OK missing"; bad=1; }
for pat in MixinApplyError MixinPrepareError MixinTargetAlreadyLoadedException '---- Minecraft Crash Report ----'; do
  grep -qF -e "$pat" "$LOG" && { echo "SMOKE FAIL: found $pat"; bad=1; }
done
if [ "${FF_EXPECT_JADE:-}" = 1 ]; then grep -q 'FF_JADE_PLUGIN_OK' "$LOG" || { echo "SMOKE FAIL: FF_JADE_PLUGIN_OK missing"; bad=1; }; fi
[ $bad -eq 0 ] && echo "smoke-client OK"
exit $bad
