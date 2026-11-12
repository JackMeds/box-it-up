# S0-TESTS 进度卡
- DoD: `flock /tmp/ff-heavy.lock` 下 `compileGametestJava` 退出码 0；`runGameTestServer -Dff.test.filter=server` 启动并识别执行 7 个 `server_*` 测试
- 允许路径: `src/gametest/java/dev/jackmeds/freezefactory/test/**`, `progress/S0-TESTS.md`, `progress/S0-TESTS-trace.md`
- 规格条目号: PLAN §2.1~§2.5, §2.8, §5.2(S0-TESTS), §5.3 (server_*×7, profiling_*×4, e2e_*×4 共 15 项)
- 预算: 60m
- [done] §5.3 SingleChunkArena + server_*×7 → `SingleChunkArena.java:37`, `ServerGameTests.java:38`
- [done] §5.3 profiling_*×4 → `ProfilingGameTests.java:39`
- [done] §5.3 e2e_*×4 + FFGameTests 注册/过滤 → `E2EGameTests.java:37`, `FFGameTests.java:34`
- [done] 验证: `compileGametestJava` exit=0；`runGameTestServer -Dff.test.filter=server` 注册并执行 7 项 `server_*`（均按预期输出 `GAMETEST_FAIL ...: SealControl not registered`，零框架/屏障错误）
