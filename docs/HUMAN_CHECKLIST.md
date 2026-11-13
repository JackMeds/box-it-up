# FreezeFactory 人工终审与第三方模组兼容检查单（HUMAN_CHECKLIST）

本文档提供 **PLAN §10 交付后最终人工验收清单（10–15 分钟）** 与 **第三方模组客户端/人工终审检查单（视觉与压测场景）**。所有无头可判定的服务端逻辑与 `scripts/compat-mods.conf` 中的 **28 个活跃模组** 服务端兼容用例（另有 `enhanced-quarries` 因 `MOD_SELF_CRASH` 按 `PLAN §8.3` 剔除）均已由 `./gradlew runGameTestServer` 与 `scripts/compat.sh`（`src/compatTest/`）自动门禁覆盖；本清单聚焦于客户端视觉表现、HUD 可读性、热加载/GUI 交互以及真实客户端帧率/MSPT 压测。

---

## 一、PLAN §10 交付后最终人工验收清单（10–15 分钟）

### 0. 启动准备
- [ ] 在工作区根目录执行：
  ```bash
  JAVA_HOME=/home/jackmeds/.local/jdks/jdk-25 ./gradlew runClient
  ```
- [ ] 进入客户端主界面，确认 **Mods** 列表中 `FreezeFactory` 与 `Jade` 已正常加载（如进行性能剖析，可同时放入 `spark`）。
- [ ] 新建**创造模式（Creative）**、**超平坦（Superflat）**、开启作弊（Allow Commands）的单人世界。

### 1. 创造模式一键压测与 MSPT 对比（PLAN §10 步骤 1）
- [ ] 在聊天栏执行：
  ```text
  /freezefactory bench 16
  ```
  确认在周围独立区块内自动生成 16 座标准矿石熔炼产线盒（每盒含控制器、输入/输出代理口、高炉、漏斗及充足的铁矿石与煤炭输入源）。
- [ ] **密封前基线测量**：
  - [ ] 执行 `/tick query`，记录当前服务端 **Average MSPT**（以及 P50/P95/P99）。
  - [ ] 按 `F3` 打开调试界面，记录客户端帧率（FPS）与帧时间（Frame Time ms）。
  - [ ] （可选，若安装 `spark`）执行 `/spark profiler --timeout 30`，记录 `ServerLevel.tickBlockEntities`（`BlastFurnaceBlockEntity` / `HopperBlockEntity`）占用的主线程百分比。
- [ ] **激活封箱**：
  - [ ] 依次空手右键全部 16 座密封盒的 `freezefactory:controller`（控制器）。
  - [ ] 观察状态依次走完 `AUDIT → PREWARM → SAMPLING → SEALED`。
- [ ] **密封后复测对比**：
  - [ ] 待 16 座盒全部进入 `SEALED` 后，再次执行 `/tick query` 并查看 `F3`（以及 `/spark profiler --timeout 30`）。
  - [ ] **预期结果**：服务端 MSPT 与 `tickBlockEntities` 耗时显著下降（盒内高炉与漏斗 Ticker 已替换为冷路径空跳），客户端帧时间平稳或更优。

### 2. 六面不透明封箱幕墙与端口外露检查（PLAN §10 步骤 2）
- [ ] 绕行观察任一处于 `SEALED` 状态的密封盒外表面：
  - [ ] **六面幕墙连续闭合**：盒体六个外表面渲染为连续、无缝隙的不透明深灰蓝金属幕墙（`#1E222A`），无闪烁（Z-fighting）或破面。
  - [ ] **内部方块彻底遮蔽**：盒内原本的高炉、漏斗与方块实体完全不可见（即使贴近表面或切换视角也不穿帮）。
  - [ ] **三类交互方块外露可点**：位于盒体表面的 `freezefactory:controller`（控制器）、`freezefactory:input_port`（输入代理口）、`freezefactory:output_port`（输出代理口）**未被幕墙遮挡**，纹理朝向清晰，玩家准星可直接选中并交互。

### 3. Jade 三行悬浮面板检查（PLAN §10 步骤 3）
- [ ] 准星对准控制器或输入/输出代理口，核对屏幕上方 **Jade** 悬浮面板：
  - [ ] **第 1 行（状态与采样进度）**：
    - `PREWARM` / `SAMPLING` 阶段显示对应状态名称与实时百分比进度（`0.0% ~ 100.0%`）；
    - `SEALED` 阶段显示绿色 `已密封 (SEALED)`；
    - `REJECTED` 阶段显示红色 `已退回 (REJECTED)` 及退回原因码。
  - [ ] **第 2 行（黑盒吞吐速率）**：
    - `SEALED` 状态下以每分钟速率（`items/min`，由 `count * 1200.0 / ticks` 换算）显示消耗输入与产出物品；
    - 非 `SEALED` 状态下不渲染空白占位行。
  - [ ] **第 3 行（退回诊断坐标）**：
    - `REJECTED` 状态下清晰显示退回原因与首个问题方块的世界坐标 `(x, y, z)`。

### 4. 越界漏斗 `BOUNDARY_LEAK` 退回与定位验证（PLAN §10 步骤 4）
- [ ] 在一座处于 `UNSEALED` 的产线盒外侧，紧贴盒壁**非代理口位置**（使盒内紧邻表面处有一台熔炉或箱子）放置一个朝向盒内的原版漏斗（`minecraft:hopper`）。
- [ ] 右键该盒控制器尝试启动封箱：
  - [ ] **立即退回**：状态立即变为 `REJECTED`，盒内方块未被冻结或隔离。
  - [ ] **双重提示一致**：左下角聊天栏消息与 Jade 面板第 3 行均报出 `BOUNDARY_LEAK`（边界泄漏），且显示的 `(x, y, z)` 坐标精确指向盒内被越界漏斗对准的表面方块。

### 5. 破坏控制器无损解封验证（PLAN §10 步骤 5）
- [ ] 选择一座处于 `SEALED` 状态的密封盒，直接破坏其 `freezefactory:controller` 方块（或潜行右键手动解封）：
  - [ ] **幕墙立即消散**：六面封箱幕墙在当帧消失，盒内高炉与漏斗立即重新渲染。
  - [ ] **1 秒内恢复运转**：盒内高炉火焰与烧炼进度在 20 gt（1 秒）内恢复跳动，漏斗恢复传输。
  - [ ] **物品零丢失零刷出**：检查盒内高炉槽位、漏斗槽位与外部箱子，确认无物品凭空蒸发或翻倍。

### 6. 保存重进持久化验证（PLAN §10 步骤 6）
- [ ] 保持其余 15 座密封盒处于 `SEALED` 状态，按 `Esc` 点击 **保存并退回标题画面（Save and Quit to Title）**，随后重新加载进入该世界：
  - [ ] **直达 SEALED 状态**：15 座密封盒无需重新经历 `PREWARM` / `SAMPLING`，加载后直接处于 `SEALED` 状态。
  - [ ] **客户端自动同步**：重进世界后无需点击控制器，六面不透明幕墙与 Jade 面板速率即自动恢复显示。
  - [ ] **黑盒持续产出**：观察 `output_port` 外接箱子，确认铁锭按黑盒配方速率持续稳定增加。

### 7. PLAN §10 终审放行判据汇总
| 序号 | 验收项 | 判据标准 | 结果 (`PASS` / `FAIL`) | 备注 |
|---|---|---|---|---|
| 1 | 16 盒压测 MSPT 下降 | `SEALED` 后 `/tick query` MSPT 明显低于密封前 | `[ ]` | |
| 2 | 六面幕墙与端口外露 | 六面严密遮蔽内部，控制器与双代理口外露可交互 | `[ ]` | |
| 3 | Jade 三行信息完整 | 状态/百分比、每分钟吞吐率、退回原因+坐标清晰准确 | `[ ]` | |
| 4 | 越界漏斗定位准确 | 聊天栏与 Jade 同时报 `BOUNDARY_LEAK` 及准确坐标 | `[ ]` | |
| 5 | 破坏控制器无损恢复 | 幕墙立即消失，机器 1 秒内恢复跳动，无丢物品 | `[ ]` | |
| 6 | 重进世界持久化 | 15 座盒直接恢复 `SEALED`、幕墙与持续产出 | `[ ]` | |

---

## 二、第三方模组客户端/人工终审检查单（视觉与压测补充）

> **说明**：`scripts/compat-mods.conf` 中的 **28 个活跃模组**（涵盖原 8 个基线模组 + `powah` 充能闭环 + `mekanism-core`、`mekanism-generators`、`enderio`、`ae2-core`、`energizedpower`、`moderndynamics`、`rftoolspower`、`rftoolsutility`、`rftoolsbuilder`、`xnet`、`integratedtunnels`、`sophisticated-storage`、`storagedrawers`、`toms-storage`、`easy-villagers`、`easy-mob-farm`、`hoppergadgetry`、`simple-copper-pipes`、`tesseract`、`entangled`；另有 `enhanced-quarries` 因 `MOD_SELF_CRASH` 按 `PLAN §8.3` 剔除）的服务端边界审计、Capability 隔离与冻结/解冻逻辑已由 `src/compatTest/` 无头 GameTest 套件自动验证。以下保留需要人工视觉确认、GUI 交互或真实客户端性能压测的补充场景（M1–M4 为可选 GUI/视觉复核，M5–M6 为客户端必检）。

### 场景 M1：`Sophisticated Storage`（精妙存储）— 盒内带压缩升级木桶/箱子（9:1 压块）
- **涉及模组**：`sophisticatedstorage` + 前置 `sophisticatedcore`
- **测试目标**：验证盒内带逻辑升级插件的容器在采样期正常完成 9:1 合成转换，并在 `SEALED` 后收敛为对应比例的黑盒配方。
- **操作步骤**：
  1. [ ] 在单区块内搭建 `5x5x5` 密封盒（放置 `controller`、`input_port`、`output_port`）。
  2. [ ] 在盒内放置精妙木桶（Barrel）或精妙箱子，装入**高级压缩升级（Advanced Compacting Upgrade）**，配置为 `铁粒 (Iron Nugget) → 铁锭 (Iron Ingot)`（或 `铁锭 → 铁块`）9:1 自动压缩。
  3. [ ] 用盒内漏斗将 `input_port` 连接到精妙木桶输入侧，再用过滤漏斗（或铜漏斗）从精妙木桶仅抽取压缩后的铁锭送入 `output_port`；向 `input_port` 持续供给铁粒。
  4. [ ] 右键控制器启动封箱，观察 `PREWARM → SAMPLING → SEALED`。
- **预期判据**：
  - [ ] 采样期不报错，成功进入 `SEALED`；
  - [ ] Jade 第 2 行显示的消耗（铁粒/min）与产出（铁锭/min）比例约为 `9 : 1`（在采样容差范围内）；
  - [ ] 解封后精妙木桶内的压缩升级插件与剩余库存完好无损。

### 场景 M2：`Easy Villagers`（简单村民）— 盒内农夫方块/铁农场（方块形态村民）
- **涉及模组**：`easy_villagers`
- **测试目标**：验证将村民收纳为方块实体内部数据的模组机器不会误触 `ENTITY_PRESENT`，并验证单侧净产出行为。
- **操作步骤**：
  1. [ ] 在单区块密封盒内放置 `easy_villagers:farmer`（放入村民物品、耕地与小麦种子）或 `easy_villagers:iron_farm`（放入村民物品），由盒内漏斗连接至 `output_port`。
  2. [ ] 右键控制器启动校验与采样。
- **预期判据**：
  - [ ] **不误报实体**：由于村民以方块实体数据存储而非世界中 `Entity`，`validateBox` **不得**报 `ENTITY_PRESENT`；
  - [ ] **单侧净产出/守恒判定**：在提供持续输入或测试纯自产模式时，采样期平稳运行无异常崩溃，最终状态（收敛为净产出配方或按零输入规则退回）与 Jade 诊断一致。

### 场景 M3：`Powah` — 盒内自给发电闭环（Furnator + Energizing Orb/Rod，FE 不出盒）
- **涉及模组**：`powah` + 前置 `guideme`、`cloth-config`
- **测试目标**：验证盒内自产自销 FE 电力的机器闭环在 FE 线缆不跨界时可正常封装为纯物品 I/O 黑盒。
- **操作步骤**：
  1. [ ] 在单区块内搭建 `7x5x7` 密封盒，确保所有 Powah 机器与能量线缆与盒体六面外边界保持至少 1 格内缩（或紧贴表面时盒外对应位置为空气）。
  2. [ ] 盒内放置 `powah:furnator_starter`（热力发电机），通过盒内 `powah:energy_cable_starter` 连接到 `powah:energizing_rod_starter`，并在下方放置 `powah:energizing_orb`（充能球）。
  3. [ ] 由 `input_port` 向盒内分别供给煤炭（进 Furnator）与铁锭+金锭（进 Energizing Orb），由盒内漏斗从 Energizing Orb 抽取充能铁锭（Energized Steel）送入 `output_port`。
  4. [ ] 右键控制器启动封箱。
- **预期判据**：
  - [ ] `auditBoundary` 顺利通过（因为 FE 线缆完全处于盒内且未接触任何盒外方块）；
  - [ ] 预热与采样期盒内 FE 正常发电、充能球正常合成产出，最终进入 `SEALED`；
  - [ ] `SEALED` 状态下盒内 Furnator、能量线缆与 Energizing Rod 的 `BlockEntityTicker` 全部被冻结跳过，对外仅通过代理口按黑盒配方消耗原料/燃料并产出充能产物。

### 场景 M4：`Applied Energistics 2 (AE2)` — 盒内微型 ME 子网 + 压印器（探索性测试）
- **涉及模组**：`ae2` (`appliedenergistics2`) + 前置 `guideme`
- **测试目标**：探索 AE2 独立网格节点（GridNode）在盒内冻结与跨界拦截下的表现。
- **操作步骤**：
  1. [ ] **子测试 A（跨界 ME 线缆拦截）**：在盒内表面放置 AE2 压印器或接口，盒外紧贴放置 AE2 玻璃线缆/汇流排，右键控制器确认被 `auditBoundary` 拦截退回（`BOUNDARY_LEAK`）或在隔离态下阻断跨界访问。
  2. [ ] **子测试 B（盒内闭环微型子网）**：移除盒外线缆，在盒内放置创造能源元件、压印器（Inscriber）与原版漏斗传输，仅由 `input_port` 输入硅/金锭、`output_port` 输出压印电路，右键控制器观察采样与冻结。
- **预期判据与记录**：
  - [ ] 服务端与客户端全程无未捕获异常或崩溃；
  - [ ] 记录结果：`[ ] PASS（完全兼容收敛）` / `[ ] KNOWN_LIMITATION（AE2 维度级 GridTickHandler 独立调度，记入兼容矩阵说明）`。

### 场景 M5：`Sodium`（钠）— 客户端渲染兼容与六面幕墙降级验证
- **涉及模组**：`sodium`
- **测试目标**：验证在 Sodium 接管区块网格构建与方块实体渲染管线时，FreezeFactory 的客户端表现符合 PLAN §2.7.1 与 §8.1 降级契约。
- **操作步骤**：
  1. [ ] 将对应版本 `sodium` jar 放入 `run/client/mods`（或客户端 mods 目录），启动客户端并进入含 `SEALED` 密封盒的世界。
  2. [ ] 按 `F3` 确认右上角 Renderer 显示 Sodium 已激活。
  3. [ ] 观察 `SEALED` 密封盒外观，并切换 `UNSEALED ↔ SEALED` 状态触发区块重绘。
- **预期判据**：
  - [ ] 客户端启动、进世界、状态切换全程零崩溃、零 OpenGL 报错；
  - [ ] **六面不透明幕墙正常渲染**：密封盒外表面完整显示六面封箱幕墙，完全遮挡内部区域，且控制器、`input_port`、`output_port` 外露面正常显示；
  - [ ] 盒内原本的动态 `BlockEntityRenderer`（如活塞臂、箱子盖、信标光束等）在 `SEALED` 期间被隐藏或遮蔽。

### 场景 M6：`spark` + `/freezefactory bench 16` 性能压测数据记录表
- **涉及模组**：`spark`（服务端/客户端性能剖析器）
- **操作步骤**：
  1. [ ] 在空旷超平坦世界执行 `/freezefactory bench 16` 生成 16 座标准矿石熔炼产线。
  2. [ ] 在 **全部 UNSEALED（16 座全开运转）** 状态下静置 1 分钟，执行 `/tick query` 与 `/spark profiler --timeout 30`，填入下表“密封前（UNSEALED）”。
  3. [ ] 将 16 座控制器全部激活并等待全部进入 **SEALED（黑盒执行）** 状态，静置 1 分钟，再次执行 `/tick query` 与 `/spark profiler --timeout 30`，填入下表“密封后（SEALED）”。

| 指标项 | 密封前（16 盒 `UNSEALED` 全速运转） | 密封后（16 盒 `SEALED` 黑盒执行） | 变化率 / 结论 |
|---|---|---|---|
| `/tick query` 平均 MSPT (ms) | `________ ms` | `________ ms` | `________ %` |
| `/tick query` P95 MSPT (ms) | `________ ms` | `________ ms` | `________ %` |
| `spark` 中 `tickBlockEntities` 占比 (%) | `________ %` | `________ %` | `________ %` |
| `spark` 中 `BlastFurnace` + `Hopper` 耗时占比 (%) | `________ %` | `________ %` (预期 `~0%`) | `________ %` |
| 客户端 `F3` FPS / Frame Time (ms) | `____ FPS / ____ ms` | `____ FPS / ____ ms` | |
| 连续运行 5 分钟总产铁锭数（理论值 `16 × 30 = 480` 锭） | `________ 锭` | `________ 锭` | 误差 `____ %`（预期 `≤ ±15%`） |

---

## 三、审阅签字与归档
- **审阅人**：`________________`
- **审阅日期**：`2026-__-__`
- **配套自动兼容矩阵产物**：`build/accept/COMPAT/matrix.md`、`build/accept/COMPAT/summary.json`
- **最终结论**：`[ ] 全部通过，准予封板发布` / `[ ] 存在阻塞项（附问题单）`
