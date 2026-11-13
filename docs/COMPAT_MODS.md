# FreezeFactory 第三方模组兼容矩阵（26.3 NeoForge 实查 — 28 活跃模组 + 1 例 MOD_SELF_CRASH）

> 核实日期：2026-11-13  
> 环境基准：Minecraft 26.3, NeoForge 26.3.0.102, Java 25  
> 数据来源：Modrinth API v2、官方 GitHub 仓库源码编译（`BUILDER-GIT`）、`run/compat-jars/`（含前置依赖 jar）

---

## 1. 无头自动化兼容矩阵（`scripts/compat-mods.conf`，28 个活跃模组）

28 个活跃条目均已在 `src/compatTest/java/dev/jackmeds/freezefactory/compat/FFCompatGameTests.java` 注册 `CompatEntry`（严格匹配 `slug` / `modId` 且 fail-closed），并在 `run/compat-jars/` 中放置对应 `<slug>*.jar` 与前置依赖 jar；`enhanced-quarries` 因 `MOD_SELF_CRASH`（`FF_COMPAT_NO_FF=1` 基线即在 FML 阶段自崩溃）按 `PLAN §8.3` 移出 `scripts/compat-mods.conf` 与 `FFCompatGameTests.ENTRIES`（其黑名单方块 ID 仍保留在 `seal_blacklist.json` 中）。

| # | 模组名 | `slug` (`compat-mods.conf`) | `modId` | 26.3 版本 / Jar 文件 | 必选前置 `slug` | 测试方式 | 测试场景与核心断言 |
|---|---|---|---|---|---|---|---|
| 1 | Pipez | `pipez` | `pipez` | `1.2.33+26.3` (`pipez-neoforge-1.2.33+26.3.jar`) | 无 | AUTO | P2 跨界泄漏 `BOUNDARY_LEAK`；P1 盒内管道熔炼采样收敛 |
| 2 | Copper Hopper | `copper-hopper` | `copperhopper` | `0.25.2+26.3` (`copper-hopper-neoforge-0.25.2+26.3.jar`) | 无 | AUTO | P2 跨界 `BOUNDARY_LEAK`；P1 盒内铜漏斗过滤传输采样收敛 |
| 3 | Trash Cans | `trash-cans` | `trashcans` | `1.1.2a` (`trash-cans-1.1.2a-neoforge-mc26.3.jar`) | `supermartijn642s-core-lib`, `supermartijn642s-config-lib` | AUTO | 盒内垃圾桶采样完备性（`Converged` 或 `NO_NET_OUTPUT`） |
| 4 | Powah | `powah` | `powah` | `9.0.0-alpha` (`powah-9.0.0-alpha.jar`) | `guideme`, `cloth-config` | AUTO | 跨界线缆 `BOUNDARY_LEAK`；`ender_cell_starter` `BLACKLISTED_BLOCK`；`reactor_starter` 放置校验；`furnator_starter` + `energizing_orb` + `energizing_rod_starter` 充能 `iron_ingot`+`gold_ingot`→`steel_energized`（含 40 gt 冻结/解冻恢复） |
| 5 | CC: Tweaked | `cc-tweaked` | `computercraft` | `1.121.0` (`cc-tweaked-26.3-forge-1.121.0.jar`) | 无 | AUTO | `computercraft:computer_normal` → `BLACKLISTED_BLOCK` |
| 6 | Chunk Loaders | `chunk-loaders` | `chunkloaders` | `1.2.9` (`chunk-loaders-1.2.9-neoforge-mc26.3.jar`) | `supermartijn642s-core-lib`, `supermartijn642s-config-lib` | AUTO | `chunkloaders:basic_chunk_loader` → `BLACKLISTED_BLOCK` |
| 7 | Additional Enchanted Miner | `additional-enchanted-miner` | `quarryplus` | `26.30.166` (`additional-enchanted-miner-26.3-neoforge-26.30.166.jar`) | `scalable-cats-force` | AUTO | `quarryplus:quarry` → `BLACKLISTED_BLOCK` |
| 8 | Alternate Current | `alternate-current` | `alternate_current` | `1.9.0` (`alternate-current-mc26.3-1.9.0.jar`) | 无 | AUTO | 红石性能优化共存 + 盒内红石/中继器/熔炉 40 gt 冻结与 20 gt 恢复 |
| 9 | Mekanism | `mekanism-core` | `mekanism` | `10.8.0` (`mekanism-core-26.3-10.8.0.homebaked.jar`) | 无 | AUTO | `digital_miner` / `dimensional_stabilizer` / `quantum_entangloporter` → `BLACKLISTED_BLOCK`；外部 `basic_universal_cable` / `basic_logistical_transporter` → `BOUNDARY_LEAK`；盒内 `energized_smelter`（`applyComponentsFromItemStack` 填充 `SIDE_CONFIG`）通电烧炼 `iron_ore`，40 gt 冻结停滞与解冻产出 `iron_ingot` |
| 10 | Mekanism Generators | `mekanism-generators` | `mekanismgenerators` | `10.8.0` (`mekanism-generators-26.3-10.8.0.homebaked.jar`) | `mekanism-core` | AUTO | 核电/涡轮方块（`fission_reactor_casing`/`port`, `fusion_reactor_controller`, `turbine_valve`）注册放置；盒内 `heat_generator`（熔岩增效）向 `energized_smelter` 供电、40 gt 冻结停滞与解冻恢复 |
| 11 | Ender IO | `enderio` | `enderio` | `1.0.0.0-26.3+ff2e8db6bc` (`enderio-1.0.0.0-26.3+ff2e8db6bc.jar`) | 无 | AUTO | `powered_spawner` → `BLACKLISTED_BLOCK`；外部 `alloy_smelter` → `BOUNDARY_LEAK`；盒内 `stirling_generator`（装填 `basic_capacitor` + 煤炭）向 `alloy_smelter` 供电、40 gt 冻结停滞与解冻恢复 |
| 12 | Applied Energistics 2 | `ae2-core` | `ae2` | `26.3.1-alpha` (`ae2-core-26.3.1-alpha.jar`) | `guideme` | AUTO | `spatial_anchor` / `spatial_io_port` / `quantum_ring` → `BLACKLISTED_BLOCK`；外部 `charger` / `inscriber` → `BOUNDARY_LEAK`；盒内 `charger` + `crystal_resonance_generator` 充能 `certus_quartz_crystal`→`charged_certus_quartz_crystal`（含 40 gt 冻结检验与解冻完成） |
| 13 | Energized Power | `energizedpower` | `energizedpower` | `3.0.7+26.3.x` (`energizedpower-3.0.7+26.3.x-neoforge.jar`) | 无 | AUTO | 外部 `copper_cable` → `BOUNDARY_LEAK`；盒内 `coal_engine` + `copper_cable` + `crusher` 粉碎 `deepslate`→`cobbled_deepslate`（含 40 gt 冻结停滞与解冻产出） |
| 14 | Modern Dynamics | `moderndynamics` | `moderndynamics` | `26.3.1` (`moderndynamics-26.3.1.jar`) | 无 | AUTO | 外部 `item_pipe` → `BOUNDARY_LEAK`；盒内 `item_pipe` 物品管道传输、`isolate` 阻断外部能力与解冻恢复 |
| 15 | RFTools Power | `rftoolspower` | `rftoolspower` | `26.3-10.0.2` (`rftoolspower-26.3-10.0.2.jar`) | `mcjtylib`, `rftoolsbase` | AUTO | `dimensionalcell` → `BLACKLISTED_BLOCK`；外部 `cell1` → `BOUNDARY_LEAK`；盒内 `coalgenerator` + `rftoolsbase:machine_infuser` 发电储能、40 gt 冻结与解冻恢复 |
| 16 | RFTools Utility | `rftoolsutility` | `rftoolsutility` | `26.3-10.0.0` (`rftoolsutility-26.3-10.0.0.jar`) | `mcjtylib`, `rftoolsbase` | AUTO | `matter_transmitter` / `spawner` → `BLACKLISTED_BLOCK`；外部 `crafter1` → `BOUNDARY_LEAK`；盒内 `timer` + `crafter1` 40 gt 冻结停跳与解冻恢复 |
| 17 | RFTools Builder | `rftoolsbuilder` | `rftoolsbuilder` | `26.3-10.0.0` (`rftoolsbuilder-26.3-10.0.0.jar`) | `mcjtylib`, `rftoolsbase` | AUTO | `builder` / `mover` / `space_chamber_controller` → `BLACKLISTED_BLOCK` |
| 18 | XNet | `xnet` | `xnet` | `26.3-10.0.1` (`xnet-26.3-10.0.1.jar`) | `mcjtylib`, `rftoolsbase` | AUTO | 外部 `connector` → `BOUNDARY_LEAK`；盒内 `controller` + `connector` + `netcable` 隔离阻断外部 FE 能力、40 gt 冻结与解冻恢复 |
| 19 | Integrated Tunnels | `integratedtunnels` | `integratedtunnels` | `1.9.6-832` (`integratedtunnels-26.3-neoforge-1.9.6-832.jar`) | `cyclopscore`, `commoncapabilities`, `integrateddynamics` | AUTO | 外部 `integrateddynamics:coal_generator` / `mechanical_drying_basin` → `BOUNDARY_LEAK`；盒内 `coal_generator` + `energy_battery` 发电、40 gt 冻结与解冻恢复 |
| 20 | Sophisticated Storage | `sophisticated-storage` | `sophisticatedstorage` | `26.3-1.5.131.2227` (`sophisticated-storage-26.3-1.5.131.2227.jar`) | `sophisticated-core` | AUTO | 外部 `barrel` → `BOUNDARY_LEAK`；盒内 `barrel` 存取、`isolate` 阻断外部访问而允许内部漏斗传输、`SamplingService` 快照计数校验 |
| 21 | Storage Drawers | `storagedrawers` | `storagedrawers` | `26.3.0.2` (`storagedrawers-neoforge-26.3.0.2.jar`) | 无 | AUTO | 外部 `compacting_drawers_3` → `BOUNDARY_LEAK`；盒内 `compacting_drawers_3` 9 铁锭↔1 铁块压缩视图、`isolate` 隔离、`SamplingService` 快照与冻结解冻 |
| 22 | Tom's Storage | `toms-storage` | `toms_storage` | `26.3-2.12.3` (`toms-storage-26.3-2.12.3.jar`) | 无 | AUTO | 外部 `inventory_connector` → `BOUNDARY_LEAK`；盒内 `chest` + `inventory_connector` + `inventory_cable` + `basic_inventory_hopper`（设置过滤）+ `chest` 物品搬运、40 gt 冻结停滞与解冻恢复 |
| 23 | Easy Villagers | `easy-villagers` | `easy_villagers` | `1.1.49+26.3` (`easy-villagers-neoforge-1.1.49+26.3.jar`) | 无 | AUTO | 外部 `iron_farm` → `BOUNDARY_LEAK`；盒内 `iron_farm` + `farmer` 隔离能力检查、`freeze` Ticker 替换（`isTickerReplaced`）与解冻恢复 |
| 24 | Easy Mob Farm | `easy-mob-farm` | `easy_mob_farm` | `26.3-11.1.0` (`easy-mob-farm-neoforge-26.3-11.1.0.jar`) | 无 | AUTO | 外部 `iron_golem_farm` → `BOUNDARY_LEAK`；`isolate` 阻断盒外原版漏斗抽取盒内 `iron_golem_farm`、40 gt 冻结 Ticker 替换与解冻 |
| 25 | Hopper Gadgetry | `hoppergadgetry` | `hoppergadgetry` | `26.3.1` (`hoppergadgetry-v26.3.1-mc26.3.x+neoforge.jar`) | `puzzleslib` | AUTO | 外部 `grated_hopper` 与 `chute` 指向表面熔炉 → `BOUNDARY_LEAK`；盒内 `chest → chute → grated_hopper → chest` 合规物流、40 gt 冻结与解冻恢复 |
| 26 | Simple Copper Pipes | `simple-copper-pipes` | `simple_copper_pipes` | `2.2` (`simple-copper-pipes-2.2-mc26.3-neoforge.jar`) | `frozenlib` | AUTO | 外部 `copper_pipe` 与 `copper_fitting` 接触表面熔炉 → `BOUNDARY_LEAK`；`isolate` 阻断外部漏斗抽取盒内 `copper_pipe`、40 gt 冻结 Ticker 替换与解冻 |
| 27 | Tesseract | `tesseract` | `tesseract` | `1.0.40` (`tesseract-1.0.40-neoforge-mc26.3.jar`) | `supermartijn642s-core-lib`, `supermartijn642s-config-lib` | AUTO | `tesseract:tesseract` → `validateAndCreateBox` 拦截（`BLACKLISTED_BLOCK`） |
| 28 | Entangled | `entangled` | `entangled` | `1.3.21a` (`entangled-1.3.21a-neoforge-mc26.3.jar`) | `supermartijn642s-core-lib`, `supermartijn642s-config-lib` | AUTO | `entangled:block` → `validateAndCreateBox` 拦截（`BLACKLISTED_BLOCK`） |
| 28 | Entangled | `entangled` | `entangled` | `1.3.21a` (`entangled-1.3.21a-neoforge-mc26.3.jar`) | `supermartijn642s-core-lib`, `supermartijn642s-config-lib` | AUTO | `entangled:block` → `validateAndCreateBox` 拦截（`BLACKLISTED_BLOCK`） |
| 29 *(EXCLUDED)* | Enhanced Quarries | `enhanced-quarries` | `enhanced_quarries` | `1.7.4` (`enhanced-quarries-neoforge-1.7.4.jar`) | `mcpitanlib` | **`MOD_SELF_CRASH`** | 按 `PLAN §8.3` 移出自动化矩阵：`FF_COMPAT_NO_FF=1` 基线即在 FML 启动阶段崩溃（方块仍保留于 `seal_blacklist.json`） |

> **人工客户端/性能专属模组**（非无头 Server 矩阵）：`jade`（`26.3.5+neoforge`，封存诊断展示）、`sodium`（`mc26.3-0.9.3-beta.5-neoforge`，客户端幕墙降级验证）、`spark`（`1.10.187-neoforge`，MSPT 压测分析）。

---

## 2. 必选前置依赖库清单（`run/compat-jars/` 共 14 个前置 jar）

| 前置 `slug` | `modId` | 26.3 版本 / Jar 文件 | 所属被依赖模组 |
|---|---|---|---|
| `supermartijn642s-core-lib` | `supermartijn642corelib` | `1.1.26d` (`supermartijn642s-core-lib-1.1.26d-neoforge-mc26.3.jar`) | `trash-cans`, `chunk-loaders`, `tesseract`, `entangled` |
| `supermartijn642s-config-lib` | `supermartijn642configlib` | `1.1.8` (`supermartijn642s-config-lib-1.1.8-neoforge-mc26.3.jar`) | `trash-cans`, `chunk-loaders`, `tesseract`, `entangled` |
| `sophisticated-core` | `sophisticatedcore` | `26.3-1.5.34.2472` (`sophisticated-core-26.3-1.5.34.2472.jar`) | `sophisticated-storage` |
| `scalable-cats-force` | *(language provider)* | `6.1.1-mc26.3-3.9.0` (`scalable-cats-force-NeoForge-6.1.1-mc26.3-3.9.0-all.jar`) | `additional-enchanted-miner` |
| `guideme` | `guideme` | `26.3.7-alpha` (`guideme-26.3.7-alpha.jar`) | `powah`, `ae2-core` |
| `cloth-config` | `cloth_config` | `26.3.159` (`cloth-config-neoforge-26.3.159.jar`) | `powah` |
| `mcjtylib` | `mcjtylib` | `26.3-11.0.5` (`mcjtylib-26.3-11.0.5.jar`) | `rftoolspower`, `rftoolsutility`, `rftoolsbuilder`, `xnet` |
| `rftoolsbase` | `rftoolsbase` | `26.3-9.0.2` (`rftoolsbase-26.3-9.0.2.jar`) | `rftoolspower`, `rftoolsutility`, `rftoolsbuilder`, `xnet` |
| `cyclopscore` | `cyclopscore` | `26.3-1.30.0-1196` (`cyclopscore-26.3-neoforge-1.30.0-1196.jar`) | `integratedtunnels` |
| `commoncapabilities` | `commoncapabilities` | `26.3-2.11.8-402` (`commoncapabilities-26.3-neoforge-2.11.8-402.jar`) | `integratedtunnels` |
| `integrateddynamics` | `integrateddynamics` | `26.3-1.33.4-2445` (`integrateddynamics-26.3-neoforge-1.33.4-2445.jar`) | `integratedtunnels` |
| `puzzleslib` | `puzzleslib` | `v26.3.18` (`puzzleslib-v26.3.18-mc26.3.x+neoforge.jar`) | `hoppergadgetry` |
| `frozenlib` | `frozenlib` | `3.0.3` (`frozenlib-3.0.3-mc26.3-neoforge.jar`) | `simple-copper-pipes` |
| `mcpitanlib` | `mcpitanlib` | `4.0.9` (`mcpitanlib-4.0.9-26.3-neoforge.jar`) | `enhanced-quarries` |

*(另注：`hub-staging/` 中还备存了 `colossalchests`、`dimstorage`、`fluidtank`、`beyonddimensions`、`cookingforblockheads`、`farmingforblockheads`、`easy-piglins`、`darkutils`、`solargeneration`、`wirelesschargers`、`itemcollectors`、`integratedterminals`、`integratedcrafting`、`ae2wtlib` 等已验 26.3 jar；`git-built/` 中另有 `MekanismAdditions`、`MekanismTools`、`ldlib2` 等源码构建产物。)*

---

## 3. GitHub 源码调研与本地构建证据表（`BUILDER-GIT` & `SCOUT-HUB`）

以下总结 `BUILDER-GIT` 对主要科技/工业/核电/存储模组官方 GitHub 仓库的 26.3 分支检查与本地 JDK 25 构建结果：

| 模组 / 系列 | GitHub 仓库 | 检查到的最新分支 / PR | 目标 MC / NeoForge | 状态 | 说明 |
|---|---|---|---|---|---|
| **Mekanism** (+ Generators / Additions / Tools) | `https://github.com/mekanism/Mekanism` | `26.3` | `26.3` / `26.3.0.103` | **`BUILT_OK`** | 本地 `./gradlew build -x test` 编译出 Core/Generators/Additions/Tools 10.8.0（注意 `neoforge [26.3.0.103,)` 范围声明） |
| **Ender IO** | `https://github.com/Team-EnderIO/EnderIO` | `26.3` | `26.3` / `26.3.0.101` | **`BUILT_OK`** | 本地构建单体 `enderio-1.0.0.0-26.3+ff2e8db6bc.jar`（内嵌 `endercore` 与 `enderio_modded_conduits`） |
| **McJtyMods** (`McJtyLib`, `RFToolsBase`, `RFToolsPower`, `RFToolsUtility`, `XNet`) | `https://github.com/McJtyMods/*` | `26.3_neo` | `26.3` / `26.3.0.83` | **`BUILT_OK`** | 5 个仓库均通过 `./gradlew assemble` 构建成功（Modrinth 亦已发布 26.3 jar，包括 `RFToolsBuilder`） |
| **LDLib2** (+ Compose) | `https://github.com/Low-Drag-MC/LDLib2` | `26.3` | `26.3` / `26.3.0.16-beta` | **`BUILT_OK`** | 构建 `ldlib2-neoforge` & `ldlib2-compose` 成功 |
| **CyclopsMC** (`CyclopsCore`, `CommonCapabilities`, `IntegratedDynamics`, `IntegratedTunnels`) | `https://github.com/CyclopsMC/*` | `master-26` | `26.3` / `26.3.0.7-beta` | `BUILD_FAILED`（官方包可用） | 源码构建依赖需 GitHub Packages 鉴权，但 Modrinth 已直接发布正式 26.3 jar（已收入矩阵） |
| **Modern Industrialization** | `https://github.com/AztechMC/Modern-Industrialization` | `port/26.1`, PR `#1290` (`port/26.2`) | `26.1.2` / `26.2` | `NO_26.3_BRANCH` | 尚无 26.3 分支或 PR |
| **Refined Storage 2** | `https://github.com/refinedmods/refinedstorage2` | `develop` | `26.1.2` max | `NO_26.3_BRANCH` | 无 26.3 分支/标签/PR |
| **Oritech** | `https://github.com/Rearth/Oritech` | `26.1` | `26.1.2` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **Industrial Foregoing** / **Titanium** | `https://github.com/InnovativeOnlineIndustries/*` | `1.21` / `26.1.2` | `1.21` / `26.1.2` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **Functional Storage** | `https://github.com/Buuz135/FunctionalStorage` | `26.1.2` | `26.1.2` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **Create** | `https://github.com/Creators-of-Create/Create` | `mc1.21.1/dev` | `1.21.1` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **Immersive Engineering** | `https://github.com/BluSunrize/ImmersiveEngineering` | `1.21.1` | `1.21.1` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **GregTech Modern** | `https://github.com/GregTechCEu/GregTech-Modern` | `26.1` | `26.1` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **Extreme Reactors 2** / **ZeroCore 2** | `https://github.com/ZeroNoRyouki/ExtremeReactors2` | `1.21.3` | `1.21.3` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **PneumaticCraft: Repressurized** | `https://github.com/TeamPneumatic/pnc-repressurized` | `26.1.2`, PR `#1538` | `26.1.2` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **Modular Routers** | `https://github.com/desht/ModularRouters` | `MC26.2-master` | `26.2` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **Just Dire Things** / **LaserIO** | `https://github.com/Direwolf20-MC/*` | `main` / `26.1` | `26.1.2` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **Mystical Agriculture** / **Cucumber** | `https://github.com/BlakeBr0/*` | `26.1` | `26.1.2` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |
| **Iron Furnaces** / **Flux Networks** / **NuclearCraft: Neoteric** / **Bigger Reactors** | `Qelifern/IronFurnacesNeoForge` 等 | `1.21.1` / `1.20.4` | `<= 1.21.1` | `NO_26.3_BRANCH` | 无 26.3 分支/PR |

---

## 4. `seal_blacklist.json` 黑名单方块 ID 核实表

所有第三方黑名单条目均通过解包 26.3 jar 的 `assets/<modid>/blockstates/*.json` 逐一核实（均在 `src/main/resources/data/freezefactory/tags/block/seal_blacklist.json` 中以 `required: false` 登记）：

1. **原版**：`minecraft:beacon`, `conduit`, `spawner`, `trial_spawner`, `bell`, `jukebox`, `sculk_sensor`, `sculk_shrieker`, `calibrated_sculk_sensor`
2. **`chunkloaders`**：`single_chunk_loader`, `basic_chunk_loader`, `advanced_chunk_loader`, `ultimate_chunk_loader`
3. **`computercraft`**：`computer_normal`, `computer_advanced`, `computer_command`, `turtle_normal`, `turtle_advanced`
4. **`quarryplus`**：`quarry`, `adv_quarry`, `adv_pump`, `breakerplus`
5. **`mekanism`**：`digital_miner`, `dimensional_stabilizer`, `quantum_entangloporter`, `teleporter`
6. **`rftoolsbuilder`**：`builder`, `mover`, `mover_controller`, `space_chamber_controller`
7. **`rftoolsutility`**：`matter_transmitter`, `matter_receiver`, `spawner`
8. **`rftoolspower`**：`dimensionalcell`, `dimensionalcell_simple`, `dimensionalcell_advanced`, `dimensionalcell_creative`
9. **`enhanced_quarries`**：`normal_quarry`, `enhanced_quarry`, `optimum_quarry`, `enhanced_optimum_quarry`, `fluid_quarry`, `fluid_optimum_quarry`, `normal_pump`, `enhanced_pump`, `normal_filler`, `enhanced_filler`, `normal_builder`
10. **`tesseract`**：`tesseract`
11. **`entangled`**：`block`
12. **`ae2`**：`spatial_io_port`, `spatial_pylon`, `spatial_anchor`, `quantum_ring`, `quantum_link`
13. **`powah`**：`ender_cell_starter`..`nitro`, `ender_gate_starter`..`nitro`
14. **`enderio`**：`powered_spawner`, `vacuum_chest`, `xp_vacuum`, `farming_station`
