# AGENTS.md — FreezeFactory 铁律（所有 Agent 必读，本文件受保护）

唯一真值源：`docs/PLAN.md`（只读）。你只需要阅读任务卡中引用的条款。

1. **反编译真值锚定**：任何 `net.minecraft.*`、`net.neoforged.*`、`snownee.jade.*` 的 import 都必须先在 `.ref/` 源码中查证，再登记到 `docs/API_ANCHORS.md`，否则 `api-guard` 判为 FAIL。禁止凭记忆使用 1.20/1.21 时代的 API（IItemHandler、BakedModel、物品 NBT、旧式 @GameTest 等，完整清单见 api-guard）。
2. **包级物理隔离**：只准写入任务卡列出的路径。`scripts/`、`docs/PLAN.md`、`AGENTS.md`、`ff/api/`、lang、`src/gametest/`（以及冻结后的 `src/compatTest/`）一律受保护。需要修改契约时提交 CR（PLAN §9.4）。
3. **人机验收分工**：服务端逻辑只能用无头 GameTest 验收；客户端只能用 compile + smoke（只看日志）验收，**禁止做视觉判断**，过关后立即停手。
4. **单次过关封板 + 两次熔断**：唯一验收入口是 `scripts/accept.sh <GATE>`。退出码 0 → 脚本自动 commit 并打标签，任务结束，禁止复跑或重构。第 2 次失败 → 只输出熔断简报（PLAN 附录 B），然后停止。
5. **不读大日志**：只读 `build/accept/<GATE>/summary.json` 和 `excerpt.txt`。full.log 只有 LOG-TRIAGE 角色可以读。
6. **不写空壳**：禁止 TODO、FIXME、UnsupportedOperationException、空的 @Override。交卷时附 `progress/<TASK>-trace.md`（规格条目号 → 文件:行号）。
7. **不扩需求**：新想法写进 `docs/IDEAS.md`，不准实现。PLAN §1.3 列出的事项一律不做。
8. **开工先写卡**：第一个动作是写 `progress/<TASK>.md`（DoD、允许路径、规格条目号、预算），写不出来就回问 Coordinator。
