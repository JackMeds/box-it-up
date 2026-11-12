#!/usr/bin/env bash
# compat.sh <mod|all> — 单模组隔离运行 compatGameTestServer（PLAN §8.3）。
# 每个模组: 只把目标 jar + 必选前置 jar 复制到独立临时 mods 目录，通过 FF_COMPAT_MOD=<slug>、FF_COMPAT_MODS_DIR 传给 build.gradle。
# 判定: PASS(退出0) / SKIP(缺 jar) / FF_FAULT(日志有 dev.jackmeds.freezefactory 异常帧或 FF_FAULT 标记，
#   或不含 FF 的基线运行通过) / MOD_SELF_CRASH(不加载 FF 的基线(FF_COMPAT_NO_FF=1)同样失败)。
# 输出 build/accept/COMPAT/{summary.json,matrix.md}; 只有存在 FF_FAULT 时退出 1。
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
TARGET="${1:?usage: compat.sh <mod|all>}"
if [ -z "${FF_LOCK_HELD:-}" ]; then exec env FF_LOCK_HELD=1 flock "$LOCK_FILE" "$0" "$@"; fi
export JAVA_HOME="${JAVA_HOME:-/home/jackmeds/.local/jdks/jdk-25}"
CONF="$SCRIPT_DIR/compat-mods.conf"; JARS="${FF_COMPAT_JAR_DIR:-$REPO_ROOT/run/compat-jars}"
OUT="build/accept/COMPAT"; mkdir -p "$OUT/logs"
declare -A PRE; slugs=()
while IFS='|' read -r s p _; do s="$(echo "$s" | xargs)"; [[ -z "$s" || "$s" == \#* ]] && continue; PRE[$s]="$(echo "${p:-}" | tr -d ' ')"; slugs+=("$s"); done < "$CONF"
if [ "$TARGET" != all ]; then [[ -n "${PRE[$TARGET]+x}" ]] || { echo "unknown mod $TARGET"; exit 2; }; slugs=("$TARGET"); fi
run_one() { # slug noff
  local slug="$1" noff="$2" d; d="$(mktemp -d /tmp/ff-compat-mods.XXXXXX)"
  for s in "$slug" $(echo "${PRE[$slug]}" | tr ',' ' '); do cp "$JARS"/"$s"*.jar "$d"/ 2>/dev/null; done
  local log="$OUT/logs/$slug$([ "$noff" = 1 ] && echo -baseline).log"
  FF_COMPAT_MOD="$slug" FF_COMPAT_MODS_DIR="$d" FF_COMPAT_NO_FF="$noff" timeout 600s ./gradlew compatGameTestServer --no-daemon >"$log" 2>&1
  local rc=$?; rm -rf "$d"; echo "$rc $log"
}
res=(); fault=0
for slug in "${slugs[@]}"; do
  if ! ls "$JARS"/"$slug"*.jar >/dev/null 2>&1; then res+=("$slug|SKIP|jar not found in $JARS"); continue; fi
  miss=""; for p in $(echo "${PRE[$slug]}" | tr ',' ' '); do ls "$JARS"/"$p"*.jar >/dev/null 2>&1 || miss+="$p "; done
  [ -n "$miss" ] && { res+=("$slug|SKIP|missing prerequisite jar: $miss"); continue; }
  read -r rc log < <(run_one "$slug" 0)
  if [ "$rc" -eq 0 ]; then res+=("$slug|PASS|"); continue; fi
  if grep -qE "at ${FF_PKG_DOT//./\\.}\.|FF_FAULT" "$log"; then res+=("$slug|FF_FAULT|ff frame/marker in $log"); fault=1; continue; fi
  read -r brc blog < <(run_one "$slug" 1)
  if [ "$brc" -ne 0 ]; then res+=("$slug|MOD_SELF_CRASH|fails without FF too ($blog)")
  else res+=("$slug|FF_FAULT|fails only with FF loaded ($log)"); fault=1; fi
done
python3 - "$OUT" "${res[@]}" <<'PY'
import json,sys
out=sys.argv[1]; rows=[r.split("|",2) for r in sys.argv[2:]]
json.dump({"gate":"COMPAT","results":[{"mod":a,"verdict":b,"note":c} for a,b,c in rows],
 "ff_fault":[a for a,b,c in rows if b=="FF_FAULT"]},open(out+"/summary.json","w"),indent=1)
open(out+"/matrix.md","w").write("| mod | verdict | note |\n|---|---|---|\n"+"".join(f"| {a} | {b} | {c} |\n" for a,b,c in rows))
PY
cat "$OUT/matrix.md"
exit $fault
