# Task Card: COMPAT-TESTS-V2

- **Role**: compat-author-v2 (TEST-AUTHOR)
- **Status**: READY_FOR_ACCEPT_GATE
- **Budget**: 60m
- **Specification Items**:
  - `PLAN §5.2`: 独立测试源集 `src/compatTest/java/dev/jackmeds/freezefactory/compat/`
  - `PLAN §8.1`: 第三方模组兼容矩阵（扩展至 `scripts/compat-mods.conf` 全部 29 个 26.3 模组）
  - `PLAN §8.2`: 动态注册表解析（`BuiltInRegistries.BLOCK.getOptional` / `BuiltInRegistries.ITEM.getOptional`）、`FF_COMPAT_MOD` 严格过滤（fail-closed）与实体测试场景
  - `PLAN §8.3`: `scripts/compat.sh` 与 `compatGameTestServer` 无头兼容门禁对接
  - `PLAN §10`: 更新 `docs/HUMAN_CHECKLIST.md` 人工验收与视觉检查清单
  - `AGENTS.md §1`: 新增任何 `net.minecraft.*` / `net.neoforged.*` 导入前必须在 `.ref/mc-neoforge/` 查证并追加登记到 `docs/API_ANCHORS.md`
- **Allowed Paths**:
  - `src/compatTest/**`
  - `build.gradle` (only if needed)
  - `docs/COMPAT_MODS.md`
  - `docs/HUMAN_CHECKLIST.md`
  - `docs/API_ANCHORS.md` (append-only)
  - `progress/**`
- **Definition of Done (DoD)**:
  1. `FFCompatGameTests.java` 注册 `scripts/compat-mods.conf` 全部 29 个 slug 的 `CompatEntry`，且当 `targetMod` 非空且不为 `"all"` 时若 `registered == 0` 则注册 fail-closed 测试调用 `helper.fail("FF_FAULT: target compat mod not loaded or unregistered: " + targetMod)`。
  2. 在 `CompatModGameTests.java`、`CompatTechFactoryTests.java`、`CompatStorageLogisticsTests.java` 中为全部 29 个模组实现真实、无空壳的兼容测试（升级 `powah` 并新增 21 个模组测试）。
  3. 检查 `.ref/mc-neoforge/` 中新增使用的 `net.minecraft.*` / `net.neoforged.*` API 签名并追加至 `docs/API_ANCHORS.md`。
  4. 更新 `docs/COMPAT_MODS.md`、`docs/HUMAN_CHECKLIST.md`、`progress/COMPAT-TESTS-trace.md`。
  5. 通过本地编译与静态门禁（`compileCompatTestJava`、`anchor-verify.sh`、`api-guard.sh`、`stub-guard.sh`、`scope-check.sh COMPAT-TESTS`）以及唯一正式门禁 `scripts/accept.sh COMPAT-TESTS`（退出码 0）。
