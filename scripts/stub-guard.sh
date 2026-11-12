#!/usr/bin/env bash
# stub-guard.sh — 防空壳。src/main/java 禁止: TODO FIXME UnsupportedOperationException NotImplemented "// stub"，
# 以及方法体为空(仅空白或仅注释)的 @Override。白名单: @Override 同行/上一行/方法体内注释含 "intentional-noop:"。
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
exec python3 - "$REPO_ROOT" <<'PY'
import os, re, sys
root = sys.argv[1]
words = [(re.compile(r"\bTODO\b"),"TODO"),(re.compile(r"\bFIXME\b"),"FIXME"),
 (re.compile(r"UnsupportedOperationException"),"UnsupportedOperationException"),
 (re.compile(r"NotImplemented"),"NotImplemented"),(re.compile(r"//\s*stub",re.I),"// stub")]
empty = re.compile(r"@Override\b[^{};]*?\{((?:\s|//[^\n]*|/\*.*?\*/)*)\}", re.S)
viol = []
for d, _, files in os.walk(os.path.join(root, "src/main/java")):
    for fn in sorted(files):
        if not fn.endswith(".java"): continue
        p = os.path.join(d, fn); rel = os.path.relpath(p, root)
        txt = open(p, encoding="utf-8", errors="replace").read()
        for i, line in enumerate(txt.split("\n"), 1):
            for rx, name in words:
                if rx.search(line): viol.append(f"{rel}:{i}: forbidden stub marker {name}")
        lines = txt.split("\n")
        for m in empty.finditer(txt):
            ln = txt.count("\n", 0, m.start()) + 1
            prev = lines[ln-2] if ln >= 2 else ""
            ctx = m.group(0) + "\n" + prev
            if "intentional-noop:" in ctx: continue
            viol.append(f"{rel}:{ln}: empty @Override body (add 'intentional-noop: <reason>' comment if deliberate)")
for v in viol: print(v)
if viol: sys.exit(1)
print("stub-guard OK")
PY
