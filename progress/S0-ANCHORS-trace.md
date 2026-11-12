# S0-ANCHORS Trace (规格条目号 → 文件:行号)

| 规格条目 | 实现文件与行号 | 说明 |
|---|---|---|
| PLAN §2.1 / §5.2 S0-ANCHORS (反编译源码准备) | `.ref/mc-neoforge/` & `.ref/jade/` | 解压 MC+NeoForge 26.3.0.102 合并源码及 FML/Bus/DFU/Brigadier/Mixin 依赖源码至 `.ref/mc-neoforge/`，解压 Jade 26.3.5 源码至 `.ref/jade/` |
| PLAN §2.2 / §5.2 S0-ANCHORS (API 真值锚点表) | `docs/API_ANCHORS.md:1-239` | 逐字核实并登记 229 个有效类锚点与 5 个 `NOT FOUND` 旧类映射，覆盖 FML/注册/配置/世界/方块/BE/Transfer/Attachment/Track A-D/GameTest/Commands/Jade |
| PLAN §5.2 S0-ANCHORS (26.3 GameTest 注册备忘) | `docs/API_ANCHORS.md:241-252` | 整理 26.3 纯代码 GameTest 注册链路（`Registries.TEST_FUNCTION` + `RegisterGameTestsEvent` + `FunctionGameTestInstance` + `removeBarriers()`） |
| PLAN §2.3 / §4.2 (禁用旧 API 正则补充) | `docs/API_BANNED_EXTRA.txt:1-10` | 补充 26.3 已移除/重命名旧 API 正则（`ResourceLocation`, `DirectionProperty`, `BlockEvent.BreakEvent`, `RenderHighlightEvent`, `IAttachmentSyncHandler`, `TestFunction`, `new ChunkPos(pos)` 等） |
