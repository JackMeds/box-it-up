# S0-GATES trace（规格 → 文件）
| 规格 | 实现 |
|---|---|
| §4.1.1 计数器/REFUSED/BREAKER(附录B)/exit 3 | scripts/accept.sh（`ATT -ge 2` 分支） |
| §4.1.2 integrity vs stage0（+compat-tests-frozen） | scripts/accept.sh（`# 2) integrity`） |
| §4.1.3 scope-check（4 路合并 + anchors 只追加） | scripts/scope-check.sh |
| §4.1.4 api-guard / stub-guard / anchor-verify | scripts/api-guard.sh, stub-guard.sh, anchor-verify.sh |
| §4.1.5 门禁命令表 + flock + FF_LOCK_HELD | scripts/accept.sh（`case "$GATE"`） |
| §4.1.6/§4.4 summary.json + excerpt.txt ≤60 行 | scripts/excerpt.py |
| §4.1.7 通过即 commit + tag（stage0 / compat-tests-frozen） | scripts/accept.sh 末段 |
| §4.2 anchors 校验 / import 白名单 / 禁用模式 | anchor-verify.sh；api-guard.sh（+API_BANNED_EXTRA.txt） |
| §4.3 防空壳（含 intentional-noop 白名单） | scripts/stub-guard.sh |
| §4.5 smoke-client（FF_SMOKE=1、timeout 180s、xvfb） | scripts/smoke-client.sh |
| §8.3 PASS/FF_FAULT/MOD_SELF_CRASH/SKIP | scripts/compat.sh（+compat-mods.conf） |
| §7.2 心跳巡检 | scripts/status.sh |
| 自测 80 条断言（/tmp 隔离仓库） | scripts/selftest.sh |

说明：预检(步骤2-4)失败不消耗 attempts，进入步骤5才 +1。GameTest 结果解析识别 `GAMETEST_PASS/FAIL <name>[: msg]` 及原版 `Test <n> failed/passed`；真实日志格式待 S0-TESTS 确认。
