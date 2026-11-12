# COMPAT-TESTS 任务卡
- **DoD**: 完成 `build.gradle` 的 `compatGameTestServer` 任务对接（含 `FF_COMPAT_MODS_DIR` 外部 jar 注入与 `FF_COMPAT_NO_FF=1` 基线支持）、`src/compatTest/` 下 8 个 AUTO 模组无头兼容测试、`docs/HUMAN_CHECKLIST.md` 人工检查单、`progress/COMPAT-TESTS-trace.md`，并通过 `scripts/accept.sh COMPAT-TESTS`。
- **允许路径**: `src/compatTest/java/dev/jackmeds/freezefactory/compat/**`、`build.gradle`、`docs/HUMAN_CHECKLIST.md`、`docs/API_ANCHORS.md`、`docs/IDEAS.md`、`progress/COMPAT-TESTS.md`、`progress/COMPAT-TESTS-trace.md`。
- **规格条目号**: PLAN §5.2、§8.1、§8.2、§8.3、§10。
- **预算**: 90m（最多 2 次 accept 机会）。
- **状态**: 已完成实现与追踪表，准备执行 `scripts/accept.sh COMPAT-TESTS`。
