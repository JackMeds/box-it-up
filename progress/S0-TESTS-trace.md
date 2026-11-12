# S0-TESTS Trace (规格条目号 → 文件:行号)

| 规格条目号 / 测试项 | 说明 | 文件:行号 |
|---|---|---|
| PLAN §5.2(S0-TESTS) / API_ANCHORS 26.3 GameTest | `@EventBusSubscriber` + `RegisterEvent(TEST_FUNCTION)` + `RegisterGameTestsEvent` (`empty`, `padding=12`, `skyAccess=true`) | `src/gametest/java/dev/jackmeds/freezefactory/test/FFGameTests.java:33-132` |
| PLAN §2.5.7 / 屏障清除与测试快速参数 | 每个测试首行 `removeBarriers()` + `FFConfig.useTestDefaults()` | `src/gametest/java/dev/jackmeds/freezefactory/test/FFGameTests.java:136-137`, `src/gametest/java/dev/jackmeds/freezefactory/test/SingleChunkArena.java:58-60` |
| PLAN §4.4 / §5.2 轨道过滤与统计日志 | `ff.test.filter` / `FF_TEST_FILTER` (`server`=7, `profiling`=4, `all`=15, `compat`=0) + `GAMETEST_PASS` / `GAMETEST_FAIL` | `src/gametest/java/dev/jackmeds/freezefactory/test/FFGameTests.java:44-53`, `src/gametest/java/dev/jackmeds/freezefactory/test/FFGameTests.java:92-102`, `src/gametest/java/dev/jackmeds/freezefactory/test/FFGameTests.java:148-180` |
| PLAN §5.3 单区块场地分配 (`SingleChunkArena`) | 在膨胀测试场地内定位完全落在单一 `ChunkPos` 且留 ≥1 格同区块余量的 `10×8×10` 子区域 | `src/gametest/java/dev/jackmeds/freezefactory/test/SingleChunkArena.java:58-131` |
| PLAN §2.4.1, §2.4.3, §5.3 #1 `server_furnace_frozen` | 熔炉+漏斗燃烧中冻结 60 gt 快照与物品数不变，解冻后 20 gt 内烧炼进度恢复变化 | `src/gametest/java/dev/jackmeds/freezefactory/test/ServerGameTests.java:52-122` |
| PLAN §2.4.1, D3, §5.3 #2 `server_ticker_cold_path` | `SealQuery.isFrozen` / `isTickerReplaced` 白盒校验 + D3 控制器与代理口永不冻结 + 解冻恢复 | `src/gametest/java/dev/jackmeds/freezefactory/test/ServerGameTests.java:125-171` |
| PLAN §2.4.2, §5.3 #3 `server_scheduled_ticks_preserved` | 待流动水源计划刻冻结 40 gt 期间不扩散，解冻后 20 gt 内恢复流动 | `src/gametest/java/dev/jackmeds/freezefactory/test/ServerGameTests.java:174-227` |
| PLAN §2.3.2, §2.3.3, §5.3 #4 `server_isolation_blocks_external` | 开启 `isolate` 后盒外能力失效且盒外漏斗 40 gt 零漏入，盒内漏斗→箱子照常转移 | `src/gametest/java/dev/jackmeds/freezefactory/test/ServerGameTests.java:230-295` |
| PLAN §2.3.4, §5.3 #5 `server_protection` | 盒外活塞推盒内方块被拦截 + 盒边引爆 `PrimedTnt` 盒外见证玻璃碎裂而盒内方块完好 | `src/gametest/java/dev/jackmeds/freezefactory/test/ServerGameTests.java:298-365` |
| PLAN §2.3.1, §5.3 #6 `server_audit_leak` | 盒外漏斗直指盒内表面熔炉触发 `RejectReason.BOUNDARY_LEAK` 且 `positions` 含熔炉坐标 | `src/gametest/java/dev/jackmeds/freezefactory/test/ServerGameTests.java:368-399` |
| PLAN §2.1.1~§2.1.4, §5.3 #7 `server_box_validation` | `OUT_OF_BOUNDS` (跨度17)、`CROSS_CHUNK`、`PORTS_NOT_ON_SURFACE`、`PORTS_NOT_FOUND`、`OVERLAP`、`ENTITY_PRESENT`、`BLACKLISTED_BLOCK` | `src/gametest/java/dev/jackmeds/freezefactory/test/ServerGameTests.java:402-487` |
| PLAN §2.5.1~§2.5.4, §5.3 #8 `profiling_recipe_positive` | 单区块高炉漏斗产线走完 `PREWARM` + 双窗口 `SAMPLING` 收敛至 `~1 铁矿 -> 1 铁锭 / 100gt`（`tolerance` 内） | `src/gametest/java/dev/jackmeds/freezefactory/test/ProfilingGameTests.java:70-160` |
| PLAN §2.5.3, §5.3 #9 `profiling_recipe_negative_prestuffed` | 高炉输出槽预塞 32 铁锭且不喂铁矿，守恒计算与实时采样均拒绝为 `RejectReason.NO_NET_OUTPUT` | `src/gametest/java/dev/jackmeds/freezefactory/test/ProfilingGameTests.java:163-234` |
| PLAN §2.5.6, §5.3 #10 `profiling_executor_atomic` | `BlackBoxExecutor` 三段校验：①输入不足不变；②输出塞满鹅卵石事务回滚输入不减；③清空后 3 周期精确扣 6 产 6 | `src/gametest/java/dev/jackmeds/freezefactory/test/ProfilingGameTests.java:237-325` |
| PLAN §2.5.1, §5.3 #11 `profiling_ledger_counts` | 外侧面往 `input_port` 插 `k=7` 推入盒内箱子记账 7；盒内面向 `output_port` 插 `m=5` 记账 5 | `src/gametest/java/dev/jackmeds/freezefactory/test/ProfilingGameTests.java:328-376` |
| PLAN §2.2, §2.8.3, §5.3 #12 `e2e_full_flow` | 右键激活控制器走完 `AUDIT→PREWARM→SAMPLING→SEALED`，持续喂料运行 200 gt 产出落在 `速率×200 ± (1+tol)` 且高炉快照不变 | `src/gametest/java/dev/jackmeds/freezefactory/test/E2EGameTests.java:72-181` |
| PLAN §2.2, §2.3.1, §5.3 #13 `e2e_bypass_rejected` | 盒外漏斗绕过代理口直指盒内表面熔炉，右键激活控制器进入 `REJECTED(BOUNDARY_LEAK)` | `src/gametest/java/dev/jackmeds/freezefactory/test/E2EGameTests.java:187-244` |
| PLAN §2.8.4, §5.3 #14 `e2e_controller_removed` | `SEALED` 状态下 `setBlock(AIR)` 移除控制器触发无损解封，`isFrozen=false` 且熔炉 20 gt 内恢复烧炼 | `src/gametest/java/dev/jackmeds/freezefactory/test/E2EGameTests.java:250-328` |
| PLAN §2.8.2, §5.3 #15 `e2e_dangling_reconcile` | `SealDataAccess.upsert` 写入无控制器方块的悬挂 `SEALED` 盒并冻结熔炉，`reconcileChunk` 自动清理并恢复熔炉 | `src/gametest/java/dev/jackmeds/freezefactory/test/E2EGameTests.java:335-399` |
