# CR-1: 26.3 科技/核电/工厂/物流模组全量自动化兼容矩阵扩展（8 → 29 模组）

- **状态**: APPROVED (Coordinator, 2026-11-13)
- **依据**: 用户明确指示扩展第三方科技/核电/存储/物流模组覆盖面（含从 GitHub `26.3` 分支源码构建的 `Mekanism` / `MekanismGenerators`、`EnderIO`，以及 Modrinth 已上架的 `AE2`、`Energized Power`、`Modern Dynamics`、`RFTools` 全家桶、`XNet`、`Integrated Dynamics/Tunnels`、`Sophisticated Storage`、`Storage Drawers`、`Tom's Simple Storage`、`Easy Villagers`、`Easy Mob Farm`、`Hopper Gadgetry`、`Simple Copper Pipes`、`Tesseract`、`Entangled`、`Enhanced Quarries` 等），按 `PLAN.md` §9.4 走正式变更请求（CR）。

## 1. 问题与证据
1. **NeoForge 小版本对齐**：`mekanism/Mekanism` 官方 `26.3` 分支构建产物 `mekanism-core-26.3-10.8.0.homebaked.jar` 的 `META-INF/neoforge.mods.toml` 声明依赖 `neoforge [26.3.0.103,)`，需将 `gradle.properties` 中 `neo_version` 从 `26.3.0.102` 升至 `26.3.0.103`。
2. **兼容配置清单扩展**：`scripts/compat-mods.conf` 第 3 行注明“如需改动走 CR”。需将自动化测试目标从 8 个模组扩展为 **29 个模组**（共 43 个已校验 jar）。
3. **跨界无线/采掘/空间方块黑名单补齐**：新纳入模组包含采掘机、区块加载器与无线跨维传输方块（如 `mekanism:digital_miner`、`mekanism:dimensional_stabilizer`、`mekanism:quantum_entangloporter`、`tesseract:tesseract`、`entangled:block`、`rftoolsbuilder:builder`、`enhanced_quarries:*`、`ae2:spatial_anchor`、`powah:ender_cell_*`、`enderio:powered_spawner` 等，详见 `progress/MOD-APIS-V2.md` §1），需以 `"required": false` 补充至 `seal_blacklist.json` 防止跨盒作弊或破坏区块。
4. **`accept.sh` 冻结对比基准修正**：原 `scripts/accept.sh` 第 54–57 行在 `compat-tests-frozen` 存在时将 `src/compatTest/` 与 `stage0` 对比（而非与 `compat-tests-frozen` 对比），导致合流后 `FIX-*` 门禁无法在主分支直接运行；同时支持 `stage0-cr1` 作为 `PROTECTED_PATHS` 基准标签（`docs/PLAN.md`、`AGENTS.md`、`ff/api/`、`lang/`、`src/gametest/` 保持与 `stage0` 零差异）。

## 2. 变更范围
- `docs/cr/CR-1.md`（本文件）
- `gradle.properties`（`neo_version=26.3.0.103`）
- `scripts/compat-mods.conf`（29 模组清单）
- `scripts/accept.sh`、`scripts/scope-check.sh`（支持 `stage0-cr1` 基准与 `compat-tests-frozen` 独立对比）
- `src/main/resources/data/freezefactory/tags/block/seal_blacklist.json`（新增已核实的无线/采掘/空间方块可选黑名单项）
- 解冻 `src/compatTest/` 供独立 `COMPAT-TESTS` 会话编写 29 模组全量无头测试，验收通过后重新打 `compat-tests-frozen` 标签锁死。

## 3. CR-1 Addendum (`MOD_SELF_CRASH` 剔除与测试集 API 修正授权)
- `enhanced-quarries` 在不加载 FreezeFactory 的基线运行（`FF_COMPAT_NO_FF=1`）中同样触发 `ModLoadingCrashException: The registry is not registered yet`，按 `PLAN.md` §8.3 判定为 `MOD_SELF_CRASH` 并从 `scripts/compat-mods.conf` 激活运行矩阵中剔除（保留 `seal_blacklist.json` 条目与 `docs/COMPAT_MODS.md` 记录，有效运行矩阵为 **28 个模组**）。
- 授权独立测试会话修正 `src/compatTest/` 中新编写用例的 9 处模组 API / 相对坐标误用（严禁弱化 FreezeFactory 断言），并通过 `scripts/accept.sh COMPAT-TESTS` 重新锁死 `compat-tests-frozen`。
