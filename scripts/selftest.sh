#!/usr/bin/env bash
# selftest.sh — 在 /tmp/ff-selftest-$$ 隔离 git 仓库中测试全部门禁脚本。全部断言通过才 exit 0。
if [ -n "${FF_IN_SELFTEST:-}" ]; then echo "selftest: recursion guard"; exit 0; fi
export FF_IN_SELFTEST=1
SRC="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
T="/tmp/ff-selftest-$$"; rm -rf "$T"; mkdir -p "$T"
trap 'rm -rf "$T"' EXIT
export FF_LOCK_FILE="$T/lock"; export FF_STUB_FAIL_FILE="$T/stub-fail"; unset FF_LOCK_HELD
PASS=0; FAILN=0
ok()  { PASS=$((PASS+1)); }
bad() { FAILN=$((FAILN+1)); echo "  FAIL: $1"; }
# expect <name> <exit-code> <output-grep|-> cmd...
expect() { local n="$1" want="$2" pat="$3"; shift 3; local o; o="$("$@" 2>&1)"; local rc=$?
  if [ $rc -ne $want ]; then bad "$n (exit $rc, want $want): $(echo "$o" | head -3)"; return; fi
  if [ "$pat" != - ] && ! grep -qE -e "$pat" <<<"$o"; then bad "$n (output lacks /$pat/): $(echo "$o" | head -3)"; return; fi
  ok; }
P="dev/jackmeds/freezefactory"
R="$T/repo"; mkdir -p "$R"; cd "$R" || exit 1
export REPO_ROOT="$R"
git init -q . ; git config user.email t@t; git config user.name t
mkdir -p scripts docs progress .ref/net/minecraft "src/main/java/$P/"{api,server,client} src/gametest src/main/resources/assets/freezefactory/lang
cp "$SRC"/* scripts/ 2>/dev/null; rm -f scripts/compat-mods.conf.bak
printf 'plan\n' > docs/PLAN.md; printf 'rules\n' > AGENTS.md; printf '{}\n' > src/main/resources/assets/freezefactory/lang/en_us.json
printf 'class T{}\n' > src/gametest/T.java; printf 'package a; public interface Api{}\n' > "src/main/java/$P/api/Api.java"
cat > .ref/net/minecraft/Foo.java <<'J'
package net.minecraft;
public class Foo { public static int bar(int x) { return x; } public void baz() {} }
J
cat > docs/API_ANCHORS.md <<'M'
# anchors
| FQCN | .ref path | key signature | use |
|---|---|---|---|
| net.minecraft.Foo | net/minecraft/Foo.java | `public class Foo` | base |
| net.minecraft.Multi | net/minecraft/Foo.java | `public static int bar(int x); public void baz()` | multi |
| net.minecraft.Gone | - | - | NOT FOUND, use Foo |
M
cat > gradlew <<'G'
#!/usr/bin/env bash
echo "stub gradlew $*"
if [ -f "$FF_STUB_FAIL_FILE" ]; then
  echo 'Exception in thread "main" java.lang.IllegalStateException: boom'
  echo '	at dev.jackmeds.freezefactory.server.Freezer.run(Freezer.java:10)'
  echo '	at java.base/java.lang.Thread.run(Thread.java:1)'
  echo 'Caused by: java.lang.NullPointerException: inner'
  echo '	at net.minecraft.Foo.bar(Foo.java:1)'
  exit 1
fi
exit 0
G
chmod +x gradlew scripts/*.sh scripts/*.py
git add -A; git commit -qm base; git tag stage0
S=scripts

echo "[anchor-verify]"
expect "anchor good" 0 "OK" $S/anchor-verify.sh
cp docs/API_ANCHORS.md /tmp/anch.$$
echo '| net.minecraft.Bad | net/minecraft/Foo.java | `nonexistent sig` | x |' >> docs/API_ANCHORS.md
expect "anchor bad sig" 1 "signature not in" $S/anchor-verify.sh
cp /tmp/anch.$$ docs/API_ANCHORS.md
echo '| net.minecraft.Bad | net/minecraft/Nope.java | `x` | x |' >> docs/API_ANCHORS.md
expect "anchor missing file" 1 "ref file not found" $S/anchor-verify.sh
cp /tmp/anch.$$ docs/API_ANCHORS.md
echo '| net.minecraft.Bad | net/minecraft/Foo.java | `public void baz(); no such` | x |' >> docs/API_ANCHORS.md
expect "anchor bad segment" 1 "segment" $S/anchor-verify.sh
cp /tmp/anch.$$ docs/API_ANCHORS.md; rm -f /tmp/anch.$$

echo "[api-guard]"
J="src/main/java/$P/server/Ok.java"
printf 'package x;\nimport net.minecraft.Foo;\nimport static net.minecraft.Foo.bar;\npublic class Ok {}\n' > $J
expect "api good" 0 "OK" $S/api-guard.sh
printf 'package x;\nimport net.minecraft.Unreg;\npublic class Ok {}\n' > $J
expect "api unregistered import" 1 "Ok.java:2: import not in" $S/api-guard.sh
printf 'package x;\nimport net.minecraft.Gone;\npublic class Ok {}\n' > $J
expect "api NOT FOUND import" 1 "NOT FOUND" $S/api-guard.sh
printf 'package x;\nimport net.minecraft.*;\npublic class Ok {}\n' > $J
expect "api wildcard" 1 "wildcard" $S/api-guard.sh
printf 'package x;\nimport net.neoforged.fml.Unknown;\n' > $J
expect "api neoforged unregistered" 1 "not in" $S/api-guard.sh
printf 'package x;\nimport static net.minecraft.Unreg.thing;\n' > $J
expect "api static unregistered" 1 "net.minecraft.Unreg" $S/api-guard.sh
for pat in IItemHandler ItemStackHandler IFluidHandler IEnergyStorage BakedModel getOrCreateTag 'x.getTag(1)' 'x.setTag (1)' '@GameTest(a=1)' RenderLevelStageEvent; do
  printf 'package x;\nclass Ok { Object o = %s; }\n' "$pat" > $J
  expect "api banned $pat" 1 "Ok.java:2" $S/api-guard.sh
done
printf 'package x;\nclass Ok { int getTagless; }\n' > $J
expect "api legit identifier" 0 "OK" $S/api-guard.sh
echo '| net.neoforged.client.event.RenderLevelStageEvent | net/minecraft/Foo.java | `public class Foo` | proven |' >> docs/API_ANCHORS.md
printf 'package x;\nimport net.neoforged.client.event.RenderLevelStageEvent;\nclass Ok {}\n' > $J
expect "api RenderLevelStageEvent allowed when anchored" 0 "OK" $S/api-guard.sh
git checkout -q docs/API_ANCHORS.md
echo 'ForbiddenThing' > docs/API_BANNED_EXTRA.txt
printf 'package x;\nclass Ok { ForbiddenThing t; }\n' > $J
expect "api extra banned" 1 "EXTRA" $S/api-guard.sh
rm docs/API_BANNED_EXTRA.txt; rm $J

echo "[stub-guard]"
J="src/main/java/$P/server/S.java"
printf 'class S { void a(){ } }\n' > $J
expect "stub good" 0 "OK" $S/stub-guard.sh
for pat in '// TODO x' '// FIXME x' 'throw new UnsupportedOperationException();' 'Object o = NotImplemented;' '// stub'; do
  printf 'class S {\n void a(){ %s\n }\n}\n' "$pat" > $J
  [[ "$pat" == //* ]] && printf 'class S {\n void a(){}\n %s\n}\n' "$pat" > $J
  expect "stub marker $pat" 1 "S.java" $S/stub-guard.sh
done
printf 'class S {\n @Override\n public void a() {\n }\n}\n' > $J
expect "stub empty override" 1 "empty @Override" $S/stub-guard.sh
printf 'class S {\n @Override public void a() {}\n}\n' > $J
expect "stub empty override oneline" 1 "empty @Override" $S/stub-guard.sh
printf 'class S {\n @Override\n public void a() {\n  // just a comment\n }\n}\n' > $J
expect "stub comment-only override" 1 "empty @Override" $S/stub-guard.sh
printf 'class S {\n // intentional-noop: nothing to clean\n @Override\n public void a() {}\n}\n' > $J
expect "stub intentional-noop above" 0 "OK" $S/stub-guard.sh
printf 'class S {\n @Override\n public void a() {\n  // intentional-noop: vanilla hook unused\n }\n}\n' > $J
expect "stub intentional-noop inside" 0 "OK" $S/stub-guard.sh
printf 'class S {\n @Override\n public int a() { return 1; }\n}\n' > $J
expect "stub nonempty override" 0 "OK" $S/stub-guard.sh
rm $J

echo "[scope-check]"
expect "scope S0 all" 0 "OK" $S/scope-check.sh S0
expect "scope clean tree A" 0 "OK" $S/scope-check.sh A
mkdir -p "src/main/java/$P/profiling"
echo x > "src/main/java/$P/profiling/B.java"
expect "scope A rejects profiling (untracked)" 1 "profiling/B.java" $S/scope-check.sh A
expect "scope B allows profiling" 0 "OK" $S/scope-check.sh B
git add -A
expect "scope A rejects staged" 1 "profiling/B.java" $S/scope-check.sh A
git commit -qm c1
expect "scope A rejects committed vs base" 1 "profiling/B.java" $S/scope-check.sh A
git reset -q --hard stage0; git clean -qfd
mkdir -p progress "src/main/java/$P/server"
echo x >> "src/main/java/$P/server/Z.java"
expect "scope A allows server" 0 "OK" $S/scope-check.sh A
echo y > progress/foo.md; echo z > docs/IDEAS.md
expect "scope A allows progress/IDEAS" 0 "OK" $S/scope-check.sh A
echo y > README.md
expect "scope A rejects README" 1 "README.md" $S/scope-check.sh A
expect "scope S2 allows README" 0 "OK" $S/scope-check.sh S2
rm README.md
rm -f "src/main/java/$P/server/Z.java"
expect "scope FIX without allow" 1 "allow.txt missing" $S/scope-check.sh FIX-1
echo "src/extra/**" > progress/FIX-1-allow.txt; mkdir -p src/extra; echo q > src/extra/e.txt
expect "scope FIX allow glob" 0 "OK" $S/scope-check.sh FIX-1
expect "scope unknown gate" 1 "unknown" $S/scope-check.sh NOPE
rm -rf src/extra progress/FIX-1-allow.txt
echo "| net.minecraft.New | net/minecraft/Foo.java | \`public class Foo\` | appended |" >> docs/API_ANCHORS.md
expect "scope anchors append ok" 0 "OK" $S/scope-check.sh A
sed -i 's/base/BASE-CHANGED/' docs/API_ANCHORS.md
expect "scope anchors modify rejected" 1 "append-only" $S/scope-check.sh A
git checkout -q docs/API_ANCHORS.md
sed -i '/Multi/d' docs/API_ANCHORS.md
expect "scope anchors delete rejected" 1 "append-only" $S/scope-check.sh A
expect "scope anchors S0 exempt" 0 "OK" $S/scope-check.sh S0
git checkout -q docs/API_ANCHORS.md; git clean -qfd
mkdir -p progress "src/main/java/$P/server"

echo "[excerpt]"
cat > $T/full.log <<'L'
noise
[Mixin] MixinApplyError: bad target
Exception in thread "main" java.lang.IllegalStateException: boom
	at a.b.C.d(C.java:1)
	at dev.jackmeds.freezefactory.server.F.run(F.java:2)
Caused by: java.lang.NullPointerException: inner
	at x.Y.z(Y.java:3)
GAMETEST_FAIL ff.test.freeze.furnace: expected frozen
GAMETEST_PASS ff.test.ok
L
for i in $(seq 1 100); do echo "	at pad.P$i.m(P.java:$i)" >> $T/full.log; done
python3 $S/excerpt.py --gate A --attempt 1 --result FAIL --exit 1 --secs 5 --out $T/ex --log $T/full.log
n=$(wc -l < $T/ex/excerpt.txt)
[ "$n" -le 60 ] && ok || bad "excerpt >60 lines ($n)"
grep -q 'dev.jackmeds.freezefactory.server.F.run' $T/ex/excerpt.txt && grep -q 'Caused by: java.lang.NullPointerException' $T/ex/excerpt.txt && grep -q MixinApplyError $T/ex/excerpt.txt && grep -q 'furnace: expected frozen' $T/ex/excerpt.txt && ok || bad "excerpt content"
python3 - $T/ex/summary.json <<'PY' && ok || bad "summary.json schema"
import json,sys
s=json.load(open(sys.argv[1]))
assert s["gate"]=="A" and s["result"]=="FAIL" and s["tests"]["failed"]==["ff.test.freeze.furnace"] and s["tests"]["passed"]==1
assert s["first_error"]["type"]=="java.lang.IllegalStateException" and len(s["first_error"]["frames"])<=8
assert any("dev.jackmeds.freezefactory" in f for f in s["first_error"]["frames"]) and set(s["violations"])=={"integrity","scope","api","stub"}
PY

echo "[accept]"
rm -rf .accept build; git status --porcelain | grep -q . && { git add -A; git commit -qm clean; }
# integrity: tamper protected paths
echo hack >> AGENTS.md
expect "accept integrity AGENTS" 1 "AGENTS.md: protected" $S/accept.sh A
git checkout -q AGENTS.md
echo hack >> "src/main/java/$P/api/Api.java"
expect "accept integrity api/" 1 "api/Api.java: protected" $S/accept.sh A
git checkout -q .
echo hack > src/gametest/New.java
expect "accept integrity untracked gametest" 1 "gametest/New.java" $S/accept.sh A
rm src/gametest/New.java
echo "# x" >> scripts/lib.sh
expect "accept integrity scripts" 1 "scripts/lib.sh: protected" $S/accept.sh A
git checkout -q scripts/lib.sh
[ ! -f .accept/A.attempts ] || [ "$(cat .accept/A.attempts)" = 0 ] && ok || bad "precheck failures consumed attempts"
# scope via accept
mkdir -p "src/main/java/$P/profiling"; echo x > "src/main/java/$P/profiling/B.java"
expect "accept scope" 1 "profiling/B.java" $S/accept.sh A
rm -rf "src/main/java/$P/profiling"
# guard via accept
printf 'class G { // TODO\n}\n' > "src/main/java/$P/server/G.java"
expect "accept stub-guard" 1 "forbidden stub" $S/accept.sh A
grep -q 'forbidden stub' build/accept/A/summary.json && ok || bad "violations in summary"
rm "src/main/java/$P/server/G.java"
# two failures then refusal
touch "$FF_STUB_FAIL_FILE"
expect "accept fail #1" 1 "ACCEPT FAIL" $S/accept.sh A
grep -q '"attempt": 1' build/accept/A/summary.json && grep -q 'IllegalStateException' build/accept/A/summary.json && ok || bad "fail summary"
expect "accept fail #2" 1 "ACCEPT FAIL" $S/accept.sh A
[ "$(cat .accept/A.attempts)" = 2 ] && ok || bad "counter"
expect "accept refused #3" 3 "REFUSED" $S/accept.sh A
grep -q '"result": "REFUSED"' build/accept/A/summary.json && ok || bad "REFUSED summary"
[ -f progress/A-BREAKER.md ] && grep -q 'IllegalStateException' progress/A-BREAKER.md && grep -q 'attempt: 2/2' progress/A-BREAKER.md && ok || bad "BREAKER.md"
expect "accept refused #4" 3 "REFUSED" $S/accept.sh A
rm progress/A-BREAKER.md
# pass => commit + tag
rm -f "$FF_STUB_FAIL_FILE"; echo ok > src/main/java/../../../x.txt 2>/dev/null; rm -f x.txt
mkdir -p src/compatTest/java; echo "class C{}" > src/compatTest/java/C.java; echo p > progress/ct.md
before=$(git rev-parse HEAD)
expect "accept pass COMPAT-TESTS" 0 "ACCEPT PASS" $S/accept.sh COMPAT-TESTS
[ "$(git rev-parse HEAD)" != "$before" ] && git log -1 --format=%s | grep -q 'gate COMPAT-TESTS pass' && ok || bad "auto commit"
git rev-parse -q --verify refs/tags/gate-COMPAT-TESTS-pass >/dev/null && git rev-parse -q --verify refs/tags/compat-tests-frozen >/dev/null && ok || bad "tags"
grep -q '"result": "PASS"' build/accept/COMPAT-TESTS/summary.json && ok || bad "PASS summary"
[ -z "$(git status --porcelain)" ] && ok || bad "tree clean after commit"
# frozen compatTest now protected for other gates (tag compat-tests-frozen is at HEAD, protection diffs vs stage0)
echo more >> src/compatTest/java/C.java
expect "accept compatTest frozen" 1 "compatTest/java/C.java: protected" $S/accept.sh B
git checkout -q .
# other scripts sanity
expect "status runs" 0 "progress" $S/status.sh
expect "smoke-client syntax" 0 - bash -n $S/smoke-client.sh
expect "compat syntax" 0 - bash -n $S/compat.sh
cd "$SRC" || true
echo "selftest: $PASS passed, $FAILN failed"
[ $FAILN -eq 0 ]
