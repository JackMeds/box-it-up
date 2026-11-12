# FreezeFactory 第三方模组兼容矩阵（26.3 NeoForge 实查）

> 核实日期：2026-11-12  
> 环境基准：Minecraft 26.3, NeoForge 26.3.0.102, Java 25  
> 数据来源：Modrinth API (`https://api.modrinth.com/v2/`)、CurseForge 实查  

---

## 1. 核心兼容矩阵模组（§8.1）

| 模组名 | Slug | 26.3 版本号 | Modrinth Version ID | Maven 坐标 | jar 直链 URL | 渠道 | 必选前置依赖及坐标 | 核实日期 | 测试方式 | 备注 |
|---|---|---|---|---|---|---|---|---|---|---|
| Jade | `jade` | `26.3.5+neoforge` | `dVB8U7Td` | `maven.modrinth:jade:dVB8U7Td` | [下载 jar](https://cdn.modrinth.com/data/nvQzSEkH/versions/dVB8U7Td/Jade-mc26.3-NeoForge-26.3.5.jar) | release | 无 | 2026-11-12 | MANUAL/AUTO | 封存诊断信息展示 |
| Pipez | `pipez` | `neoforge-1.2.33+26.3` | `KN2n3Uvm` | `maven.modrinth:pipez:KN2n3Uvm` | [下载 jar](https://cdn.modrinth.com/data/iRmWy6ga/versions/KN2n3Uvm/pipez-neoforge-1.2.33%2B26.3.jar) | beta | 无 | 2026-11-12 | AUTO | P1接代理口/P2跨界泄漏审计 |
| Sophisticated Storage | `sophisticated-storage` | `26.3-1.5.131.2227` | `jZ1BOhdq` | `maven.modrinth:sophisticated-storage:jZ1BOhdq` | [下载 jar](https://cdn.modrinth.com/data/hMlaZH8f/versions/jZ1BOhdq/sophisticatedstorage-26.3-1.5.131.2227.jar) | release | `sophisticated-core` (`maven.modrinth:sophisticated-core:JDugiNxA`) | 2026-11-12 | MANUAL | 盒内压缩升级 |
| Easy Villagers | `easy-villagers` | `neoforge-1.1.49+26.3` | `OrdSOsKe` | `maven.modrinth:easy-villagers:OrdSOsKe` | [下载 jar](https://cdn.modrinth.com/data/Kaov2qgi/versions/OrdSOsKe/easy-villagers-neoforge-1.1.49%2B26.3.jar) | release | 无 | 2026-11-12 | MANUAL | 盒内无输入产出型农夫方块 |
| Trash Cans | `trash-cans` | `1.1.2a-neoforge-mc26.3` | `yiqBCJrl` | `maven.modrinth:trash-cans:yiqBCJrl` | [下载 jar](https://cdn.modrinth.com/data/4QrnfueM/versions/yiqBCJrl/trashcans-1.1.2a-neoforge-mc26.3.jar) | release | `supermartijn642s-core-lib` (`vAR7QKK7`), `supermartijn642s-config-lib` (`FWhB6iGJ`) | 2026-11-12 | AUTO | 只进不出垃圾桶 |
| Powah | `powah` | `9.0.0-alpha-neoforge` | `1vM3AToD` | `maven.modrinth:powah:1vM3AToD` | [下载 jar](https://cdn.modrinth.com/data/KZO4S4DO/versions/1vM3AToD/Powah-9.0.0-alpha.jar) | alpha | `guideme` (`fDhc3PEw`), `cloth-config` (`GchRXPnb`) | 2026-11-12 | MANUAL/AUTO | 盒内自给自足/FE跨界泄漏 |
| Applied Energistics 2 | `ae2` | `26.3.1-alpha` | `PDPQ4WfW` | `maven.modrinth:ae2:PDPQ4WfW` | [下载 jar](https://cdn.modrinth.com/data/XxWD5pD3/versions/PDPQ4WfW/appliedenergistics2-26.3.1-alpha.jar) | alpha | `guideme` (`fDhc3PEw`) | 2026-11-12 | MANUAL | 小型ME网络探索性测试 |
| CC: Tweaked | `cc-tweaked` | `1.121.0` | `RcP8ANFt` | `maven.modrinth:cc-tweaked:RcP8ANFt` | [下载 jar](https://cdn.modrinth.com/data/gu7yAYhd/versions/RcP8ANFt/cc-tweaked-26.3-forge-1.121.0.jar) | beta | 无 | 2026-11-12 | AUTO | 黑名单拦截（计算机/海龟） |
| Chunk Loaders | `chunk-loaders` | `1.2.9-neoforge-mc26.3` | `55Xtc5xr` | `maven.modrinth:chunk-loaders:55Xtc5xr` | [下载 jar](https://cdn.modrinth.com/data/t1VgucWo/versions/55Xtc5xr/chunkloaders-1.2.9-neoforge-mc26.3.jar) | release | `supermartijn642s-core-lib` (`vAR7QKK7`), `supermartijn642s-config-lib` (`FWhB6iGJ`) | 2026-11-12 | AUTO | 黑名单拦截（区块加载器） |
| Additional Enchanted Miner | `additional-enchanted-miner` | `26.30.166` | `XKcYYKXY` | `maven.modrinth:additional-enchanted-miner:XKcYYKXY` | [下载 jar](https://cdn.modrinth.com/data/jhxX1zVW/versions/XKcYYKXY/AdditionalEnchantedMiner-26.3-neoforge-26.30.166.jar) | release | `scalable-cats-force` (`RrcS9php`) | 2026-11-12 | AUTO | 黑名单拦截（采石机） |
| Copper Hopper | `copper-hopper` | `0.25.2+26.3` | `lewhjbiV` | `maven.modrinth:copper-hopper:lewhjbiV` | [下载 jar](https://cdn.modrinth.com/data/mTI5Xg5F/versions/lewhjbiV/copperhopper-neoforge-0.25.2%2B26.3.jar) | release | 无 | 2026-11-12 | AUTO | **主选物流变体**（release 且零外部依赖） |
| Hopper Gadgetry | `hopper-gadgetry` | `26.3.0` | `6WykWzUv` | `maven.modrinth:hopper-gadgetry:6WykWzUv` | [下载 jar](https://cdn.modrinth.com/data/RCK4uOMN/versions/6WykWzUv/hoppergadgetry-v26.3.0-mc26.3.x%2Bneoforge.jar) | release | `puzzles-lib` (`w6NLSsOT`) | 2026-11-12 | AUTO | 备选物流变体 |
| Simple Copper Pipes | `simple-copper-pipes` | `2.2-mc26.3-neoforge` | `L7DCDHvX` | `maven.modrinth:simple-copper-pipes:L7DCDHvX` | [下载 jar](https://cdn.modrinth.com/data/9r4ZkgSN/versions/L7DCDHvX/SimpleCopperPipes-2.2-mc26.3-neoforge.jar) | release | `frozenlib` (`71t0WdKy`) | 2026-11-12 | AUTO | 备选物流变体 |
| Alternate Current | `alternate-current` | `neoforge-mc26.3-1.9.0` | `wmoZzY3I` | `maven.modrinth:alternate-current:wmoZzY3I` | [下载 jar](https://cdn.modrinth.com/data/r0v8vy1s/versions/wmoZzY3I/alternate_current-mc26.3-1.9.0.jar) | release | 无 | 2026-11-12 | AUTO | 红石性能优化模组共存 |
| Sodium | `sodium` | `mc26.3-0.9.3-beta.5-neoforge` | `CT6qQx01` | `maven.modrinth:sodium:CT6qQx01` | [下载 jar](https://cdn.modrinth.com/data/AANobbMI/versions/CT6qQx01/sodium-neoforge-0.9.3-beta.5%2Bmc26.3.jar) | beta | 无 | 2026-11-12 | 人工 | 客户端降级验证（只画幕布不穿透） |
| spark | `spark` | `1.10.187-neoforge` | `HwHxykP9` | `maven.modrinth:spark:HwHxykP9` | [下载 jar](https://cdn.modrinth.com/data/l6YH9Als/versions/HwHxykP9/spark-1.10.187-neoforge.jar) | release | 无 | 2026-11-12 | 人工 | 压测性能分析工具 |

---

## 2. 必选前置依赖库坐标表

在运行 `scripts/compat.sh` 启动对应模组前，必须保证下列必选前置已一并加载，避免 Missing Dependency 崩溃：

| 前置模组名 | Slug | 26.3 版本号 | Modrinth Version ID | Maven 坐标 | jar 直链 URL | 渠道 | 所属被依赖模组 | 核实日期 |
|---|---|---|---|---|---|---|---|---|
| SuperMartijn642's Core Lib | `supermartijn642s-core-lib` | `1.1.26d-neoforge-mc26.3` | `vAR7QKK7` | `maven.modrinth:supermartijn642s-core-lib:vAR7QKK7` | [下载 jar](https://cdn.modrinth.com/data/rOUBggPv/versions/vAR7QKK7/supermartijn642corelib-1.1.26d-neoforge-mc26.3.jar) | release | `chunk-loaders`, `trash-cans` | 2026-11-12 |
| SuperMartijn642's Config Lib | `supermartijn642s-config-lib` | `1.1.8-neoforge-mc26.3` | `FWhB6iGJ` | `maven.modrinth:supermartijn642s-config-lib:FWhB6iGJ` | [下载 jar](https://cdn.modrinth.com/data/LN9BxssP/versions/FWhB6iGJ/supermartijn642configlib-1.1.8-neoforge-mc26.3.jar) | release | `chunk-loaders`, `trash-cans` | 2026-11-12 |
| Sophisticated Core | `sophisticated-core` | `26.3-1.5.34.2472` | `JDugiNxA` | `maven.modrinth:sophisticated-core:JDugiNxA` | [下载 jar](https://cdn.modrinth.com/data/nmoqTijg/versions/JDugiNxA/sophisticatedcore-26.3-1.5.34.2472.jar) | release | `sophisticated-storage` | 2026-11-12 |
| Scalable Cat's Force | `scalable-cats-force` | `6.1.1-mc26.3-3.9.0-neoforge` | `RrcS9php` | `maven.modrinth:scalable-cats-force:RrcS9php` | [下载 jar](https://cdn.modrinth.com/data/zr0QMQMo/versions/RrcS9php/ScalableCatsForce-NeoForge-6.1.1-mc26.3-3.9.0-all.jar) | release | `additional-enchanted-miner` | 2026-11-12 |
| GuideME | `guideme` | `26.3.7-alpha` | `fDhc3PEw` | `maven.modrinth:guideme:fDhc3PEw` | [下载 jar](https://cdn.modrinth.com/data/Ck4E7v7R/versions/fDhc3PEw/guideme-26.3.7-alpha.jar) | alpha | `powah`, `ae2` | 2026-11-12 |
| Cloth Config API | `cloth-config` | `26.3.159+neoforge` | `GchRXPnb` | `maven.modrinth:cloth-config:GchRXPnb` | [下载 jar](https://cdn.modrinth.com/data/9s6osm5g/versions/GchRXPnb/cloth-config-neoforge-26.3.159.jar) | release | `powah` | 2026-11-12 |
| Puzzles Lib | `puzzles-lib` | `26.3.18` | `w6NLSsOT` | `maven.modrinth:puzzles-lib:w6NLSsOT` | [下载 jar](https://cdn.modrinth.com/data/QAGBst4M/versions/w6NLSsOT/puzzleslib-v26.3.18-mc26.3.x%2Bneoforge.jar) | release | `hopper-gadgetry` (备选) | 2026-11-12 |
| FrozenLib | `frozenlib` | `3.0.3-mc26.3-neoforge` | `71t0WdKy` | `maven.modrinth:frozenlib:71t0WdKy` | [下载 jar](https://cdn.modrinth.com/data/9KawNmQc/versions/71t0WdKy/FrozenLib-3.0.3-mc26.3-neoforge.jar) | release | `simple-copper-pipes` (备选) | 2026-11-12 |

---

## 3. §8.2 模组复核记录

| 模组名 | Modrinth 状态 | CurseForge 状态 | 判定 | 详情说明 |
|---|---|---|---|---|
| Iron Furnaces | 无 26.3 构建 | **有可用构建** | 可选追加 | CurseForge 上存在社区 NeoForge 26.3 移植版 `Iron Furnaces (Fabric & NeoForge)` by Astryxion (v1.0.0)，支持 NeoForge 26.3 |
| Mekanism | 无 26.3 构建 | **有实验构建** | 仅实验参考 | CurseForge 上有社区针对 26.3 NeoForge 的 Experimental/Alpha 构建，部分第三方集成关闭 |
| Create | 无 26.3 构建 | 无 26.3 正式/Beta 构建 | SKIP | 尚在移植，暂无可用 26.3 NeoForge 发行包 |
| Immersive Engineering | 无 26.3 构建 | 无 26.3 正式/Beta 构建 | SKIP | 暂无 26.3 NeoForge 发行包 |
| Modern Industrialization | 无 26.3 构建 | 无 26.3 正式/Beta 构建 | SKIP | 暂无 26.3 NeoForge 发行包 |
| Industrial Foregoing | 无 26.3 构建 | 无 26.3 正式/Beta 构建 | SKIP | 暂无 26.3 NeoForge 发行包 |
| Thermal Expansion / Foundation | 无 26.3 构建 | 无 26.3 正式/Beta 构建 | SKIP | 暂无 26.3 NeoForge 发行包 |
| Functional Storage | 无 26.3 构建 | 无 26.3 正式/Beta 构建 | SKIP | 暂无 26.3 NeoForge 发行包 |
| Refined Storage | 无 26.3 构建 | 无 26.3 正式/Beta 构建 | SKIP | 暂无 26.3 NeoForge 发行包 |
| Oritech | 无 26.3 构建 | 无 26.3 正式/Beta 构建 | SKIP | 暂无 26.3 NeoForge 发行包 |
| Actually Additions | 无 26.3 构建 | 无 26.3 正式/Beta 构建 | SKIP | 暂无 26.3 NeoForge 发行包 |

---

## 4. 黑名单方块 ID 真实提取核实结果（对应 `seal_blacklist.json`）

通过下载 26.3 NeoForge 对应 jar 包解包检查方块注册定义与 blockstates/data tags：
1. **原版条目**：
   - `minecraft:beacon`
   - `minecraft:conduit`
   - `minecraft:spawner`
   - `minecraft:trial_spawner`
   - `minecraft:bell`
   - `minecraft:jukebox`
   - `minecraft:sculk_sensor`
   - `minecraft:sculk_shrieker`
   - `minecraft:calibrated_sculk_sensor`
2. **Chunk Loaders (`chunkloaders`)**（来源：`chunkloaders-1.2.9-neoforge-mc26.3.jar` blockstates）：
   - `chunkloaders:single_chunk_loader`
   - `chunkloaders:basic_chunk_loader`
   - `chunkloaders:advanced_chunk_loader`
   - `chunkloaders:ultimate_chunk_loader`
3. **CC: Tweaked (`computercraft`)**（来源：`cc-tweaked-26.3-forge-1.121.0.jar` blockstates 及 `data/computercraft/tags/block/computer.json`、`turtle.json`）：
   - `computercraft:computer_normal`
   - `computercraft:computer_advanced`
   - `computercraft:computer_command`
   - `computercraft:turtle_normal`
   - `computercraft:turtle_advanced`
4. **Additional Enchanted Miner (`quarryplus`)**（来源：`AdditionalEnchantedMiner-26.3-neoforge-26.30.166.jar` blockstates 及 `mineable/pickaxe.json`）：
   - `quarryplus:quarry`
   - `quarryplus:adv_quarry`
   - `quarryplus:adv_pump`
   - `quarryplus:breakerplus`
