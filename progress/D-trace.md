# Track D 规格映射追踪表 (progress/D-trace.md)

| 规格条目号 | 说明 | 实现文件:行号 |
|---|---|---|
| PLAN §2.7 (入口与全局注册) | `@WailaPlugin` + `IWailaPlugin`，全局注册到 `Block.class` (`registerBlockDataProvider` 与 `registerBlockComponent`)，并在 `registerClient` 打印 `FF_JADE_PLUGIN_OK` | `src/main/java/dev/jackmeds/freezefactory/compat/jade/FFJadePlugin.java:35-51` |
| PLAN §2.7 (Provider UID 与配置对齐) | `getUid()` 返回 `freezefactory:seal_info`（对齐 `FFLang.JADE_CONFIG_SEAL_INFO` = `config.jade.plugin_freezefactory.seal_info`） | `src/main/java/dev/jackmeds/freezefactory/compat/jade/FFJadePlugin.java:38, 57-60, 80-83` |
| PLAN §2.7 (服务端数据提供者) | `SealServerDataProvider` (`IServerDataProvider<BlockAccessor>#appendServerData`) 从 `FFServices.throughput().inspect(level, pos)` 读取 `SealBox` 并编码至同步 NBT | `src/main/java/dev/jackmeds/freezefactory/compat/jade/FFJadePlugin.java:53-75` |
| PLAN §2.7 (客户端解析与过滤) | `SealClientComponentProvider#resolveBox` 从 `accessor.getServerData()` 或 `FFServices.throughput().inspect(level, pos)` / `ClientSealView.boxAt` 获取 `SealBox`；非盒内方块不追加任何行 | `src/main/java/dev/jackmeds/freezefactory/compat/jade/FFJadePlugin.java:77-116` |
| PLAN §2.7.1 (第 1 行：状态) | 显示采样百分比 (`JADE_STATUS_PREWARM` / `JADE_STATUS_SAMPLING`)、已接管 (`JADE_STATUS_SEALED`)、已拒绝原因与坐标 (`JADE_STATUS_REJECTED` + `POSITION`) 等状态 | `src/main/java/dev/jackmeds/freezefactory/compat/jade/FFJadePlugin.java:118-140` |
| PLAN §2.7.2 (第 2 行：吞吐) | 显示每分钟吞吐配方：`inputsPerMinute` → `outputsPerMinute` (`JADE_THROUGHPUT` / `JADE_THROUGHPUT_ENTRY` / `JADE_THROUGHPUT_SEPARATOR` / `JADE_THROUGHPUT_NONE`) | `src/main/java/dev/jackmeds/freezefactory/compat/jade/FFJadePlugin.java:142-177` |
| PLAN §2.7.3 (第 3 行：休眠) | 显示已休眠方块实体数 `sleepingBlockEntityCount()` (`JADE_SLEEPING`) | `src/main/java/dev/jackmeds/freezefactory/compat/jade/FFJadePlugin.java:154-156` |
