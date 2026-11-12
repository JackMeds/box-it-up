#!/usr/bin/env bash
# status.sh — 巡检: progress/*.md 心跳(>30m WARN, >60m STALL)、.accept 计数、重型锁、git 标签。
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
now=$(date +%s)
echo "== progress =="
for f in progress/*.md; do
  [ -f "$f" ] || continue
  age=$(( (now-$(stat -c %Y "$f"))/60 )); tag=OK; [ $age -gt 30 ] && tag=WARN; [ $age -gt 60 ] && tag=STALL
  printf '%-6s %4dm  %s\n' "$tag" "$age" "$f"
done
echo "== attempts =="
for f in .accept/*.attempts; do [ -f "$f" ] && echo "$(basename "$f" .attempts): $(cat "$f")/2"; done
echo "== heavy lock ($LOCK_FILE) =="
if [ -e "$LOCK_FILE" ] && ! flock -n "$LOCK_FILE" true 2>/dev/null; then echo "HELD"; else echo "free"; fi
echo "== git tags =="
git tag --list 2>/dev/null | tr '\n' ' '; echo
exit 0
