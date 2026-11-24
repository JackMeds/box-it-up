#!/usr/bin/env bash
# accept.sh <GATE> — 唯一验收入口（PLAN §4.1）。退出码: 0 PASS, 1 FAIL, 3 REFUSED, 2 用法错误。
# 计数器说明: 步骤1-4 的廉价预检失败不消耗次数(不跑重型命令); 进入步骤5 即 +1(最多 2 次, 第 3 次拒绝)。
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
export JAVA_HOME="${JAVA_HOME:-/home/jackmeds/.local/jdks/jdk-25}"
GATE="${1:-}"
[[ "$GATE" =~ ^(S0|A|B|C|D|COMPAT-TESTS|S2|COMPAT|FIX-[A-Za-z0-9_-]+)$ ]] || { echo "usage: accept.sh <S0|A|B|C|D|COMPAT-TESTS|S2|COMPAT|FIX-n>"; exit 2; }
git rev-parse --git-dir >/dev/null 2>&1 || { echo "not a git repo"; exit 2; }
mkdir -p .accept "build/accept/$GATE"
for ig in .accept/ build/; do grep -qxF "$ig" "$(git rev-parse --git-dir)/info/exclude" 2>/dev/null || echo "$ig" >> "$(git rev-parse --git-dir)/info/exclude"; done
OUT="build/accept/$GATE"; CNT=".accept/$GATE.attempts"
ATT=$(cat "$CNT" 2>/dev/null || echo 0); [[ "$ATT" =~ ^[0-9]+$ ]] || ATT=0
START=$(date +%s)
[ -f "$OUT/summary.json" ] && grep -q '"result": "\(FAIL\|PASS\)"' "$OUT/summary.json" && cp "$OUT/summary.json" "$OUT/summary.prev.json"

if [ "$ATT" -ge 2 ]; then
  echo "REFUSED: gate $GATE already used $ATT/2 attempts. Output ONLY the circuit-breaker brief (progress/$GATE-BREAKER.md), then stop."
  B="progress/$GATE-BREAKER.md"
  if [ ! -f "$B" ]; then
    mkdir -p progress
    FE=$(python3 - "$OUT/summary.prev.json" <<'PY' 2>/dev/null
import json,sys
try:
    s=json.load(open(sys.argv[1])); fe=s.get("first_error") or {}
    print(f'{fe.get("type","")}: {fe.get("msg","")}'); [print("  "+f) for f in fe.get("frames",[])[:3]]
except Exception: print("(no previous summary; see build/accept/<GATE>/excerpt.txt)")
PY
)
    cat > "$B" <<EOT
任务/GATE: $GATE   attempt: 2/2   结果: FAIL
1. 失败现象（来自 summary.first_error，≤5 行）
$FE
2. 对照真值：我调用的签名 vs .ref 中的真实签名（文件:行）
   TODO-FILL
3. 已尝试的两种修法，以及各自失败的原因（各 ≤3 行）
   TODO-FILL
4. 我的判断：根因属于 [API 不符 / 规格矛盾 / 环境问题 / 测试缺陷]
   TODO-FILL
5. 建议从 §7.3 的裁决选项中选择第 _ 项，理由 ≤2 行
   TODO-FILL
EOT
  fi
  python3 "$SCRIPT_DIR/excerpt.py" --gate "$GATE" --attempt "$ATT" --result REFUSED --exit 3 --secs 0 --out "$OUT" --log "$OUT/full.log"
  exit 3
fi

: > "$OUT/full.log"; for f in integrity scope api stub; do : > "$OUT/$f.txt"; done
finish_fail() { # $1=exit code
  python3 "$SCRIPT_DIR/excerpt.py" --gate "$GATE" --attempt "$ATT" --result FAIL --exit "$1" --secs $(( $(date +%s)-START )) --out "$OUT" --log "$OUT/full.log"
  echo "ACCEPT FAIL ($GATE) — read $OUT/summary.json and $OUT/excerpt.txt only"; exit 1; }

# 2) integrity
if [ "$GATE" != S0 ]; then
  PBASE="stage0"; git rev-parse -q --verify "stage0-cr1^{commit}" >/dev/null && PBASE="stage0-cr1"; git rev-parse -q --verify "stage0-cr2^{commit}" >/dev/null && PBASE="stage0-cr2"; git rev-parse -q --verify "stage0-cr3^{commit}" >/dev/null && PBASE="stage0-cr3"
  paths=("${PROTECTED_PATHS[@]}")
  if ! git rev-parse -q --verify "$PBASE^{commit}" >/dev/null; then echo "tag $PBASE missing" > "$OUT/integrity.txt"
  else
    {
      git diff --name-only "$PBASE" -- "${paths[@]}"
      git ls-files --others --exclude-standard -- "${paths[@]}"
      if git rev-parse -q --verify refs/tags/compat-tests-frozen >/dev/null && [ "$GATE" != COMPAT-TESTS ]; then
        git diff --name-only compat-tests-frozen -- src/compatTest/
        git ls-files --others --exclude-standard -- src/compatTest/
      fi
    } | sort -u | sed '/^$/d;s/$/: protected path modified vs stage0/' > "$OUT/integrity.txt"
  fi
  [ -s "$OUT/integrity.txt" ] && { cat "$OUT/integrity.txt"; finish_fail 1; }
fi
# 3) scope
"$SCRIPT_DIR/scope-check.sh" "$GATE" > "$OUT/scope.txt" 2>&1 || { cat "$OUT/scope.txt"; finish_fail 1; }
: > "$OUT/scope.txt"
# 4) guards
g=0
"$SCRIPT_DIR/anchor-verify.sh" > "$OUT/api.txt" 2>&1 || g=1
"$SCRIPT_DIR/api-guard.sh" >> "$OUT/api.txt" 2>&1 || g=1
"$SCRIPT_DIR/stub-guard.sh" > "$OUT/stub.txt" 2>&1 || g=1
[ $g -eq 1 ] && { cat "$OUT/api.txt" "$OUT/stub.txt"; finish_fail 1; }
: > "$OUT/api.txt"; : > "$OUT/stub.txt"

# 5) counter +1 then heavy command under lock
ATT=$((ATT+1)); echo "$ATT" > "$CNT"
case "$GATE" in
  S0) CMD='./gradlew compileJava compileGametestJava --no-daemon && scripts/selftest.sh && scripts/smoke-client.sh';;
  A) CMD='FF_TEST_FILTER=server ./gradlew runGameTestServer -Dff.test.filter=server --no-daemon';;
  B) CMD='FF_TEST_FILTER=profiling ./gradlew runGameTestServer -Dff.test.filter=profiling --no-daemon';;
  C) CMD='./gradlew compileJava --no-daemon && scripts/smoke-client.sh';;
  D) CMD='./gradlew compileJava --no-daemon && FF_EXPECT_JADE=1 scripts/smoke-client.sh';;
  COMPAT-TESTS) CMD='./gradlew compileCompatTestJava --no-daemon';;
  S2) CMD='FF_TEST_FILTER=all ./gradlew runGameTestServer -Dff.test.filter=all --no-daemon && scripts/smoke-client.sh';;
  COMPAT) CMD='scripts/compat.sh all';;
  FIX-*) [ -f "progress/$GATE-cmd.txt" ] || { echo "progress/$GATE-cmd.txt missing" > "$OUT/scope.txt"; finish_fail 1; }
         CMD="$(cat "progress/$GATE-cmd.txt")";;
esac
set -o pipefail
flock "$LOCK_FILE" env FF_LOCK_HELD=1 FF_ACCEPT_CAPTURE=1 bash -c "$CMD" > "$OUT/full.log" 2>&1
RC=$?
SECS=$(( $(date +%s)-START ))
# 6) summary/excerpt
RES=FAIL; [ $RC -eq 0 ] && RES=PASS
python3 "$SCRIPT_DIR/excerpt.py" --gate "$GATE" --attempt "$ATT" --result "$RES" --exit "$RC" --secs "$SECS" --out "$OUT" --log "$OUT/full.log"
# 7) pass => commit + tags
if [ $RC -eq 0 ]; then
  git add -A && git commit -q -m "gate $GATE pass" --allow-empty && git tag -f "gate-$GATE-pass" >/dev/null
  [ "$GATE" = S0 ] && git tag -f stage0 >/dev/null
  [ "$GATE" = COMPAT-TESTS ] && git tag -f compat-tests-frozen >/dev/null
  echo "ACCEPT PASS ($GATE) — tagged gate-$GATE-pass. Task finished: do not rerun."
  exit 0
fi
echo "ACCEPT FAIL ($GATE) attempt $ATT/2 — read $OUT/summary.json and $OUT/excerpt.txt only"
exit 1
