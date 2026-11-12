# Track B 规格追溯表（`progress/B-trace.md`）

| 规格条目 | 实现说明 | 文件:行号 |
|---|---|---|
| PLAN §2.5（服务注册） | `@EventBusSubscriber(modid = FreezeFactory.MODID)` 启动期自动注册 `SamplingService` 与 `BlackBoxExecutor.Factory` 到 `FFServices` | `src/main/java/dev/jackmeds/freezefactory/profiling/ProfilingBootstrap.java:13-35` |
| PLAN §2.5.1（代理口方块） | `FACING` 表示盒内面、放置朝向视线、服务端 ticker 绑定 `PortBlockEntity::serverTick` | `src/main/java/dev/jackmeds/freezefactory/profiling/PortBlock.java:26-73` |
| PLAN §2.5.1（9 格缓冲与分面视图） | 9 格 `ItemStacksResourceHandler`；`input_port` 外插内只读、`output_port` 内插记账外抽、`null` 面只读 | `src/main/java/dev/jackmeds/freezefactory/profiling/PortBlockEntity.java:42-74` |
| PLAN §2.5.1（账本访问与空满位） | `PortLedgerAccess` 账本读取/清零与 `wasBufferEmptyLastTick` / `wasBufferFullLastTick` 采样判定支持 | `src/main/java/dev/jackmeds/freezefactory/profiling/PortBlockEntity.java:94-113` |
| PLAN §2.5.1（采样期主动推料记账） | `PREWARM`/`SAMPLING` 阶段每 tick 在单根事务内向盒内面邻居推进最多 64 个物品并记账 `In[r]` | `src/main/java/dev/jackmeds/freezefactory/profiling/PortBlockEntity.java:117-165` |
| PLAN §2.5.1（持久化与移除掉落） | `ValueInput`/`ValueOutput` 存取缓冲区与账本；`preRemoveSideEffects` 掉落缓冲内全部物品 | `src/main/java/dev/jackmeds/freezefactory/profiling/PortBlockEntity.java:189-218` |
| PLAN §2.5.1（事务账本回滚） | 基于 `SnapshotJournal` 的 `Ledger` 与 `FaceView`（事务未 `commit` 时账本自动回滚，产出插入记 `Out[r]`） | `src/main/java/dev/jackmeds/freezefactory/profiling/PortBlockEntity.java:223-301` |
| PLAN §2.5.2（盒内快照 `takeSnapshot`） | 遍历受保护盒内成员 BE：实现原版 `Container` 直接读自身槽位（防大箱子重复计数），否则读 `Capabilities.Item.BLOCK`（`null` 面） | `src/main/java/dev/jackmeds/freezefactory/profiling/SamplingServiceImpl.java:33-74` |
| PLAN §2.5.3（守恒方程与防作弊） | 计算 `P[r] = Out[r] - In[r] + (S1[r] - S0[r])`；同 `Item` 不同组件变体一增一减判 `COMPONENT_DRIFT`；全 `P <= 0` 判 `NO_NET_OUTPUT` | `src/main/java/dev/jackmeds/freezefactory/profiling/SamplingServiceImpl.java:77-126`, `src/main/java/dev/jackmeds/freezefactory/profiling/SamplingServiceImpl.java:138-153` |
| PLAN §2.5.4（预热切采样） | `createSession` 创建会话；`PREWARM` 满 `prewarmTicks` 后重置双端口账本并拍初始快照 `S0` 进入 `SAMPLING` | `src/main/java/dev/jackmeds/freezefactory/profiling/SamplingServiceImpl.java:129-132`, `src/main/java/dev/jackmeds/freezefactory/profiling/SamplingSessionImpl.java:61-97` |
| PLAN §2.5.4（双窗收敛与熔断） | `windowTicks` 统计 stall 比例（`<= maxStallRatio`）、双有效窗口满足 `|c1 - c2| <= 1 + tolerance * max(c1,c2)` 且非零计数 `>= minCount` 时合并为 `2 * windowTicks` 配方；超 `maxSamplingTicks` 判 `STARVED` / `NOT_STEADY` | `src/main/java/dev/jackmeds/freezefactory/profiling/SamplingSessionImpl.java:99-168`, `src/main/java/dev/jackmeds/freezefactory/profiling/SamplingSessionImpl.java:186-211` |
| PLAN §2.5.5（累计目标黑盒执行器） | `tickPoll` 首轮 `dt = pollTicks`、后续 `dt = clamp(gameTime - lastGameTime, 0, pollTicks * backlogPolls)`；按 `floor(count * t / ticks)` 算 `dIn`/`dOut`，单 `Transaction.openRoot()` 原子扣插，不足自动回滚且 `accTicks` 不变 | `src/main/java/dev/jackmeds/freezefactory/profiling/BlackBoxExecutorImpl.java:45-131`, `src/main/java/dev/jackmeds/freezefactory/profiling/BlackBoxExecutorImpl.java:153-162` |
| PLAN §2.5.5（执行器状态持久化） | `saveState(ValueOutput)` 与 `loadState(ValueInput)` 完整保存恢复 `lastGameTime`、`accTicks`、`consumed`、`produced` | `src/main/java/dev/jackmeds/freezefactory/profiling/BlackBoxExecutorImpl.java:134-151` |
