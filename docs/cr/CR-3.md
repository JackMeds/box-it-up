# CR-3: 双层静默自动接管引擎、封存诊断扳手与实机视觉打磨

- **状态**: APPROVED (Coordinator, 2026-11-24)
- **依据**: 依据用户明确要求对 FreezeFactory 进行架构与体验升级：在保留现有手动封存产线与全部 15+28 项测试兼容性的前提下，新增默认开启的双层静默自动接管引擎（L1 空转/满载休眠 + L2 单机/小集群稳态虚拟化代理）、封存诊断扳手与物品 Tooltip、修复 5 处现存实现缺陷，并在真实客户端运行渲染产出实机多场景截图验收。按 `docs/PLAN.md` §9.4 走正式变更请求（CR）。

## 1. 变更模块与内容
1. **双层静默自动接管引擎（`dev.jackmeds.freezefactory.silent`）**：
   - **默认启用（装上即用）**：`FFConfig.silent.enabled` 默认为 `true`（`FFConfig.useTestDefaults()` 为测试隔离保持 `false`，确保既有核心与兼容测试零干扰）。
   - **L1 · 空转/满载休眠**：后台节流扫描已加载区块内的漏斗、熔炉等常见容器方块实体，连续静止（无库存变化、无外部物料流入流出、漏斗上方无掉落物）达到阈值即通过 `FreezeEngine.freezeSingleTicker` 进行冷路径冻结；任何邻接变动、掉落物出现或探活变化立即无损唤醒。
   - **L2-A · 单机熔炉静默虚拟化**：持续稳定燃烧的熔炉/高炉/烟熏炉在观测稳定后冻结原生 Ticker，改由虚拟结算器按精确时间步长推进燃烧与产出；玩家交互（右键/打开界面）时当 tick 零误差补齐残留进度并瞬间唤醒交还原生，保持外观与界面 100% 连贯。
   - **L2-B · 小型连通集群静默虚拟化**：对跨块串联的小型闭环产线（无需控制器与代理口），自动识别紧贴外部容器作为虚拟端口，后台无感双窗口守恒采样收敛后冻结内部 BE 并原子事务化执行；外部容器变动、断料/满载或玩家交互时当 tick 瞬间无损唤醒。
   - **不套不透明幕布**：静默模式保持机器原貌可见，通过 Jade 与封存诊断扳手查看状态，支持通过扳手持久化单机豁免（`ChunkSilentData.exemptPositions`）。
   - **手动封存绝对优先**：任意位置被手动封存框覆盖或隔离时自动唤醒并让渡给手动模式。
2. **手动模式完善、诊断扳手（`freezefactory:seal_wrench`）与 Tooltip**：
   - 新增 `freezefactory:seal_wrench` 物品、16×16 像素贴图、物品模型、客户端物品定义、生存合成配方与创造模式红石栏收录。
   - 扳手功能：右键端口快捷调整朝向（若盒子已隔离/封存则禁止并提示）、右键控制器激活/查看、普通右键其他方块查看实时封存/静默诊断、潜行右键切换单机静默豁免；手持扳手时在世界内透视高亮周围 L1/L2/豁免节点。
   - 为全部 4 个模组物品补充中英文多行 Tooltip（`ItemTooltipEvent`）。
   - 扩展 `/freezefactory silent status|wakeall` 运维子命令，且 `unsealall` 同步唤醒全部静默节点。
3. **现存 5 处缺陷修复**：
   - 修复 `SamplingSessionImpl` 在 `isSlowNonZero` 触发窗口延长时每 tick 全盒快照及重复计数 `totalWindows` 的问题；
   - 修复 `PortBlock` 在盒子已处于隔离/封存状态下仍允许旋转朝向的问题；
   - 修复 `ClientPreviewRenderer` 每帧暴力扫描区块的问题，改为节流缓存并升级方向指示为真 3D 箭头；
   - 修复 `CurtainRenderer` 装甲幕布过度压暗与边角 `0.01f` 细缝，优化 `armored_curtain.png` 质感，并补全 0.65s 解封反向百叶动画；
   - 优化 `BoxValidation.computeEnvelope` 防止 BFS 误吞紧邻端口非内侧面的外部容器。
4. **实机渲染展示与原生截图验收**：
   - 新增受 `FF_SHOWCASE=1` 开关控制的 `ClientShowcaseHook` 与 `scripts/capture-screenshots.sh`，创建超平坦创造世界并自动捕获 6 张 1280×720 原生游戏截图存入 `docs/screenshots/`，全数人工审阅。

## 2. 变更范围
- `docs/cr/CR-3.md`、`docs/API_ANCHORS.md`、`progress/CR-3*`
- `scripts/accept.sh`、`scripts/scope-check.sh`、`scripts/capture-screenshots.sh`
- `build.gradle`（Client run 转发 `FF_SHOWCASE` / `FF_SHOWCASE_DIR`）
- `src/main/java/dev/jackmeds/freezefactory/api/**`
- `src/main/java/dev/jackmeds/freezefactory/registry/FFRegistry.java`
- `src/main/java/dev/jackmeds/freezefactory/mixin/common/**`、`src/main/resources/freezefactory.common.mixins.json`
- `src/main/java/dev/jackmeds/freezefactory/server/**`
- `src/main/java/dev/jackmeds/freezefactory/profiling/**`
- `src/main/java/dev/jackmeds/freezefactory/silent/**`
- `src/main/java/dev/jackmeds/freezefactory/core/**`
- `src/main/java/dev/jackmeds/freezefactory/client/**`
- `src/main/java/dev/jackmeds/freezefactory/compat/jade/**`
- `src/main/resources/assets/freezefactory/**`、`src/main/resources/data/**`
- `src/gametest/java/dev/jackmeds/freezefactory/test/FFGameTests.java`、`SilentAndPolishGameTests.java`
- `docs/screenshots/**`、`README.md`、`docs/HUMAN_CHECKLIST.md`

## 3. 受保护测试集说明
- 原有 15 项核心无头测试代码实现保持不变，新增 7 项 CR-3 专项测试（共 22 项），全部在 `stage0-cr3` 后锁定 `src/gametest/` 受保护。
- `src/compatTest/`（28 模组兼容测试集）完全保持冻结不动。
