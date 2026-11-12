# FreezeFactory 执行计划（Agent 版 · 唯一真值源）

> **本文件只读。** 任何 Agent 都不得修改本文件。需求或契约变更只能走 §9.4 的 CR 流程，由 Coordinator 落笔。
> 人类速览版另见对话 artifact `plan_overview.md`。
> 编写日期：2026-11-12。版本事实已于当日在线核实（见 §0.2）。

---

## 0. 元信息

### 0.1 一句话目标
做一个**纯性能优化**的 NeoForge 26.3 模组 Demo：把单区块内一条稳定运转的产线"封存"——采样测出它的真实吞吐，然后冻结盒内全部机器（服务端不 tick，客户端不渲染内部），改由一个事务化黑盒按实测速率经代理口等价吞吐。**不加电费，不加新玩法，不加 GUI。**

### 0.2 版本锁（2026-11-12 已核实）
| 项 | 值 | 来源 |
|---|---|---|
| Minecraft | 26.3（release） | Mojang version_manifest_v2 |
| Java | **25**（`javaVersion.majorVersion=25`） | 26.3.json 官方元数据 |
| NeoForge | `26.3.0.102`（当日最新；S0-SCAFFOLD 锁定执行当日的最新稳定构建并写入 `gradle.properties`） | maven.neoforged.net |
| Jade | `26.3.5+neoforge`（release） | Modrinth |
| Sodium | `mc26.3-0.9.3-beta.5-neoforge`（beta，仅用于客户端降级验收） | Modrinth |
| spark | `1.10.187-neoforge` | Modrinth |
| 构建插件 | ModDevGradle（版本以官方 MDK 模板为准，S0-SCAFFOLD 记录） | — |

- Mod ID：`freezefactory`
- 根包：`dev.jackmeds.freezefactory`（下文简写为 `ff.`）

### 0.3 本机环境（2026-11-12 实测）
Ubuntu 26.04 x86_64，16 核，内存 45G（约 23G 可用，与另一用户共享），磁盘剩余 456G，RTX 2060 6G。所有 Maven/Mojang/Modrinth 源可达。git 和免密 sudo 可用。
**缺失：JDK 25、xvfb。** 由 E0 补齐，执行 E0 前必须先得到用户批准。

---

## 1. 范围锁（Scope Lock）

### 1.1 Demo 交付范围
- **3 个方块**：封存控制器 `controller`、代理输入口 `input_port`、代理输出口 `output_port`（各带 BlockItem）。
- 单区块内、各轴 ≤16 的包围盒；只处理物品资源。
- 服务端：边界审计、边界隔离、冻结、采样、黑盒执行、持久化、无损解封。
- 客户端：留壳去芯 + 6 面静态幕布 + 盒内 BER / 粒子 / 音效 / 描边抑制；检测到 Sodium 时降级为只画幕布。
- Jade 软依赖：3 行诊断信息。
- 运维命令：`/freezefactory bench <n>`（生成标准压测阵列，op 权限）、`/freezefactory unsealall`（紧急全局解封，op 权限）。

### 1.2 已拍板决策（不得再议）
| # | 决策 |
|---|---|
| D1 | 帷幕 = 留壳去芯 + **6 面**静态幕布。FBO 快照不做 |
| D2 | 隔离从 **PREWARM** 开始，冻结从 **SEALED** 开始。审计结果（坐标 + 原因）显示在 Jade 和聊天栏 |
| D3 | 控制器和两个代理口都在**盒子表面层**，不参与冻结和剔除。**盒子 = 三者坐标张成的最小 AABB** |
| D4 | 纯服务端模式不进 Demo |
| D5 | 对外表述："**长期吞吐与原版一致，误差有界**"（§2.5.6） |
| D6 | 不收任何维持费用（FE 或其他） |

### 1.3 明确不做（Non-Goals）——出现即越界
FBO 快照、多区块盒、流体/FE 代理口、工具耐久折算、离线补算（区块卸载期间继续产出）、纯服务端模式、配方漂移自动重采样、GUI、新物品（3 个 BlockItem 除外）、Sodium 深度适配、熔炉经验补偿。
有新想法一律写进 `docs/IDEAS.md`，**不准实现**。

---

## 2. 技术规格（实现必须逐条对应）

> 所有 MC/NeoForge 类名以 `docs/API_ANCHORS.md` 为准（§4.2）。本节出现的类名只表达意图，并非已核实的签名。

### 2.1 盒子定义与校验（Track A 负责）
1. 激活时，控制器在**自身所在区块列**内、垂直方向 ±15 格范围里搜索**未被其他控制器绑定**的代理口。必须**恰好** 1 个 `input_port` 加 1 个 `output_port`，否则 `REJECTED(PORTS_NOT_FOUND)`。
2. `box = AABB(controller, input_port, output_port)`。校验顺序：
   - 任一轴长度 >16 → `OUT_OF_BOUNDS`
   - x 或 z 跨区块 → `CROSS_CHUNK`
   - 三点中任一点不在 AABB 表面（即没有任何一个轴取到 min 或 max）→ `PORTS_NOT_ON_SURFACE`
   - 与其他已登记的盒子重叠 → `OVERLAP`
3. 盒内存在非玩家实体 → `ENTITY_PRESENT`。
4. 盒内存在黑名单方块，即带方块标签 `freezefactory:seal_blacklist` 的方块 → `BLACKLISTED_BLOCK(pos)`。默认条目：信标、潮涌核心、刷怪笼、试炼刷怪笼、钟、唱片机、幽匿感测体、幽匿尖啸体、校频幽匿感测体，外加模组条目（`required:false`）：chunk-loaders、cc-tweaked 的计算机和海龟、additional-enchanted-miner 的采石机。具体 ID 由 S0-MODSCOUT 核实。

### 2.2 状态机（契约：`ff.api.SealState`；驱动方：S2 的控制器 BE）
```
INACTIVE ──激活──► AUDIT ──通过──► PREWARM ──预热满──► SAMPLING ──收敛──► SEALED
   ▲                 │失败            │                    │超时/违规           │
   │                 ▼                ▼                    ▼                    │
   └──再次激活── REJECTED(reason) ◄────┴────────────────────┘                    │
   └────────────── 再次激活 / 控制器被移除 / unsealall ◄─────────────────────────┘
```
- **激活方式**：空手右键控制器，或红石上升沿。处于 PREWARM/SAMPLING/SEALED 时再次激活 = 取消或解封，回到 INACTIVE。
- **开关表**：

| 状态 | 隔离 isolation | 冻结 freeze | 黑盒执行 |
|---|---|---|---|
| INACTIVE / REJECTED / AUDIT | 关 | 关 | 关 |
| PREWARM / SAMPLING | **开** | 关 | 关 |
| SEALED | **开** | **开** | **开** |

- `ff.api.RejectReason` 枚举：`PORTS_NOT_FOUND, OUT_OF_BOUNDS, CROSS_CHUNK, PORTS_NOT_ON_SURFACE, OVERLAP, ENTITY_PRESENT, BLACKLISTED_BLOCK, BOUNDARY_LEAK, NOT_STEADY, STARVED, COMPONENT_DRIFT, NO_NET_OUTPUT`。每个原因可以附带至多 8 个坐标。

### 2.3 边界审计与隔离（Track A 负责）
**审计（AUDIT 阶段，一次性，作用是把问题告诉玩家）**：遍历盒子表面上的每个方块（控制器和代理口除外）的每个朝外面，出现以下任一情况即判 `BOUNDARY_LEAK(pos)`：
- 外侧邻居在朝向盒子的那一面暴露了物品/流体/能量 Capability，且盒内这个方块也有 BE。
- 外侧是原版漏斗、投掷器、发射器、合成器，并且朝向盒内（包括盒子正下方从上面吸取物品的漏斗）。
- 外侧是读取盒内方块的比较器。

**隔离（PREWARM 起持续生效，负责兜底，审计漏掉的也挡得住）**：
1. Capability 查询 `getCapability(cap, pos, side)`：若 `pos` 在隔离盒内，且不是代理口或控制器：
   - `side != null` 时，访问者坐标 = `pos.relative(side)`。访问者在盒外 → 返回 null。
   - `side == null` → 返回 null（冻结期间盒内机器不 tick，不会受影响；预热期盒内机器之间的访问都带 side）。
2. 原版 `Container` 路径：在漏斗/投掷器的取放逻辑处拦截"盒外访问盒内"（具体注入点以 anchors 为准）。比较器读取盒内方块时返回 0。
3. 隔离开启和关闭时，对盒子表面及外侧一圈调用 `level.invalidateCapabilities(...)`，让管道之类的 Capability 缓存失效。
4. 保护（隔离期间生效）：盒内坐标的玩家破坏、放置、右键（控制器和代理口除外）、活塞推拉（只要影响到盒内就整体取消）、爆炸（从受影响列表中剔除盒内坐标）、流体流入、火焰蔓延，一律拦截。

### 2.4 冻结（Track A 负责；代码必须与逻辑端无关，客户端 Level 同样适用）
1. **冷路径冻结**：封存时，把盒内每个 BE 的 ticker 包装 **rebind 成空操作**（利用原版的 rebindable wrapper 机制）；解封时调用原版重建 ticker 的方法。区块重新加载时，在 ticker **创建点**检查冻结状态。稳态下每 tick 的额外开销必须为 0，禁止在每 tick 的热路径里查询 attachment。
   - 预批准降级 F-A1：如果 rebind 机制在 26.3 中不可用，改为在 wrapper 的 tick 处短路，判断依据是 wrapper 上缓存的 boolean（通过 duck interface 挂在 wrapper 上），**仍然不准在热路径里查 attachment**。
2. **计划刻**：封存时，把盒内待执行的方块刻和流体刻**摘出来**存入 attachment（记录剩余延迟）；解封时按剩余延迟原样重新登记。
   - 预批准降级 F-A2：到期时跳过并顺延 1 tick 重新登记。
3. **随机刻**：随机刻落在盒内坐标时跳过。
4. **客户端**：`animateTick`（粒子、音效）落在盒内时跳过。客户端 BE ticker 走与服务端相同的 rebind 机制，由 S2 在收到同步状态后触发。
5. **解封**：先恢复 ticker → 再重新登记计划刻 → 再让 Capability 失效 → 最后对盒子表面调用 `updateNeighborsAt` 做一次同步更新。
6. **自愈**：区块加载时，如果 attachment 里登记的盒子找不到对应的控制器，自动解封。

### 2.5 代理口、采样与黑盒（Track B 负责）
#### 2.5.1 代理口
- 两个代理口各有 9 格缓冲区，通过 `Capabilities.Item.BLOCK` 暴露一个 `ResourceHandler<ItemResource>`。方块带 `FACING` 属性，**FACING 指向的那一面 = 盒内面**，放置时朝向玩家视线方向。
- `input_port`：外侧各面只准插入。PREWARM/SAMPLING 阶段每 tick 把缓冲区内容推进盒内面的邻居（每 tick 上限 64，不能成为瓶颈），每推进一个物品记账 `In[r]++`。SEALED 阶段缓冲区只供黑盒扣料。
- `output_port`：盒内面只准插入，每插入一个物品记账 `Out[r]++`。外侧各面只准抽取。SEALED 阶段只有黑盒往里插。
- 从外部看，两个阶段的行为完全一致。

#### 2.5.2 快照
- 遍历盒内所有 BE（代理口除外）。如果 BE 本身实现了原版 `Container`，就直接读它**自己**的槽位（避免大箱子两半各报一次合并库存而重复计数）；否则读 null 面的 `ResourceHandler<ItemResource>`。
- 快照结果为 `Map<ItemResource, Long>`。

#### 2.5.3 守恒方程
对每种资源 r：**P[r] = Out[r] − In[r] + (S1[r] − S0[r])**。P<0 记为配方输入，P>0 记为配方产出。
- 所有 P 都 ≤0 → `NO_NET_OUTPUT`。
- 两次快照之间，同一 Item 出现了 component 不同的变体，且一增一减（比如耐久变化）→ `COMPONENT_DRIFT`。

#### 2.5.4 采样流程
- PREWARM 持续 `prewarmTicks` 后进入 SAMPLING。
- 窗口长度 `windowTicks`。每个窗口统计 starved tick（输入缓冲为空）和 blocked tick（输出缓冲已满），二者合计超过 `maxStallRatio`，该窗口就作废并重开。
- **收敛判定**：连续两个有效窗口内，每种资源都满足 `|c1 − c2| ≤ 1 + tolerance·max(c1, c2)`，并且每个非零资源 ≥ `minCount`。满足后取两个窗口的合计值作为配方：`Recipe{ Map<ItemResource,Long> in, out; long ticks }`。
- 总采样时长超过 `maxSamplingTicks` 仍未收敛：stall 窗口占多数 → `STARVED`，否则 → `NOT_STEADY`。

#### 2.5.5 黑盒执行器（由控制器 ticker 调用，每 `pollTicks` 执行一次）
- 采用**累计目标法**，禁止使用 gcd 打包（避免成批爆发吐货）。时钟 `t` 以 game time 差值累加，单次推进上限为 `pollTicks × backlogPolls`。
- 本次应扣输入 `dIn[r] = floor(in[r]·t/ticks) − consumed[r]`，应产输出 `dOut[r]` 同理。
- 在一个 `Transaction.openRoot()` 里：从 input_port 扣除全部 dIn，向 output_port 插入全部 dOut。任一项不足 → 不 commit（自动回滚），本次 `t` 不推进。全部满足 → commit 并更新累计值。
- 根事务禁止跨 tick 持有。

#### 2.5.6 误差声明（写进 README）
吞吐的长期期望与采样期实测一致。每种资源的相对误差 ≤ 1/采样计数，由 `minCount` 和 `windowTicks` 控制。已知且接受的偏差：燃料已燃烧部分（`litTime`）带来的计量误差；熔炉经验在封存期间不累积。

#### 2.5.7 配置（`ff.api.FFConfig`，NeoForge ModConfigSpec，测试可在内存中覆盖）
| 键 | 默认值 | 测试值 |
|---|---|---|
| prewarmTicks | 600 | 40 |
| windowTicks | 1200 | 400 |
| minCount | 8 | 2 |
| tolerance | 0.10 | 0.25 |
| maxStallRatio | 0.02 | 0.05 |
| maxSamplingTicks | 12000 | 2400 |
| pollTicks | 20 | 20 |
| backlogPolls | 1 | 1 |

### 2.6 客户端（Track C 负责）
1. **留壳去芯**：区块 section 构建网格时，跳过盒子**内部**坐标（非表面层）的方块。封存/解封时把受影响的 section 标脏。
   - 预批准降级 F-C1：如果注入不可行，就不剔除，只保留幕布和第 2 条的各项抑制。
2. 盒内 BER 不提交；`animateTick` 跳过（与 §2.4.4 共用判断）；盒内方块的准星描边隐藏（用 26.3 对应的描边事件，以 anchors 为准）。
3. **幕布**：由控制器的 BER 提交（26.3 BER 采用 `BlockEntityRenderState` + `SubmitNodeCollector` 架构）。**6 个面**，比盒子外扩 0.01 格，使用原版现成纹理（例如 `minecraft:block/scaffolding_side`）加半透明着色，**不新增纹理资源**。控制器 BER 的渲染包围盒扩展到整个盒子，并允许在屏幕外渲染。
4. **Sodium**：通过 Mixin 插件的 `shouldApplyMixin` 判断，Sodium 存在时第 1 条相关的 Mixin 不应用。第 2、3 条照常生效。
5. 客户端状态读取 `ff.api.ClientSealView`（由 S2 填充）。

### 2.7 Jade（Track D 负责）
用 `Block.class` 全局注册组件，按坐标判断是否属于某个盒子（控制器、代理口或盒内方块）。显示三行：
1. 状态：`采样中 37%` / `已接管` / `已拒绝：BOUNDARY_LEAK (12, 64, -3)`
2. 吞吐：`每分钟 输入 15×铁矿 + 1.9×煤 → 产出 15×铁锭`
3. 休眠：`已休眠方块实体 128`

数据由 `IServerDataProvider` 从 `ff.api.ThroughputView` 读取。lang key 已由 S0 预置。

### 2.8 同步、持久化与集成（S2 负责）
1. 盒子登记表放在区块 `AttachmentType` 上，序列化通过 codec 完成。
2. **同步**：优先使用 NeoForge attachment 自带的同步（若 anchors 证实存在）。否则用一个 payload（只含 盒子 AABB + 状态 + 原因码），在区块开始被玩家追踪时补发。
   - 预批准降级 F-S1：直接用 payload。
3. 控制器 BE 的 ticker 驱动状态机，并调用 A 和 B 的服务。
4. 控制器以**任何方式**被移除（玩家破坏、爆炸、`/setblock`、活塞），都走 BE 的移除副作用回调执行无损解封。
5. 实现两条命令：`bench <n>`（生成 n 个标准盒：熔炉+漏斗阵列加代理口，供人工压测）和 `unsealall`。
6. 打通客户端：收到同步后，在客户端执行 rebind 冻结（§2.4.4），并填充 `ClientSealView`。

---

## 3. 仓库结构与文件所有权（并发零冲突的根基）

```
FreezeFactory/
├─ AGENTS.md                         [S0-受保护]
├─ docs/PLAN.md                      [只读]
├─ docs/API_ANCHORS.md               [S0-ANCHORS 建；之后任何人可"追加"，不准删改已有条目]
├─ docs/COMPAT_MODS.md               [S0-MODSCOUT]
├─ docs/IDEAS.md                     [任何人可追加]
├─ docs/cr/                          [仅 Coordinator]
├─ progress/<TASK>.md                [各任务自己的进度卡]
├─ scripts/                          [S0-GATES；S0 之后受保护]
├─ src/main/java/ff/
│  ├─ api/          [S0-CONTRACT；S0 之后受保护]  record、枚举、服务接口、FFConfig、ClientSealView
│  ├─ registry/     [S0-CONTRACT → S2]            方块/BE/attachment/payload 注册
│  ├─ server/       [Track A]                     审计、隔离、冻结、保护、服务实现
│  ├─ profiling/    [Track B]                     代理口 BE 逻辑、账本、快照、采样、执行器
│  ├─ client/       [Track C]                     剔除、抑制、幕布 BER、客户端注册
│  ├─ compat/jade/  [Track D]
│  └─ core/         [S2]                          控制器 BE 状态机、同步、命令、接线
├─ src/main/java/ff/mixin/common/  [Track A]   ← freezefactory.common.mixins.json [A]
├─ src/main/java/ff/mixin/client/  [Track C]   ← freezefactory.client.mixins.json [C]
├─ src/main/resources/assets/freezefactory/lang/*.json   [S0 预置全部 key；之后受保护]
├─ src/main/resources/data/freezefactory/tags/block/seal_blacklist.json [S0-MODSCOUT]
├─ src/gametest/java/ff/test/      [S0-TESTS；S0 之后受保护]
└─ src/compatTest/java/ff/compat/  [COMPAT-TESTS；冻结后受保护]
```
- **方块和 BE 类的所有权移交**：S0 创建真实可用的最小实现（能放置、能存储数据、代理口能暴露 9 格缓冲），之后代理口 BE 归 B，控制器 BE 归 S2。
- 两个 mixins json 在 S0 阶段就是空列表，并设置 `"required": true` 和 `"injectors": {"defaultRequire": 1}`。
- 并发轨道各自在独立的 git worktree 和分支（`track/A` 等）上工作，用 `invoke_subagent` 时设 `Workspace="share"`。

---

## 4. 工程门禁（把铁律从"提示词"变成"脚本"）

### 4.1 `scripts/accept.sh <GATE>`：唯一的验收入口
GATE ∈ `S0, A, B, C, D, COMPAT-TESTS, S2, COMPAT, FIX-<n>`。脚本按以下顺序执行：
1. **计数器**：读取 `.accept/<GATE>.attempts`（加入 gitignore）。≥2 时**拒绝执行**，输出 `REFUSED` 并生成 `progress/<GATE>-BREAKER.md` 骨架，退出码 3。
2. **完整性校验**：受保护路径相对基准标签必须无差异（`git diff --exit-code <tag> -- <paths>`），否则 FAIL。受保护路径：`scripts/ docs/PLAN.md AGENTS.md src/main/java/ff/api/ src/main/resources/assets/freezefactory/lang/ src/gametest/`；COMPAT-TESTS 冻结后再加上 `src/compatTest/`。
3. **scope-check**：`git diff --name-only <base>...HEAD` 列出的每个文件都必须匹配该 GATE 的允许路径表（§3）。
4. **api-guard**（见 §4.2）和 **stub-guard**（见 §4.3）。
5. 执行该 GATE 对应的命令（§5 各任务的 DoD）。重型命令（gametest、client smoke）先获取 `flock /tmp/ff-heavy.lock`，**全机同一时间最多跑 1 个重型任务**（内存约束）。
6. 生成 `build/accept/<GATE>/summary.json` 和 `excerpt.txt`（§4.4），计数器 +1。
7. 退出码为 0 时：自动执行 `git add -A && git commit -m "gate <GATE> pass" && git tag gate-<GATE>-pass`，**任务到此结束**。

### 4.2 防 API 幻觉
- `.ref/`（gitignore）：存放解压后的 MC + NeoForge 源码和 Jade API 源码。
- `docs/API_ANCHORS.md` 每个条目格式：`FQCN | .ref 相对路径 | 关键签名（逐字拷贝）| 用途`。
- `scripts/anchor-verify.sh`：检查每个条目的 `.ref` 路径确实存在，并且签名字符串能在该文件中 grep 到。
- **import 白名单**：`src/main` 里每一个 `import net.minecraft.*`、`net.neoforged.*`、`snownee.jade.*` 都必须出现在 anchors 中，否则 FAIL。新增 import = 先去 `.ref` 查证，再追加 anchors 条目。
- **禁用模式**（出现即 FAIL）：`IItemHandler`、`ItemStackHandler`、`IFluidHandler`、`IEnergyStorage`、`BakedModel`、`getOrCreateTag`、`CompoundTag` 用于物品、旧式 `@GameTest(` 注解写法、`RenderLevelStageEvent`（除非 anchors 证明它在 26.3 中存在）。具体清单由 S0-ANCHORS 依据真实源码最终确定。

### 4.3 防空壳（stub-guard）
`src/main` 中出现以下内容即 FAIL：`TODO`、`FIXME`、`UnsupportedOperationException`、`NotImplemented`、`// stub`、方法体为空的 `@Override`（白名单需注释说明理由）。
每个实现任务交卷时必须附 `progress/<TASK>-trace.md`：**规格条目号 → 文件:行号**，一一对应。

### 4.4 省 token 的结果格式（所有 Agent 都只读这个）
`summary.json`：
```json
{"gate":"A","attempt":1,"result":"PASS|FAIL|REFUSED","exit":0,"secs":212,
 "tests":{"total":5,"passed":4,"failed":["ff.test.freeze.furnace_frozen"]},
 "first_error":{"type":"...","msg":"...","frames":["≤8 行，优先保留 ff. 帧"]},
 "violations":{"integrity":[],"scope":[],"api":[],"stub":[]},
 "log":"build/accept/A/full.log"}
```
`excerpt.txt`：由脚本确定性提取，≤60 行，内容为首个异常加所有 `Caused by`、全部 Mixin apply 错误、失败测试的断言消息。
**禁止任何 Agent 直接读 full.log**，只有 LOG-TRIAGE 角色可以读（§6）。

### 4.5 客户端启动冒烟：`scripts/smoke-client.sh`
`xvfb-run -s "-screen 0 1280x720x24"` 启动 `runClient`，带 `-Dfreezefactory.smoke=true`。开发期钩子（位于 `ff.client`，由 S0 创建）在主菜单出现后执行 `MixinEnvironment.audit()`，打印 `FF_SMOKE_OK` 并退出。
判定：超时 180 秒未完成 / 没有 `FF_SMOKE_OK` / 出现任何 Mixin 错误 → FAIL。**只看日志，不截图，不做视觉判断。**

---

## 5. 任务分解与依赖（DAG）

### 5.1 波次总览
```mermaid
flowchart LR
  E0[E0 环境] --> SC[S0-SCAFFOLD]
  SC --> AN[S0-ANCHORS]
  SC --> MS[S0-MODSCOUT]
  SC --> GT[S0-GATES]
  AN --> CT[S0-CONTRACT]
  CT --> TS[S0-TESTS]
  GT --> G0{GATE S0}
  TS --> G0
  MS --> G0
  G0 --> A[Track A]
  G0 --> B[Track B]
  G0 --> C[Track C]
  G0 --> D[Track D]
  G0 --> CTT[COMPAT-TESTS]
  A --> S2[S2-INTEGRATE]
  B --> S2
  C --> S2
  D --> S2
  CTT --> S2
  S2 --> CR[COMPAT-RUN]
  S2 --> H[HUMAN 终审]
  CR --> H
```
关键路径：E0 → SCAFFOLD → ANCHORS → CONTRACT → TESTS → GATE S0 → A/B → S2 → COMPAT-RUN → HUMAN。
Wave 1 最多 5 个 Agent 并发写代码。重型验收由 `flock` 自动排队。

### 5.2 任务卡
"模型"一列对应 `invoke_subagent` 的 `Model` 参数，分层规则见 §6。"预算"是墙钟上限，超时即触发 §7.3 的处理。

| ID | 模型 | 依赖 | 允许写入路径 | 交付物 | DoD（唯一过关信号） | 预算 |
|---|---|---|---|---|---|---|
| **E0** | flash_lite | 用户批准 | `~/.local/jdks/`, apt | Temurin 25 安装到用户目录；`sudo apt install xvfb mesa-utils` | `java -version` 输出 25；`xvfb-run glxinfo -B` 显示 OpenGL ≥3.3 | 20m |
| **S0-SCAFFOLD** | flash | E0 | 仓库根、`gradle*`、`src/main/resources/META-INF` | 用官方 MDK 模板创建项目，锁定 §0.2 版本；Jade 设为 `compileOnly` + `localRuntime`；新增 `gametest` 源集和 `gameTestServer` run；建好 §3 目录骨架；`git init`；`gradle.properties` 中 `org.gradle.jvmargs=-Xmx3G` | `./gradlew compileJava` 退出码 0 | 40m |
| **S0-ANCHORS** | flash | SCAFFOLD | `.ref/`, `docs/API_ANCHORS.md`, 禁用清单 | 解压源码；为 §2 涉及的**每个**概念查到真实类和方法（至少包括：ResourceHandler、ItemResource、Transaction、Capabilities.Item.BLOCK、invalidateCapabilities、AttachmentType 及其 sync、LevelChunk 的 ticker wrapper/rebind/updateBlockEntityTicker、LevelTicks 和区块 ticks 容器、随机刻入口、animateTick、BlockEntityRenderer/RenderState/SubmitNodeCollector、描边事件、SectionCompiler 或同类、HopperBlockEntity 的取放方法、BE 移除副作用回调、BE 存储所用的 ValueInput/ValueOutput、GameTest 注册方式和测试环境、payload 注册、Jade 插件接口）。查不到的概念标注 `NOT FOUND` 并写明候选替代 | `anchor-verify.sh` 退出码 0，且每个概念都有条目或 NOT FOUND 标注 | 60m |
| **S0-MODSCOUT** | flash_lite | SCAFFOLD | `docs/COMPAT_MODS.md`, 黑名单 tag | 在 Modrinth **和** CurseForge 上复核 §8 模组的 26.3 NeoForge 版本和 Maven 坐标（Modrinth Maven / cursemaven）；核实黑名单方块 ID | 文件中每行都有：版本、坐标、渠道（release/beta/alpha）、核实日期 | 30m |
| **S0-GATES** | flash | SCAFFOLD | `scripts/` | 按 §4 写好 accept / scope-check / api-guard / stub-guard / anchor-verify / smoke-client / excerpt / status 脚本，并附脚本自测 `scripts/selftest.sh`（构造违规场景，验证各脚本确实能拦住） | `scripts/selftest.sh` 退出码 0 | 60m |
| **S0-CONTRACT** | **Coordinator 本人** | ANCHORS | `ff/api/`, `ff/registry/`, 方块和 BE 最小实现, lang, 两个 mixins json, smoke 钩子 | §2 中所有 `ff.api.*` 类型：`SealState`、`RejectReason`、`SealBox`（AABB + 控制器/端口坐标）、`Recipe`、`SealQuery`（isIsolated/isFrozen/boxAt）、`SealControl`（audit/isolate/freeze/unfreeze/deisolate）、`SamplingService`、`BlackBoxExecutor`、`ThroughputView`、`ClientSealView`、`FFConfig`，以及一个服务定位器 `FFServices`（由 S2 接线） | `./gradlew compileJava` 退出码 0 | 45m |
| **S0-TESTS** | pro（**独立会话**，不得兼任任何实现任务） | CONTRACT | `src/gametest/` | 按 §5.3 编写 A、B、S2 的全部验收测试。此时只依赖接口，**允许全红**。另外生成一个空白测试结构（用 `/test create` 或 anchors 确认的方式），测试场景全部用代码 `setBlock` 搭建 | `compileGametestJava` 退出码 0；`runGameTestServer` 能启动并列出全部测试名 | 60m |
| **GATE S0** | flash_lite | 以上全部 | — | 执行 `accept.sh S0`：compile + selftest + anchor-verify + smoke-client（此时 Mixin 列表为空） | 退出码 0 → 打标签 `stage0` | 15m |
| **Track A** | pro | stage0 | `ff/server/`, `ff/mixin/common/`, common mixins json | §2.1、§2.3、§2.4 | `accept.sh A`：gametest 过滤到 `ff.test.server.*` 全绿 | 150m |
| **Track B** | pro | stage0 | `ff/profiling/` | §2.5 | `accept.sh B`：`ff.test.profiling.*` 全绿 | 150m |
| **Track C** | pro | stage0 | `ff/client/`, `ff/mixin/client/`, client mixins json | §2.6 | `accept.sh C`：compile + smoke-client 通过 → **立即停手** | 120m |
| **Track D** | flash | stage0 | `ff/compat/jade/` | §2.7 | `accept.sh D`：compile + smoke-client（带 Jade）通过，且日志中有 `FF_JADE_PLUGIN_OK` | 60m |
| **COMPAT-TESTS** | pro（独立会话） | stage0 | `src/compatTest/`, `compatGameTestServer` run 配置 | 按 §8 为每个 AUTO 场景编写测试：用注册表 ID 字符串放置方块，`ModList.isLoaded` 不满足时跳过；MANUAL 场景写进 `docs/HUMAN_CHECKLIST.md` | `compileCompatTestJava` 退出码 0 → 打标签 `compat-tests-frozen` | 90m |
| **S2-INTEGRATE** | pro | A,B,C,D,CTT | 合并各分支；`ff/core/`, `ff/registry/`, 代理口与控制器的接线 | §2.8 | `accept.sh S2`：全部 gametest（A+B+E2E）绿 + smoke-client 绿 | 150m |
| **COMPAT-RUN** | flash_lite | S2 | `build/accept/COMPAT/` | 逐个模组运行 `scripts/compat.sh <mod>`（**每次只加载一个模组**，外加原版基线一轮），填写结果矩阵 | 矩阵每一格都有判定（见 §8.3） | 60m |
| **FIX-n** | pro | COMPAT-RUN/HUMAN 的失败项 | 由 Coordinator 在任务卡中逐条列出 | 修复单个失败项 | 对应的单个 gate 通过 | 60m |
| **HUMAN** | 用户 | S2 | — | 执行 §10 清单 | 用户签字 | — |

### 5.3 验收测试清单（S0-TESTS 编写，之后只读）
**测试场景的通用约束**：结构尺寸 24×8×24。测试代码在结构内部挑选一个**完全落在单一区块内**的子区域放置盒子，防止因为结构恰好跨区块导致随机失败。测试一律通过 `FFConfig` 覆盖为测试值。

- `server.furnace_frozen`：搭建 熔炉 + 上方漏斗喂矿和煤 + 盒子。熔炉开始烧炼后调用 `SealControl.freeze`，等待 60 gt，断言熔炉 BE 的序列化快照与漏斗内物品数**完全不变**；解封后等待 20 gt，断言熔炉的烧炼进度发生了变化。
- `server.ticker_cold_path`：冻结后断言 `SealQuery.isFrozen(pos)` 为真，且该 BE 的 ticker 已被替换（通过 SealQuery 的白盒接口检查）。
- `server.scheduled_ticks_preserved`：盒内放一个待流动的水源，冻结 40 gt 期间水不流动；解封后 20 gt 内水开始流动。
- `server.isolation_blocks_external`：盒外漏斗指向盒内箱子，隔离开启后 40 gt 内没有任何物品转移；盒内漏斗到盒内箱子的转移在预热期（只隔离、不冻结）照常进行。
- `server.protection`：活塞推向盒内方块的动作被取消；在盒边引爆 TNT，盒内方块完好。
- `server.audit_leak`：盒外漏斗直接指向盒内熔炉 → `audit` 返回 `BOUNDARY_LEAK`，且附带的坐标正确。
- `server.box_validation`：17 格长、跨区块、端口不在表面、端口数量不对，四种情况各自返回对应的原因码。
- `profiling.recipe_positive`：漏斗喂料的高炉产线，跑完整个采样流程，得到的配方约为 `1 铁矿 + 1/8 煤 → 1 铁锭 / 100gt`，允许误差为测试 tolerance。
- `profiling.recipe_negative_prestuffed`：高炉输出槽预先塞满铁锭，外部不喂矿 → `NO_NET_OUTPUT`。
- `profiling.executor_atomic`：手工设定一个配方，测三种情况：①输入不足 → 两个代理口都不变；②输出已满 → 回滚，输入完好；③正常运行 N 个周期 → 扣料和产出的数量精确等于累计目标。
- `profiling.ledger_counts`：往 input_port 插入 k 个物品，推进盒内后 `In` 恰好等于 k；output_port 同理。
- `e2e.full_flow`（S2）：激活 → 自动走完 PREWARM 和 SAMPLING → 进入 SEALED → 持续喂料 T tick，output_port 累计产出落在 `配方 × T ±(1+tol)` 范围内，且盒内熔炉的快照不变。
- `e2e.bypass_rejected`（S2）：盒外漏斗绕过代理口直接接到盒内 → 激活结果为 `REJECTED(BOUNDARY_LEAK)`。
- `e2e.controller_removed`（S2）：SEALED 状态下用 `/setblock` 移除控制器 → 解封，ticker 恢复，熔炉在 20 gt 内恢复工作。
- `e2e.dangling_reconcile`（S2）：直接写入一个没有对应控制器的 attachment 登记项，再触发 reconcile → 自动解封。

---

## 6. 模型分层与角色（省 token 的核心）

| 层 | `Model` 参数 | 角色 | 只做什么 | 禁止做什么 |
|---|---|---|---|---|
| T0 | 主会话（inherit） | **Coordinator** | 写 S0-CONTRACT；按模板发任务卡；读 `summary.json`、熔断简报、`git diff --stat`；对熔断做裁决；合并决策；审批 CR | 跑任何测试；读 full.log；读整段代码 diff（如需审查，派 REVIEWER 去做）；亲自修 bug |
| T1 | `pro` | IMPL（A/B/C/S2/FIX）、TEST-AUTHOR（S0-TESTS/COMPAT-TESTS） | 按任务卡写真实现或验收测试 | 越出自己的路径；改受保护文件；第 3 次调用 accept |
| T2 | `flash` | SCAFFOLD、ANCHORS、GATES、Track D、REVIEWER | 机械但需要一定准确度的工作；REVIEWER 负责核对 trace.md 里的每一行是否真实存在且不是空壳 | 做设计决策 |
| T3 | `flash_lite` | E0、MODSCOUT、GATE-RUNNER、COMPAT-RUN、LOG-TRIAGE、MONITOR | 跑脚本并原样回报 summary；LOG-TRIAGE 读 full.log，输出 ≤30 行定位（文件:行 + 疑似原因）；MONITOR 定时运行 `scripts/status.sh`，只在异常时报告 | 改代码 |

**规则：**
1. 任何"跑一下看看"的动作都交给 T3，或由 T1 自己调用 accept.sh 只读 summary。T0 永远不跑测试。
2. IMPL 和 TEST-AUTHOR 必须是不同的会话（防止为了过测试而改测试）。
3. Coordinator 每次派活都使用附录 A 的模板，并在任务卡中**原文引用**相关的 §2 条款。Worker 不需要、也不应该通读整份 PLAN。

---

## 7. 防跑偏与防卡死机制

### 7.1 开工仪式（每个 Worker 的第一个动作）
在 `progress/<TASK>.md` 写下（≤10 行）：DoD 命令、允许路径、要实现的规格条目号、预算。写不出来就说明任务卡不清楚，立即回问 Coordinator，**不要猜**。

### 7.2 进度心跳
每完成一个规格条目，就在进度卡追加一行：`[时间] §x.y done → 文件:行`。MONITOR（T3）每 15 分钟检查一次：进度卡超过 30 分钟没有更新 → 提醒该 Worker；超过 60 分钟 → 上报 Coordinator。

### 7.3 熔断阶梯
| 触发条件 | 动作 |
|---|---|
| 开发循环（`compileJava` 等）里**同一错误签名**连续出现 3 次 | 停止修改，去 `.ref` 查真值，更新 anchors 后再试一次；仍然失败 → 写熔断简报 |
| `accept.sh` 第 2 次失败 | 脚本拒绝第 3 次执行。Worker **只输出**熔断简报（附录 B），然后停止 |
| 超出墙钟预算 | 写熔断简报 |
| 需要修改受保护文件或契约 | 停止，提交 CR（§9.4） |

**Coordinator 的裁决选项（只能五选一，不准展开长篇讨论）**：①采用该项的预批准降级（F-A1/F-A2/F-C1/F-S1/§9.3）；②缩小范围（把条目移到 IDEAS）；③派 LOG-TRIAGE 深挖，并给 Worker 追加 1 次 accept 机会（同一个 gate 最多追加 1 次）；④改派更强的模型；⑤上报用户。

### 7.4 跑偏检测（全部由脚本执行，不依赖 Agent 自觉）
scope-check（写了不该写的文件）、integrity（改了测试或契约）、api-guard（用了不存在或旧版的 API）、stub-guard（空壳代码）、trace.md + REVIEWER（功能是否真的实现）、IDEAS.md（新想法有去处，不会被偷偷塞进实现）。

### 7.5 过关即锁
gate 通过后脚本自动 commit 并打标签。之后该轨道路径上出现的任何改动都必须通过 FIX 任务卡进行。**禁止"再跑一遍确认一下"，禁止"顺手重构"。**

---

## 8. 第三方模组兼容矩阵（26.3 NeoForge，2026-11-12 Modrinth 实查）

### 8.1 可用模组
| 模组 | 版本（渠道） | 场景 | 预期 | 方式 |
|---|---|---|---|---|
| Pipez | 1.2.33（beta） | P1：盒内用管道连接熔炉组，外部用管道接入代理口 | ACCEPT，吞吐在误差内 | AUTO |
| Pipez | 同上 | P2：管道跨越边界直接接到盒内机器 | REJECTED(BOUNDARY_LEAK) | AUTO |
| Sophisticated Storage | 26.3-1.5.131（release） | 盒内箱子带压缩升级（9 铁锭 → 1 铁块） | ACCEPT，配方 9:1 | MANUAL（升级需要交互配置） |
| Easy Villagers | 已上架（release） | 盒内村民农夫方块（无输入的产出型产线） | ACCEPT，配方只有产出 | MANUAL |
| Trash Cans | 1.1.2a（release） | 盒内垃圾桶（只吃不吐） | 允许，或 NO_NET_OUTPUT（二者都可接受，记录实际行为） | AUTO |
| Powah | 9.0.0（alpha） | 盒内用火力发电机烧煤，供能给充能球，产出充能钢 | ACCEPT（能量在盒内自给自足） | MANUAL |
| Powah | 同上 | FE 线缆跨越边界 | REJECTED(BOUNDARY_LEAK) | AUTO |
| AE2 | 26.3.1（alpha） | 盒内小型 ME 网络 + 压印器 | 探索性：不崩溃、不刷物品、解封后网络恢复 | MANUAL |
| CC: Tweaked | 1.121.0（beta） | 盒内计算机 | REJECTED(BLACKLISTED_BLOCK) | AUTO |
| Chunk Loaders | 1.2.9（release） | 盒内区块加载器 | REJECTED(BLACKLISTED_BLOCK) | AUTO |
| Additional Enchanted Miner | 26.30.166（release） | 盒内采石机 | REJECTED(BLACKLISTED_BLOCK) | AUTO |
| Copper Hopper / Hopper Gadgetry / Simple Copper Pipes | 已上架 | 物流变体，同 P1/P2 | 同 P1/P2 | AUTO（由 MODSCOUT 选其中一个） |
| Alternate Current | 已上架 | 与红石性能模组共存 | 不崩溃，盒内红石被冻结 | AUTO |
| Sodium | 0.9.3-beta.5 | 客户端降级 | 只有幕布，没有内部剔除，不崩溃 | 人工 |
| spark | 1.10.187 | 压测工具 | — | 人工 |

### 8.2 尚无 26.3 版本（Modrinth）
Mekanism、Create、Immersive Engineering、Modern Industrialization、Industrial Foregoing、Thermal、Functional Storage、Refined Storage、Oritech、Actually Additions、Iron Furnaces。由 S0-MODSCOUT 去 CurseForge 复核，有版本的就追加为可选行。

### 8.3 判定口径（COMPAT-RUN 用）
`PASS`（符合预期）/ `FF_FAULT`（异常栈中出现 `dev.jackmeds.freezefactory` 帧，或出现刷物品、吞物品）/ `MOD_SELF_CRASH`（只加载该模组、不加 FF 时同样崩溃 → 剔除出矩阵）/ `SKIP`（版本缺失）。只有 `FF_FAULT` 会生成 FIX 任务。

---

## 9. 风险、降级与变更

### 9.1 资源约束
同一时间最多 1 个重型进程（flock）；每个 Gradle 进程 `-Xmx3G`；Wave 1 写代码阶段不受限制。

### 9.2 已知风险
| 风险 | 缓解 |
|---|---|
| 26.3 API 与记忆不符 | anchors + import 白名单 |
| Mixin 静默失效 | required + defaultRequire + smoke + audit |
| 测试结构跨区块导致随机失败 | 24 格结构 + 测试内自动挑选单区块子区域 |
| GameTest 每 tick 速度慢 | 测试配置缩短窗口；e2e 中 T 取最小可判定值 |
| alpha 模组自身不稳定 | 每次只加载一个模组 + MOD_SELF_CRASH 判定 |

### 9.3 其他预批准降级
- Jade API 不匹配，且两次熔断后仍未解决 → Track D 移出 Demo（它不在关键路径上）。
- xvfb 下 GL 不可用 → C 和 D 退回到只验编译，相应项目加入人工清单。
- 空白测试结构生成困难 → 用 `gameTestServer` 执行 `/test create` 生成一次，然后提交到仓库。

### 9.4 CR 流程
Worker 在 `docs/cr/CR-<n>.md` 写清：问题、证据（anchors 条目）、方案、受影响的轨道。Coordinator 批准后：修改契约 → 打 `stage0-crN` 标签 → 通知受影响轨道 rebase。**每个契约文件最多发起 2 个 CR**，超过就上报用户。

---

## 10. 人类终审清单（HUMAN）
1. `runClient`，创建超平坦世界，执行 `/freezefactory bench 16`（生成 16 个盒子，约 2000 个 BE）。
2. **封存前**记录：`/tick query` 的 MSPT 平均值和 P95；`/spark profiler --timeout 30` 中 `tickBlockEntities` 的占比；F3 中的帧时间。
3. 逐个激活控制器，等待进入 SEALED，再记录一次同样的指标。
4. 视觉检查：6 面幕布无破面；盒内机器不可见、没有烟雾粒子、没有描边穿透；准星指向盒子时 Jade 显示 3 行信息；人为制造一处边界泄漏，确认 Jade 和聊天栏显示了原因和坐标。
5. 功能检查：输出口持续出货，速率与 Jade 显示一致；敲碎控制器后，熔炉恢复工作，库存完全没有损失；保存并退出，重新进入，封存状态保持不变。
6. 装上 Sodium 再进一次：只看到幕布，不崩溃。
7. 执行 `docs/HUMAN_CHECKLIST.md` 中的 MANUAL 兼容场景。
**通过标准**：MSPT 中 BE 部分显著下降，且第 4、5 两项全部正常。

---

## 附录 A：任务卡模板（Coordinator 派活时使用）
```
任务: <ID>    模型: <tier>    工作区: <worktree/branch>
目标: <一句话>
规格（原文引用）: §x.y ... （直接粘贴条款原文）
允许写入: <路径列表>      禁止: 受保护路径；§1.3 Non-Goals
DoD: scripts/accept.sh <GATE>  —— 退出码 0 即结束，不准再跑
预算: <分钟>    熔断: 见 §7.3
先做: 写 progress/<ID>.md 开工卡；查 docs/API_ANCHORS.md
交付: trace.md + summary.json 路径；不准写总结长文
```

## 附录 B：熔断简报模板（≤40 行）
```
任务/GATE: ...   attempt: 2/2   结果: FAIL
1. 失败现象（来自 summary.first_error，≤5 行）
2. 对照真值：我调用的签名 vs .ref 中的真实签名（文件:行）
3. 已尝试的两种修法，以及各自失败的原因（各 ≤3 行）
4. 我的判断：根因属于 [API 不符 / 规格矛盾 / 环境问题 / 测试缺陷]
5. 建议从 §7.3 的裁决选项中选择第 _ 项，理由 ≤2 行
```
