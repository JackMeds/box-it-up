# COMPAT-TESTS 规格追踪表 (Specification Trace)

| 规格条目号 | 规格要求摘要 | 实现文件与行号 (`file:line`) |
| --- | --- | --- |
| `PLAN §5.2` | 独立兼容测试源集与编译/启动任务 | `build.gradle:26-44, 65-75, 134-157` |
| `PLAN §8.2` | 28 活跃模组注册表映射、`FF_COMPAT_MOD` 严格过滤与 fail-closed `targetMissingFail`（`enhanced-quarries` 因 `MOD_SELF_CRASH` 按 `PLAN §8.3` 移出） | `src/compatTest/java/dev/jackmeds/freezefactory/compat/FFCompatGameTests.java:60-264` |
| `PLAN §8.2` | 通用动态注册表解析、Capability 读写、Frame 构筑与黑名单/越界断言助手 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTestSupport.java:42-286` |
| `PLAN §8.1 / §8.2` | 基线冒烟（Baseline Smoke）与抽样收敛验证 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatModGameTests.java:61-78, 770-854` |
| `PLAN §8.1` | `pipez`：外部管道 `BOUNDARY_LEAK` + P1 盒内隔离与提取冻结 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatModGameTests.java:79-171, 749-769` |
| `PLAN §8.1` | `copper-hopper`：外部铜漏斗 `BOUNDARY_LEAK` + P1 盒内隔离与冻结 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatModGameTests.java:172-265` |
| `PLAN §8.1` | `trash-cans`：外部销毁流与隔离验证 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatModGameTests.java:266-348` |
| `PLAN §8.1` | `powah`（升级）：外部能量线 `BOUNDARY_LEAK`、`ender_cell_starter` 黑名单、`reactor_starter` 世界坐标放置校验与 `furnator_starter` + `energizing_orb` + `energizing_rod_starter`（朝向 `WEST`）真实充能（40 gt 冻结暂停/解冻恢复） | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatModGameTests.java:349-474` |
| `PLAN §8.1` | `cc-tweaked`：ComputerCraft 计算机黑名单拦截 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatModGameTests.java:475-510` |
| `PLAN §8.1` | `chunk-loaders`：区块加载器黑名单拦截 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatModGameTests.java:511-548` |
| `PLAN §8.1` | `additional-enchanted-miner`：QuarryPlus 采石机黑名单拦截 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatModGameTests.java:549-585` |
| `PLAN §8.1` | `alternate-current`：Alternate Current 替代红石引擎 + 盒内漏斗熔炼流 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatModGameTests.java:586-748` |
| `PLAN §8.1` | `mekanism-core`：三类黑名单、外部线缆/物流管 `BOUNDARY_LEAK` 与 `energized_smelter`（`applyComponentsFromItemStack` + 右侧 `Direction.WEST` 出料）40 gt 冻结/解冻熔炼 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:32-126` |
| `PLAN §8.1` | `mekanism-generators`：裂变/聚变/涡轮世界坐标放置检查 + `heat_generator`（熔岩+煤燃料）向 `energized_smelter` 供电并 40 gt 冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:127-207` |
| `PLAN §8.1` | `enderio`：`powered_spawner` 黑名单、外部 `alloy_smelter` `BOUNDARY_LEAK`、`stirling_generator` 向 `alloy_smelter`（各装填 `basic_capacitor`）供电并冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:208-290` |
| `PLAN §8.1` | `ae2-core`：`spatial_anchor`/`spatial_io_port`/`quantum_ring` 黑名单、外部 `charger`/`inscriber` `BOUNDARY_LEAK`、`crystal_resonance_generator`（`FACING=UP`）+ `charger` 充能 `certus_quartz_crystal` 冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:291-374` |
| `PLAN §8.1` | `energizedpower`：外部 `copper_cable` `BOUNDARY_LEAK`、`coal_engine` + `copper_cable` + `crusher` FE 传输与粉碎冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:375-457` |
| `PLAN §8.1` | `moderndynamics`：外部 `item_pipe` `BOUNDARY_LEAK`、盒内 `item_pipe` 物品能力传输与隔离/冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:458-530` |
| `PLAN §8.1` | `rftoolspower`：`dimensionalcell` 黑名单、外部 `cell1` `BOUNDARY_LEAK`、`coalgenerator` + `rftoolsbase:machine_infuser` 供电储能冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:531-602` |
| `PLAN §8.1` | `rftoolsutility`：`matter_transmitter`/`spawner` 黑名单、外部 `crafter1` `BOUNDARY_LEAK`、盒内 `timer`/`crafter1` 冻结与解封 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:603-676` |
| `PLAN §8.1` | `rftoolsbuilder`：`builder`/`mover`/`space_chamber_controller` 黑名单拦截 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:677-694` |
| `PLAN §8.1` | `xnet`：外部 `connector` `BOUNDARY_LEAK`、延迟 5 tick 初始化后 `controller`+`connector`+`netcable` 隔离阻断与冻结/解封 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:695-766` |
| `PLAN §8.1` | `integratedtunnels`：外部 `coal_generator`/`mechanical_drying_basin` `BOUNDARY_LEAK`、`coal_generator`+`energy_battery` 发电冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatTechFactoryTests.java:767-846` |
| `PLAN §8.1` | `sophisticated-storage`：外部 `barrel` `BOUNDARY_LEAK`、盒内物品插入提取隔离与 `SamplingService` 计数快照 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatStorageLogisticsTests.java:37-115` |
| `PLAN §8.1` | `storagedrawers`：外部 `compacting_drawers_3` `BOUNDARY_LEAK`、9 `iron_ingot` 压缩为 `iron_block` 视图与隔离/抽样/冻结 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatStorageLogisticsTests.java:116-179` |
| `PLAN §8.1` | `toms-storage`：外部 `inventory_connector` `BOUNDARY_LEAK`、`inventory_connector`+`inventory_cable`+`basic_inventory_hopper`（`setFilter`）跨箱传输冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatStorageLogisticsTests.java:180-267` |
| `PLAN §8.1` | `easy-villagers`：外部 `iron_farm` `BOUNDARY_LEAK`、`iron_farm`+`farmer` 隔离检查与 `isTickerReplaced` 冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatStorageLogisticsTests.java:268-330` |
| `PLAN §8.1` | `easy-mob-farm`：外部 `iron_golem_farm` `BOUNDARY_LEAK`、隔离阻断外部漏斗抽取与 `isTickerReplaced` 冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatStorageLogisticsTests.java:331-392` |
| `PLAN §8.1` | `hoppergadgetry`：`grated_hopper` 与 `chute` 双类外部 `BOUNDARY_LEAK`、盒内 `grated_hopper`+`duct` 传输线与 `chute`/`duct`/`grated_hopper` 冻结/解冻 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatStorageLogisticsTests.java:393-482` |
| `PLAN §8.1` | `simple-copper-pipes`：`copper_pipe` 与 `copper_fitting` 外部 `BOUNDARY_LEAK`、盒内隔离与冻结/解封 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatStorageLogisticsTests.java:484-554` |
| `PLAN §8.1` | `tesseract`：`tesseract:tesseract` 黑名单拦截 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatStorageLogisticsTests.java:556-565` |
| `PLAN §8.1` | `entangled`：`entangled:block` 黑名单拦截 | `src/compatTest/java/dev/jackmeds/freezefactory/compat/CompatStorageLogisticsTests.java:567-576` |
| `PLAN §8.3` | `enhanced-quarries`：`MOD_SELF_CRASH` 移出自动化矩阵登记说明 | `docs/COMPAT_MODS.md:1-44` |
| `PLAN §8.1` | 28 活跃模组兼容矩阵、14 个前置依赖、源码构建普查与黑名单同步说明 | `docs/COMPAT_MODS.md:1-117` |
| `PLAN §10` | 人工终审清单更新（28 活跃模组无头覆盖说明与客户端视觉/压测检查） | `docs/HUMAN_CHECKLIST.md:1-166` |
| `AGENTS.md §1` | 登记新增 26.3 反编译源码锚点（追加写入） | `docs/API_ANCHORS.md:332-336` |
