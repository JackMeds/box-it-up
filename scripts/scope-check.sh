#!/usr/bin/env bash
# scope-check.sh <GATE> [BASE_REF=stage0]
# 合并: git diff --name-only BASE...HEAD, git diff --name-only, git diff --cached --name-only, 未跟踪(排除 ignore)。
# 每个文件必须匹配 GATE 允许路径(** 跨目录, * 单段)。S0 放行全部。
# 非 S0: docs/API_ANCHORS.md 相对 BASE 不得删除/篡改已有非空行(只准末尾追加)。
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
GATE="${1:?usage: scope-check.sh <GATE> [BASE_REF]}"
if [ -n "${2:-}" ]; then BASE="$2"
elif git rev-parse -q --verify "stage0-cr3^{commit}" >/dev/null 2>&1; then BASE="stage0-cr3"
elif git rev-parse -q --verify "stage0-cr2^{commit}" >/dev/null 2>&1; then BASE="stage0-cr2"
elif git rev-parse -q --verify "stage0-cr1^{commit}" >/dev/null 2>&1; then BASE="stage0-cr1"
else BASE="stage0"; fi
P="src/main/java/$FF_PKG"
COMMON=("docs/API_ANCHORS.md" "docs/IDEAS.md" "progress/**" "docs/cr/**")
case "$GATE" in
  S0) echo "scope-check OK (S0: all repo files allowed)"; exit 0;;
  A) ALLOW=("$P/server/**" "$P/mixin/common/**" "src/main/resources/freezefactory.common.mixins.json" "${COMMON[@]}");;
  B) ALLOW=("$P/profiling/**" "${COMMON[@]}");;
  C) ALLOW=("$P/client/**" "$P/mixin/client/**" "src/main/resources/freezefactory.client.mixins.json" "${COMMON[@]}");;
  D) ALLOW=("$P/compat/jade/**" "${COMMON[@]}");;
  COMPAT-TESTS) ALLOW=("src/compatTest/**" "build.gradle" "docs/HUMAN_CHECKLIST.md" "docs/COMPAT_MODS.md" "${COMMON[@]}");;
  S2) ALLOW=("$P/**" "src/main/resources/META-INF/**" "src/main/resources/freezefactory.*.mixins.json" "src/main/resources/assets/**" "src/main/resources/data/**" "src/compatTest/**" "build.gradle" "README.md" "docs/HUMAN_CHECKLIST.md" "docs/screenshots/**" "${COMMON[@]}");;
  COMPAT) ALLOW=("$P/**" "src/main/resources/**" "docs/COMPAT_RESULTS.md" "docs/screenshots/**" "${COMMON[@]}");;
  FIX-*)
    ALLOW=("${COMMON[@]}")
    if [ -f "progress/$GATE-allow.txt" ]; then
      while IFS= read -r l || [ -n "$l" ]; do l="${l%%#*}"; l="$(echo "$l" | xargs)"; [ -n "$l" ] && ALLOW+=("$l"); done < "progress/$GATE-allow.txt"
    else echo "scope: progress/$GATE-allow.txt missing"; exit 1; fi;;
  *) echo "scope: unknown gate $GATE"; exit 1;;
esac
git rev-parse --git-dir >/dev/null 2>&1 || { echo "scope: not a git repo"; exit 1; }
git rev-parse -q --verify "$BASE^{commit}" >/dev/null || { echo "scope: base ref '$BASE' not found"; exit 1; }
files="$( { git diff --name-only "$BASE...HEAD"; git diff --name-only; git diff --cached --name-only; git ls-files --others --exclude-standard; } | sort -u | sed '/^$/d')"
printf '%s\n' "${ALLOW[@]}" > /tmp/ff-scope-allow.$$
trap 'rm -f /tmp/ff-scope-allow.$$' EXIT
viol="$(printf '%s\n' "$files" | python3 -c '
import sys,re
pats=[l.rstrip("\n") for l in open(sys.argv[1]) if l.strip()]
def rx(p):
    if p.endswith("/") : p+="**"
    out="";i=0
    while i<len(p):
        if p.startswith("**",i): out+=".*";i+=2
        elif p[i]=="*": out+="[^/]*";i+=1
        elif p[i]=="?": out+="[^/]";i+=1
        else: out+=re.escape(p[i]);i+=1
    return re.compile("^"+out+"$")
rs=[rx(p) for p in pats]
for f in sys.stdin.read().split("\n"):
    if f and not any(r.match(f) for r in rs): print(f"{f}: outside allowed paths of gate")
' /tmp/ff-scope-allow.$$)"
fail=0
[ -n "$viol" ] && { printf '%s\n' "$viol"; fail=1; }
if git diff "$BASE" -- "$ANCHORS" | grep -v '^--- ' | grep -E '^-' | grep -qE '^-[[:space:]]*[^[:space:]]'; then
  echo "$ANCHORS: existing lines deleted/modified (append-only violated)"; fail=1
fi
[ $fail -eq 0 ] && echo "scope-check OK ($GATE)"
exit $fail
