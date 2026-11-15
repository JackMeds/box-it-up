# CR-2: UX、视觉呈现与生存闭环体验优化（9 项规格演进）

- **状态**: APPROVED (Coordinator, 2026-11-15)
- **依据**: 依据用户明确指示对 FreezeFactory 进行生产发布前的交互、视觉与生存体验深度打磨，落实 9 项核心优化需求，按 `docs/PLAN.md` §9.4 走正式变更请求（CR）。

## 1. 问题与证据
1. **智能连通外包盒（Item 1）**：原设计（PLAN §1.2 D3 / §2.1）仅以控制器与两个端口坐标做 `fromThreePoints` 最小外接盒，在真实自动化产线中，上方分流漏斗或管道机械（如 y+1 或 y+2）常凸出三点包络，导致漏算或泄露；需演进为从内侧端口面出发沿连通方块实体/容器做 BFS 外包计算（单轴 ≤16，区块内，控制器/端口保留在表面不内嵌，外侧不吞箱，空场景退化为原三点算法）。
2. **手持全息投影预览（Item 2）**：原版本玩家手持方块时缺乏视觉引导，易造成跨区块或超大尺寸放置错误；需在客户端手持 FreezeFactory 方块时通过 `SubmitCustomGeometryEvent` 实时渲染安全区块边界（半透明青色 `0x6000E5FF`）、候选 AABB 外包线框与尺寸（超限或违规时标红 `0xFFFF2222`）及端口流向 3D 箭头（输入青蓝、输出琥珀橙）。
3. **端口专用材质、指示灯与朝向调整（Item 3）**：输入/输出端口正面借用原版发射器/投掷器贴图，缺乏辨识度；需新增 16x16 专用像素材质（青蓝吸入环、琥珀橙排出环），控制器顶面提供 4 态工作指示灯（待机灰、预热/采样黄呼吸、封存冰蓝、拒绝红频闪），并支持潜行+空手右击端口切换朝向并附带动作条提示与音效。
4. **端口就绪直通（Item 4）**：未封存状态下（待机/预热/采样），输入端口缓冲堆积无法向内侧输送；需在非 `SEALED` 状态下每 tick 自动向内侧容器推送物品，仅在采样期间计入流水账，封存时交由黑盒执行器。
5. **分层防误触手势（Item 5）**：原控制器右键直接在封存与解封间切换，极易导致玩家在采样或封存运行中误触导致整机停摆；需分层：普通右键仅在待机/拒绝时启动，运行/封存时普通右键仅在动作条显示速率/进度报告并触发 3 秒全息脉冲，仅潜行+空手右键才取消采样或解封；红石上升沿保留自动启停切换。
6. **拒绝立体红框、本地化与反馈音效（Item 6）**：拒绝时缺乏立体坐标指示且 Jade 提示为英文枚举未本地化；需在拒绝坐标渲染 12 秒透视脉冲红框与失败音效，Jade 本地化显示拒绝原因，并在采样启动、封存、超时拒绝、受保护方块交互时提供动作条与音效反馈。
7. **采样进度激光扫描面（Item 7）**：预热与采样阶段缺乏动态体积感；需在盒体 12 条棱渲染流光与细线框，并在盒体内自底向上随进度（0‰→1000‰）平滑升起双面半透明激光扫描面（预热期琥珀金、采样期冰晶青）。
8. **重工业装甲幕布与无 tick 静态固化（Item 8）**：原幕布为脚手架材质静态全包裹，遮挡端口且缺乏机械感；需替换为深灰蓝重工装甲幕布材质（1x1 贴图平铺），具有 0.85s 百叶收拢过渡动画，在控制器与输入/输出端口处做精准几何镂空露出操作面，封存后转为零 tick 静态几何体，解封时具备百叶拉开动画与泄压音效。
9. **参数调优与生存闭环（Item 9）**：`FFConfig.java` 默认参数（prewarm 600, window 1200）等待时间过长；需将默认值调优为 `prewarmTicks=240`、`windowTicks=400`。在 `SamplingSessionImpl.java` 中引入对慢速非零产线的自适应采样窗口延长（直至满足 `minCount` 或超时），并补齐原版生存合成配方、镐子挖掘标签与掉落物表。

## 2. 变更范围
- `docs/cr/CR-2.md`（本文件）
- `scripts/accept.sh`、`scripts/scope-check.sh`（支持 `stage0-cr2` 标签，放行 `assets/**`、`data/**`、`docs/cr/**`）
- `docs/API_ANCHORS.md`（追加 5 个已在 `.ref/` 核实的 NeoForge 26.3 API 锚点）
- `src/main/java/dev/jackmeds/freezefactory/api/FFConfig.java`（调整默认配置参数）
- `src/main/java/dev/jackmeds/freezefactory/server/BoxValidation.java`（连通外包盒计算）
- `src/main/java/dev/jackmeds/freezefactory/core/ControllerBlock.java`、`ControllerBlockEntity.java`（分层手势与动作条报告）
- `src/main/java/dev/jackmeds/freezefactory/profiling/PortBlock.java`、`PortBlockEntity.java`（潜行旋转与待机直通）
- `src/main/java/dev/jackmeds/freezefactory/profiling/SamplingSessionImpl.java`（自适应窗口延长）
- `src/main/java/dev/jackmeds/freezefactory/protection/ProtectionEvents.java`（受保护方块交互音效与提示）
- `src/main/java/dev/jackmeds/freezefactory/client/FFClientEvents.java`、`ClientPreviewRenderer.java`（全息预览与拒绝红框）
- `src/main/java/dev/jackmeds/freezefactory/client/CurtainRenderer.java`、`CurtainRenderState.java`（激光扫描面、指示灯、装甲幕布镂空与过渡）
- `src/main/java/dev/jackmeds/freezefactory/compat/jade/FFJadePlugin.java`（拒绝原因本地化）
- `src/main/resources/assets/freezefactory/`（贴图、模型）
- `src/main/resources/data/`（配方、挖掘标签、掉落物表）

## 3. 受保护测试集保持不变
- `src/gametest/`（原版无头测试集）与 `src/compatTest/`（28 模组兼容测试集）受到严格保护，不作任何代码修改。所有新特性保证 100% 向后兼容。
