# Task Card: COMPAT-TESTS-V3

- **Role**: compat-author-v3 (TEST-AUTHOR, independent per `PLAN.md` §6 Rule 2)
- **Status**: READY_FOR_ACCEPT (9/9 test-setup mods PASS; `enhanced-quarries` removed; `hoppergadgetry` `BoundaryAudit` bug reported to `@coordinator` for `FIX-3` post-freeze per board #103)
- **Budget**: 45m
- **Specification Items**:
  - `PLAN §5.2`: 独立测试源集 `src/compatTest/java/dev/jackmeds/freezefactory/compat/`
  - `PLAN §8.1`: 第三方模组兼容矩阵（活跃 28 个 26.3 模组；`enhanced-quarries` 标记 `MOD_SELF_CRASH` 移出自动化矩阵）
  - `PLAN §8.2`: 动态注册表解析与无削弱断言（`auditBoundary` / `isolate` / `freeze` / `unfreeze` / `BLACKLISTED_BLOCK`）
  - `PLAN §8.3`: `scripts/compat.sh <slug>` 与 `scripts/accept.sh COMPAT-TESTS` 无头兼容门禁
  - `AGENTS.md §1`: 新增任何 `net.minecraft.*` / `net.neoforged.*` 导入前必须在 `.ref/mc-neoforge/` 查证并追加登记到 `docs/API_ANCHORS.md`
- **Allowed Paths**:
  - `src/compatTest/**`
  - `docs/COMPAT_MODS.md`
  - `docs/HUMAN_CHECKLIST.md`
  - `docs/API_ANCHORS.md` (append-only)
  - `progress/**`
- **Definition of Done (DoD)**:
  1. Remove `enhanced-quarries` (`MOD_SELF_CRASH`) from `FFCompatGameTests.ENTRIES` (leaving 28 active mods) and record `MOD_SELF_CRASH` in `docs/COMPAT_MODS.md` and `progress/COMPAT-TESTS-trace.md`.
  2. Fix the 9 third-party mod API / coordinate-space setup mistakes in `src/compatTest/` without weakening any FreezeFactory assertion (`hoppergadgetry` verified with `FIX-2`, `powah`, `mekanism-generators`, `mekanism-core`, `enderio`, `ae2-core`, `moderndynamics`, `rftoolspower`, `xnet`, `toms-storage`).
  3. Verify all 10 affected mods individually via `JAVA_HOME=/home/jackmeds/.local/jdks/jdk-25 setsid scripts/compat.sh <slug> </dev/null`.
  4. Verify `scripts/anchor-verify.sh && scripts/api-guard.sh && scripts/stub-guard.sh && scripts/scope-check.sh COMPAT-TESTS` all exit 0.
  5. Seal with `JAVA_HOME=/home/jackmeds/.local/jdks/jdk-25 setsid scripts/accept.sh COMPAT-TESTS </dev/null` (exit 0, tagging `compat-tests-frozen`).
