# Track A trace — 规格条目 → 文件:行号
路径前缀：`src/main/java/dev/jackmeds/freezefactory/`（下称 `S=server/`，`M=mixin/common/`）

| 规格 | 实现 |
|---|---|
| 接线：registerQuery/registerControl | `S/FFServerInit.java:39`（静态初始化 + `:45` FMLCommonSetupEvent） |
| §2.1.1 区块列 ±15 搜未绑定端口，恰好 1+1，否则 PORTS_NOT_FOUND | `S/BoxValidation.java:37`–`:63`（未绑定判定 `isBoundByOther`） |
| §2.1.2 AABB + OUT_OF_BOUNDS → CROSS_CHUNK → PORTS_NOT_ON_SURFACE → OVERLAP | `S/BoxValidation.java:89`, `:93`, `:96`, `:105`, `:114` |
| §2.1.3 ENTITY_PRESENT（非玩家实体） | `S/BoxValidation.java:123` |
| §2.1.4 BLACKLISTED_BLOCK（`freezefactory:seal_blacklist`） | `S/BoxValidation.java:135` |
| §2.3 审计：外侧 Item/Fluid/Energy cap + 盒内有 BE | `S/BoundaryAudit.java:61` |
| §2.3 审计：外侧漏斗(含正下方吸取)/投掷器/发射器/合成器朝向盒内 | `S/BoundaryAudit.java:68` |
| §2.3 审计：外侧比较器读取盒内（含隔一实体方块） | `S/BoundaryAudit.java:82` |
| §2.3.1 getCapability：盒外访问者 / null 面 → null，盒内互访放行 | `M/BlockCapabilityMixin.java:25` → `S/IsolationGuard.java:83` |
| §2.3.2 原版 Container 路径（漏斗取放、投掷器、合成器）跨界阻断 | `M/HopperBlockEntityMixin.java:26` → `S/IsolationGuard.java:67` |
| §2.3.2 比较器读隔离盒返回 0 | `M/ComparatorBlockMixin.java:23` |
| §2.3.3 隔离开/关时表面+外圈 invalidateCapabilities | `S/SealControlImpl.java:73`（调用于 `:50` isolate、`:57` deisolate、`:104` unfreeze） |
| §2.3.4 玩家破坏/放置/右键 | `S/ProtectionEvents.java:29`, `:36`, `:43` |
| §2.3.4 活塞（影响盒内整体取消） | `S/ProtectionEvents.java:51` → `S/IsolationGuard.java:97` |
| §2.3.4 爆炸剔除盒内坐标 | `S/ProtectionEvents.java:76` |
| §2.3.4 流体流入 | `M/FlowingFluidMixin.java:24` |
| §2.3.4 火焰蔓延 | `M/FireBlockMixin.java:24`, `:33` |
| §2.4.1 rebind 到空操作 ticker（不报 removed，见类注释） | `S/FrozenTicker.java`, `S/FreezeEngine.java:114`, wrapper 访问 `M/RebindableTickingBlockEntityWrapperMixin.java` |
| §2.4.1 ticker 创建点检查冻结（区块重载/状态变更） | `M/LevelChunkMixin.java:38`；热路径只读区块字段 `S/FreezeEngine.java:42` |
| §2.4.1 解封调用原版 updateBlockEntityTicker | `S/FreezeEngine.java:138` → `M/LevelChunkInvoker.java` |
| §2.4.2 摘出盒内方块刻/流体刻存入 attachment | `S/FreezeEngine.java:172`，写入 `S/SealControlImpl.java:85` |
| §2.4.2 按剩余延迟重排（+F-A2 兜底：到期跳过顺延 1 tick） | `S/FreezeEngine.java:203`；`M/ServerLevelMixin.java:78`, `:88` |
| §2.4.3 随机刻跳过 | `M/ServerLevelMixin.java:37`, `:62`, `:70` |
| §2.4.5 解封顺序 ticker → 计划刻 → cap 失效 → 表面 updateNeighborsAt | `S/SealControlImpl.java:104`（`:119` / `:124` / `:131`） |
| §2.4.6 自愈：区块加载排队 reconcile，控制器缺失即解封+移除 | `S/FFServerInit.java:50`, `:62`；`S/SealControlImpl.java:151` |
| SealQuery（isIsolated/isFrozen/isTickerReplaced） | `S/SealQueryImpl.java`；白盒 `S/FreezeEngine.java:160` |

说明：§2.4.4 客户端 `animateTick` 抑制由 Track C §2.6.2（`ClientSealView.shouldSuppress`，client mixins）承担；Track A 的 freeze/unfreeze 与端无关，客户端调用时只做 rebind（`S/SealControlImpl.java:85`）。
