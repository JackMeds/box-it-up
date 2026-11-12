#!/usr/bin/env bash
# anchor-verify.sh — 校验 docs/API_ANCHORS.md 每条记录。
# 记录格式（Markdown 表格行）: | FQCN | .ref相对路径 | 关键签名 | 用途 |
# 跳过: 表头(FQCN 列含 "FQCN")、分隔行(---)、含 "NOT FOUND" 的行、非表格行。
# 规则: 1) .ref/<路径> 文件必须存在; 2) 关键签名(去首尾空白与反引号)必须能 grep -F 命中该文件:
#   先整串精确子串匹配; 未命中则按 ';' 拆成多段，每个非空段都必须各自命中。
# 签名里含 '|' 时: 第 3..倒数第2 列用 '|' 拼回。违规输出 "docs/API_ANCHORS.md:<行>: reason"，exit 1。
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
trim() { local s="$1"; s="${s#"${s%%[![:space:]]*}"}"; s="${s%"${s##*[![:space:]]}"}"; printf '%s' "$s"; }
unq() { local s; s="$(trim "$1")"; s="${s#\`}"; s="${s%\`}"; trim "$s"; }
[ -f "$ANCHORS" ] || { echo "$ANCHORS:0: file missing"; exit 1; }
fail=0; ln=0; n=0
while IFS= read -r line || [ -n "$line" ]; do
  ln=$((ln+1))
  [[ "$line" == \|* ]] || continue
  [[ "$line" == *"NOT FOUND"* ]] && continue
  IFS='|' read -ra c <<<"$line"
  cnt=${#c[@]}
  first="$(unq "${c[1]:-}")"
  [[ "$first" =~ ^[-:[:space:]]*$ ]] && continue
  [[ "${first^^}" == *FQCN* ]] && continue
  if [ "$cnt" -lt 5 ]; then echo "$ANCHORS:$ln: malformed row (need 4 columns)"; fail=1; continue; fi
  path="$(unq "${c[2]}")"
  sig=""; for ((i=3;i<=cnt-2;i++)); do sig+="${sig:+|}${c[$i]}"; done
  sig="$(unq "$sig")"
  n=$((n+1))
  if [[ "$path" == *..* || "$path" == /* || -z "$path" ]]; then echo "$ANCHORS:$ln: $first: illegal ref path '$path'"; fail=1; continue; fi
  f=".ref/$path"
  if [ ! -f "$f" ]; then echo "$ANCHORS:$ln: $first: ref file not found: $f"; fail=1; continue; fi
  if [ -z "$sig" ]; then echo "$ANCHORS:$ln: $first: empty signature"; fail=1; continue; fi
  if grep -qF -e "$sig" "$f"; then continue; fi
  ok=1; IFS=';' read -ra segs <<<"$sig"
  if [ "${#segs[@]}" -gt 1 ]; then
    for s in "${segs[@]}"; do
      s="$(trim "$s")"; [ -z "$s" ] && continue
      grep -qF -e "$s" "$f" || { echo "$ANCHORS:$ln: $first: signature segment not in $f: $s"; ok=0; }
    done
  else
    echo "$ANCHORS:$ln: $first: signature not in $f: $sig"; ok=0
  fi
  [ $ok -eq 1 ] || fail=1
done < "$ANCHORS"
[ $fail -eq 0 ] && echo "anchor-verify OK ($n entries)"
exit $fail
