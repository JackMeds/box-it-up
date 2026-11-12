#!/usr/bin/env python3
"""excerpt.py — 确定性生成 summary.json 与 excerpt.txt (PLAN §4.4)。
用法: excerpt.py --gate G --attempt N --result PASS|FAIL|REFUSED --exit C --secs S --out DIR [--log full.log]
DIR 下若有 integrity.txt scope.txt api.txt stub.txt (每行一条违规)则读入 violations。
excerpt.txt 严格 <=60 行: 首个异常 + Caused by 链 + <=8 关键帧(优先 dev.jackmeds.freezefactory) + Mixin 错误 + 失败测试/断言消息。
"""
import argparse, json, os, re, sys
FF = "dev.jackmeds.freezefactory"
ap = argparse.ArgumentParser()
ap.add_argument("--gate", required=True); ap.add_argument("--attempt", type=int, default=0)
ap.add_argument("--result", required=True); ap.add_argument("--exit", type=int, default=0, dest="code")
ap.add_argument("--secs", type=int, default=0); ap.add_argument("--out", required=True)
ap.add_argument("--log", default=None)
a = ap.parse_args()
out = a.out; os.makedirs(out, exist_ok=True)
log = a.log or os.path.join(out, "full.log")
lines = []
if os.path.isfile(log):
    lines = open(log, encoding="utf-8", errors="replace").read().split("\n")
def cut(s, n=300): s = s.rstrip(); return s if len(s) <= n else s[:n] + "..."
exc_re = re.compile(r'^(?:Exception in thread "[^"]*" )?([\w$.]+(?:Exception|Error|Throwable))(?::\s*(.*))?$')
frame_re = re.compile(r"^\s+at\s+\S")
caused_re = re.compile(r"^Caused by:\s*(.*)$")
first = None; chain = []; frames = []
for i, l in enumerate(lines):
    m = exc_re.match(l.strip()) if not l.startswith("\t") else None
    if m and not l.startswith(" "):
        first = {"type": m.group(1), "msg": m.group(2) or "", "idx": i}; break
if first:
    j = first["idx"] + 1; chain = [cut(lines[first["idx"]])]
    while j < len(lines):
        l = lines[j]
        if frame_re.match(l): frames.append(cut(l.strip(), 200))
        elif caused_re.match(l): chain.append(cut(l))
        elif l.strip().startswith("... ") and l.strip().endswith("more"): pass
        else: break
        j += 1
sel = [f for f in frames if FF in f][:8]
for f in frames:
    if len(sel) >= 8: break
    if f not in sel: sel.append(f)
sel = [f for f in frames if f in sel][:8]
mixin = []
for l in lines:
    if re.search(r"Mixin(Apply|Prepare)Error|MixinTargetAlreadyLoadedException|InvalidInjectionException|InjectionError|Mixin apply failed|Mixin transformation", l):
        if cut(l) not in mixin: mixin.append(cut(l))
failed, passed = [], set(); asserts = []
for l in lines:
    m = re.search(r"GAMETEST_FAIL\s+(\S+?)(?::(?:\s+(.*))?)?\s*$", l) or re.search(r"[Tt]est\s+(\S+)\s+failed!?(?::\s*(.*))?", l) or re.search(r"Required test (\S+) failed(?::\s*(.*))?", l)
    if m:
        if m.group(1) not in failed: failed.append(m.group(1))
        if m.group(2): asserts.append(cut(f"{m.group(1)}: {m.group(2)}", 240))
        continue
    m = re.search(r"GAMETEST_PASS\s+(\S+)", l) or re.search(r"[Tt]est\s+(\S+)\s+passed", l)
    if m: passed.add(m.group(1))
passed -= set(failed)
viol = {}
for k, f in (("integrity", "integrity.txt"), ("scope", "scope.txt"), ("api", "api.txt"), ("stub", "stub.txt")):
    p = os.path.join(out, f)
    viol[k] = [cut(x, 200) for x in open(p, encoding="utf-8", errors="replace").read().split("\n") if x.strip()][:20] if os.path.isfile(p) else []
fe = None
if first:
    fe = {"type": first["type"], "msg": cut(first["msg"], 300), "frames": sel}
elif a.result == "FAIL":
    tail = [x for x in lines if x.strip()][-1:] 
    vfirst = next((v[0] for v in viol.values() if v), None)
    fe = {"type": "NONE", "msg": cut(vfirst or (tail[0] if tail else ""), 300), "frames": []}
summary = {"gate": a.gate, "attempt": a.attempt, "result": a.result, "exit": a.code, "secs": a.secs,
           "tests": {"total": len(passed) + len(failed), "passed": len(passed), "failed": failed},
           "first_error": fe, "violations": viol, "log": os.path.relpath(log, os.getcwd()) if os.path.isabs(log) else log}
json.dump(summary, open(os.path.join(out, "summary.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
ex = [f"gate={a.gate} attempt={a.attempt} result={a.result} exit={a.code}"]
if chain: ex += chain[:12] + sel
for k, v in viol.items():
    if v: ex += [f"[{k}] {x}" for x in v[:6]]
ex += mixin[:10]
ex += asserts[:10] if asserts else [f"FAILED TEST {t}" for t in failed[:10]]
if len(ex) > 60: ex = ex[:59] + ["... (truncated)"]
open(os.path.join(out, "excerpt.txt"), "w", encoding="utf-8").write("\n".join(ex) + "\n")
