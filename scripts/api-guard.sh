#!/usr/bin/env bash
# api-guard.sh — 防 API 幻觉。扫描 src/main/java 下全部 .java:
#  a) net.minecraft / net.neoforged / snownee.jade 的 import: 禁通配符; import static 剥离成员名得类 FQCN;
#     FQCN 必须在 docs/API_ANCHORS.md 登记且非 NOT FOUND。
#  b) 禁用旧 API 正则(命中即 FAIL)；docs/API_BANNED_EXTRA.txt 每行一个 ERE 扩展(# 注释)。
#     RenderLevelStageEvent 仅当 anchors 已实证登记(非 NOT FOUND)才放行。
# 输出 path:line: reason ，违规 exit 1。
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
exec python3 - "$REPO_ROOT" <<'PY'
import os, re, sys
root = sys.argv[1]
anch = os.path.join(root, "docs/API_ANCHORS.md")
registered, notfound = set(), set()
if os.path.isfile(anch):
    for line in open(anch, encoding="utf-8"):
        if not line.startswith("|"): continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if not cells: continue
        fq = cells[0].strip("`").strip()
        if not fq or set(fq) <= set("-: ") or "FQCN" in fq.upper(): continue
        (notfound if "NOT FOUND" in line else registered).add(fq)
else:
    print("docs/API_ANCHORS.md:0: file missing (no imports can be verified)")
banned = [
 (r"\bIItemHandler\b","legacy IItemHandler (use ResourceHandler)"),
 (r"\bItemStackHandler\b","legacy ItemStackHandler"),
 (r"\bIFluidHandler\b","legacy IFluidHandler"),
 (r"\bIEnergyStorage\b","legacy IEnergyStorage"),
 (r"\bBakedModel\b","legacy BakedModel"),
 (r"\bgetOrCreateTag\b","legacy item NBT getOrCreateTag"),
 (r"\.getTag\s*\(","legacy item NBT .getTag("),
 (r"\.setTag\s*\(","legacy item NBT .setTag("),
 (r"@GameTest\s*\(","legacy @GameTest( annotation style"),
]
if not any(f.endswith(".RenderLevelStageEvent") for f in registered):
    banned.append((r"\bRenderLevelStageEvent\b","RenderLevelStageEvent not anchored (unproven in this version)"))
extra = os.path.join(root, "docs/API_BANNED_EXTRA.txt")
if os.path.isfile(extra):
    for l in open(extra, encoding="utf-8"):
        l = l.strip()
        if l and not l.startswith("#"): banned.append((l, "banned by API_BANNED_EXTRA: " + l))
banned = [(re.compile(p), m) for p, m in banned]
imp = re.compile(r"^\s*import\s+(static\s+)?((?:net\.minecraft|net\.neoforged|snownee\.jade)\.[^;]+);")
viol = []
base = os.path.join(root, "src/main/java")
for d, _, files in os.walk(base):
    for fn in sorted(files):
        if not fn.endswith(".java"): continue
        p = os.path.join(d, fn); rel = os.path.relpath(p, root)
        for i, line in enumerate(open(p, encoding="utf-8", errors="replace"), 1):
            m = imp.match(line)
            if m:
                name = re.sub(r"\s+", "", m.group(2))
                if name.endswith(".*"):
                    viol.append(f"{rel}:{i}: wildcard import forbidden: {name}"); continue
                fq = name.rsplit(".", 1)[0] if m.group(1) else name
                if fq in notfound and fq not in registered:
                    viol.append(f"{rel}:{i}: import marked NOT FOUND in anchors: {fq}")
                elif fq not in registered:
                    viol.append(f"{rel}:{i}: import not in docs/API_ANCHORS.md: {fq}")
            for rx, msg in banned:
                if rx.search(line): viol.append(f"{rel}:{i}: {msg}")
for v in viol: print(v)
if viol: sys.exit(1)
print("api-guard OK")
PY
