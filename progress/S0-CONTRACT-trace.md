# S0-CONTRACT trace（规格条目 → 文件:行号）
根 `ff/` = `src/main/java/dev/jackmeds/freezefactory/`

| 规格 | 实现 |
|---|---|
| §2.2 SealState 6 态 + isIsolated/isFrozen/isBlackBoxActive + Codec/StreamCodec | ff/api/SealState.java:24, :50 |
| §2.2 RejectReason 12 项 + lang key + Codec/StreamCodec | ff/api/RejectReason.java:14 |
| §2.2 RejectDiagnostic ≤8 坐标截断 + MapCodec/Codec/StreamCodec | ff/api/RejectDiagnostic.java:19, :54 |
| §2.4.2 计划刻快照 SavedScheduledTick | ff/api/SavedScheduledTick.java:23 |
| §2.5.4 Recipe（不可变、ticks>0、perMinute、累计目标） | ff/api/Recipe.java:18, :42 |
| §2.5.2/2.5.3 资源计数 codec（列表形式，非字符串 key） | ff/api/ResourceCounts.java:22 |
| §2.1 / D3 SealBox 几何（闭区间、表面/内部/控制口/受保护成员、AABB、chunkPos、不可变更新） | ff/api/SealBox.java:43, :111, :155, :165, :177, :192 |
| §2.8.1 ChunkSealData（查询/upsert/remove/overlap/boundPort） | ff/api/ChunkSealData.java:20, :80 |
| §2.8.1 attachment 统一读写（不建 attachment、不加载区块、写 EMPTY 不 remove） | ff/api/SealDataAccess.java:13 |
| §2.2/2.3/2.4 + §5.3 ticker_cold_path：SealQuery | ff/api/SealQuery.java:14 |
| §2.1/2.3/2.4 SealControl（validateAndCreateBox/validateBox/auditBoundary/isolate/deisolate/freeze/unfreeze/reconcileChunk）+ ValidationResult | ff/api/SealControl.java:21, :27, :78; ff/api/ValidationResult.java:12 |
| §2.5.1 PortLedgerAccess | ff/api/PortLedgerAccess.java:16 |
| §2.5.2–2.5.4 SamplingService / SamplingSession / SamplingStepResult / ConservationResult | ff/api/SamplingService.java:8; SamplingSession.java:11; SamplingStepResult.java:6; ConservationResult.java:14 |
| §2.5.5 BlackBoxExecutor + Factory | ff/api/BlackBoxExecutor.java:11, :31 |
| §2.7 ThroughputView | ff/api/ThroughputView.java:12 |
| §2.6.5 ClientSealView（并发缓存、shouldCullInterior/shouldSuppress、Listener） | ff/api/ClientSealView.java:24, :41, :121 |
| §2.5.7 FFConfig 8 项 + useTestDefaults/setOverride/clearOverrides | ff/api/FFConfig.java:12, :119 |
| §5.2 FFServices + 安全默认 SealQuery/ThroughputView | ff/api/FFServices.java:18, :23 |
| lang key 常量 | ff/api/FFLang.java:7 |
| §1.1 3 方块 + BlockItem + BE 类型 | ff/registry/FFRegistry.java:49-64 |
| §2.1.4 SEAL_BLACKLIST TagKey | ff/registry/FFRegistry.java:46 |
| §2.8.1-2 SEAL_CHUNK_DATA（MAP_CODEC 持久化 + 同步处理器刷新 ClientSealView） | ff/registry/FFRegistry.java:72, :105 |
| §2.5.1 Capabilities.Item.BLOCK 注册 | ff/registry/FFRegistry.java:92 |
| §2.5.1 PortBlock FACING = 视线方向 + ticker | ff/profiling/PortBlock.java:47, :68 |
| §2.5.1 PortBlockEntity 9 槽 + 面规则 + 事务化账本 + 推送 + 空/满标志 + 持久化/掉落 | ff/profiling/PortBlockEntity.java:64, :116, :131, :195, :202, :219, :245 |
| §2.2 激活 / §2.8.4 移除即解封（最小实现） | ff/core/ControllerBlock.java:28; ff/core/ControllerBlockEntity.java:55, :99, :118 |
| §4.5 smoke 钩子（TitleScreen 事件 + 通用检测：gui.overlay()==null && gui.screen()!=null，兼容 AccessibilityOnboardingScreen） | ff/client/ClientSmokeHook.java:44-66 |
| §2.5.7 配置注册（26.3 无 COMMON，用 LOCAL） | ff/FreezeFactory.java:16 |
| §3 两个 mixins json（空列表、required、defaultRequire=1、JAVA_25）+ mods.toml 挂载 | src/main/resources/freezefactory.{common,client}.mixins.json; META-INF/neoforge.mods.toml:14-18 |
| 资源：blockstates / models/block / items / lang(64 key, en/zh 对齐) | src/main/resources/assets/freezefactory/** |
| anchors 追加 17 行 | docs/API_ANCHORS.md（末尾“S0-CONTRACT 追加锚点”） |
