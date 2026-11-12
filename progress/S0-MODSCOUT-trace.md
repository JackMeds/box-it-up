# S0-MODSCOUT Trace 矩阵（规格条目 → 文件:行号）

| 规格条目号 | 规格要求 | 实现文件及行号 | 验证状态 |
|---|---|---|---|
| `docs/PLAN.md §2.1.4` | 原版黑名单方块清单（信标、潮涌核心、刷怪笼、试炼刷怪笼、钟、唱片机、幽匿感测体、幽匿尖啸体、校频幽匿感测体） | `src/main/resources/data/freezefactory/tags/block/seal_blacklist.json:4-12` | 已验证（原版标准 registry id） |
| `docs/PLAN.md §2.1.4` | Chunk Loaders 黑名单方块实查 ID（`required: false`） | `src/main/resources/data/freezefactory/tags/block/seal_blacklist.json:13-28`, `docs/COMPAT_MODS.md:80-84` | 已解包真实 jar 核实 |
| `docs/PLAN.md §2.1.4` | CC: Tweaked 计算机与海龟方块实查 ID（`required: false`） | `src/main/resources/data/freezefactory/tags/block/seal_blacklist.json:29-48`, `docs/COMPAT_MODS.md:85-90` | 已解包真实 jar 核实 |
| `docs/PLAN.md §2.1.4` | Additional Enchanted Miner 采石机/矿机方块实查 ID（`required: false`） | `src/main/resources/data/freezefactory/tags/block/seal_blacklist.json:49-64`, `docs/COMPAT_MODS.md:91-95` | 已解包真实 jar 核实 |
| `docs/PLAN.md §5.2` | S0-MODSCOUT 开工卡与交付声明 | `progress/S0-MODSCOUT.md:1-9` | 完成 |
| `docs/PLAN.md §8.1` | §8.1 可用模组版本、Modrinth ID、Maven 坐标、jar URL、渠道、测试方式实查 | `docs/COMPAT_MODS.md:9-29` | Modrinth API 全量核实 |
| `docs/PLAN.md §8.1` | 物流变体遴选（copper-hopper 零外部依赖 release 作为主选，其余列入备选） | `docs/COMPAT_MODS.md:23-25` | 完成对比遴选 |
| `docs/PLAN.md §8.1` | 必选前置依赖（required dependencies）实查与 Maven 坐标，防止 missing dependency 崩溃 | `docs/COMPAT_MODS.md:32-45` | Modrinth API 递归核实 |
| `docs/PLAN.md §8.2` | §8.2 模组复核记录（Modrinth/CurseForge 现状与判定口径） | `docs/COMPAT_MODS.md:49-64` | CurseForge/Modrinth 实查 |
