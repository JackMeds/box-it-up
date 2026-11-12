# Task S0-GATES: 工程门禁脚本体系 + 自测
- DoD: `scripts/selftest.sh` 退出码 0；`progress/S0-GATES-trace.md` 就绪；看板向 @coordinator 汇报。
- 允许路径: `scripts/`, `progress/S0-GATES.md`, `progress/S0-GATES-trace.md`（禁止 docs/PLAN.md、AGENTS.md、src/）。
- 规格: PLAN §3, §4.1–4.5, §5.2(S0-GATES), §7, §8.3, 附录 B。
- 包映射: `ff.` → `dev/jackmeds/freezefactory`。
- 预算: 60m。
- 脚本: anchor-verify, api-guard, stub-guard, scope-check, excerpt.py, smoke-client, accept, compat, status, selftest (+ lib.sh)。
- Status: Done (selftest 80/80).
