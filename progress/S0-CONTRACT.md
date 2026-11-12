# S0-CONTRACT 开工卡
- **DoD**: `scripts/anchor-verify.sh` / `scripts/api-guard.sh` / `scripts/stub-guard.sh` 退出码 0；`flock /tmp/ff-heavy.lock ./gradlew compileJava` 退出码 0；`scripts/smoke-client.sh` 退出码 0（FF_SMOKE_OK）。不 commit。
- **允许路径**: `progress/S0-CONTRACT*.md`, `ff/FreezeFactory.java`, `ff/api/**`, `ff/registry/**`, `ff/profiling/{PortBlock,PortBlockEntity}.java`, `ff/core/{ControllerBlock,ControllerBlockEntity}.java`, `ff/client/ClientSmokeHook.java`, `META-INF/neoforge.mods.toml`, 两个 mixins json, `assets/freezefactory/**`, `docs/API_ANCHORS.md`（仅追加）
- **规格条目**: PLAN §2.1–§2.8 契约面、§3（所有权/mixins json）、§4.5（smoke 钩子）、§5.2 S0-CONTRACT、§5.3（测试所需白盒接口）
- **预算**: 45 分钟
- [01:33] 契约/注册/方块/资源全部落地；anchor-verify(246) / api-guard / stub-guard / compileJava 全绿
- [01:37] smoke-client BLOCKED（环境）：`:downloadAssets` 需要 Java 21 toolchain，本机只有 jdk-25 → 已上报 Coordinator
