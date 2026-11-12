# Task A — 服务端休眠、边界审计、隔离与保护引擎
- DoD: `scripts/accept.sh A` 退出码 0（ServerGameTests/E2EGameTests 通过，anchor-verify/api-guard/stub-guard 绿）。
- 允许路径: `src/main/java/dev/jackmeds/freezefactory/server/**`, `src/main/java/dev/jackmeds/freezefactory/mixin/common/**`, `src/main/resources/freezefactory.common.mixins.json`, `docs/API_ANCHORS.md`(仅末尾追加), `docs/IDEAS.md`, `progress/A.md`, `progress/A-trace.md`。
- 规格条目: PLAN §2.1 (盒体校验/创建), §2.2/§2.3 (边界审计 + 持续隔离/保护), §2.4 (冷路径冻结/解冻, §2.4.6 reconcile), §5.2, §5.3, §7；看板 #12 #17。
- 预算: 150m。验收单次过关封板，两次失败熔断写 `progress/A-BREAKER.md`。
- 工作区: 仅 `/home/jackmeds/mc/FreezeFactory/.worktrees/A`，编译加 `flock /tmp/ff-heavy.lock`。
- [04:39] §2.1/§2.3/§2.4 全部实现，dev 自测 server_* 7/7 + e2e_dangling 通过；trace → progress/A-trace.md
