<p align="center">
  <img src="docs/release/assets/banner_1920x600.png" alt="Box It Up (BIU) Banner" width="100%"/>
</p>

<h1 align="center">Box It Up (BIU)</h1>

<p align="center">
  <strong>Zero-Config Silent Auto-Takeover, Transactional Factory Freezing &amp; Player Blueprints for Minecraft 26.3 (NeoForge)</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-0.2.0-3B82F6?style=flat-square" alt="Version 0.2.0"/>
  <img src="https://img.shields.io/badge/Minecraft-26.3-4CAF50?style=flat-square" alt="Minecraft 26.3"/>
  <img src="https://img.shields.io/badge/Loader-NeoForge%2026.3.0.103%2B-F97316?style=flat-square" alt="NeoForge"/>
  <img src="https://img.shields.io/badge/License-MIT-38BDF8?style=flat-square" alt="MIT License"/>
  <img src="https://img.shields.io/badge/GameTests-153%20Passing-22C55E?style=flat-square" alt="153 GameTests"/>
  <img src="https://img.shields.io/badge/Mod%20Compat-28%20Verified-22C55E?style=flat-square" alt="28 Verified Mods"/>
  <img src="https://img.shields.io/badge/MSPT%20Reduction--66.4%25%20%40%206%2C156%20BEs-10B981?style=flat-square" alt="MSPT Reduction"/>
</p>

---

**Box It Up (BIU)** (mod ID: `freezefactory` for backwards save & addon compatibility) eliminates server tick lag and client FPS drops from automation factories — **without deleting gameplay, mutating recipes, or breaking item conservation**.

1. **Zero-Config Silent Auto-Takeover (Enabled Out of the Box)**: Install and play. BIU automatically sleeps idle/full machines (**L1**) and virtualizes steady running furnaces and small production chains (**L2**). Everything looks untouched in-world, and touching or modifying any machine wakes it seamlessly on the exact same tick.
2. **Manual Seal Boxes (Up to 16×16×16 per Chunk)**: Enclose any steady-state production line between a **Box Controller**, **Proxy Input Port**, and **Proxy Output Port**. BIU audits boundaries, isolates leaks, samples dual conservation windows, puts interior block entities into cold-path sleep, and renders your choice of **6 distinct visual freeze modes**.
3. **Player Blueprints, Packaged Factories & Factory Assemblers (`v0.2.0`)**: Imprint `1:1` structural blueprints from sealed factories, project 4-way rotatable 3D build ghosts, automate multi-block construction from a Bill of Materials via the smart-whitelist **Factory Assembler**, or move entire upgraded factories losslessly in a **Packaged Factory** — all safeguarded by **Tier 1–3 Anti-Exploit** protection.
4. **Datapacks, Extensible Resource Channels & KubeJS (`v0.2.0`)**: Define hot-reloadable multi-recipe multiblocks in datapacks or KubeJS, export live factories with `/biu blueprint export <id>`, and extend `ResourceChannelRegistry` SPI cleanly.

---

## Performance Scaling Benchmark

Measured headlessly on **Minecraft 26.3 / NeoForge 26.3.0.103** (`Java 25.0.5`, `Intel Core i9-9900 @ 3.10 GHz`) scaling from **1 to 36** standard 24-furnace charcoal factories (`171` to `6,156` active factory block entities, with `ServerTickEvent` nanosecond profiling over 150 measured ticks after 60 warmup ticks per point; raw dataset in [`docs/release/benchmark_data.json`](docs/release/benchmark_data.json)):

<p align="center">
  <img src="docs/release/assets/performance_comparison.png" alt="Server Tick Time Scaling: Vanilla vs Box It Up (BIU)" width="100%"/>
</p>

| Factories | Factory BEs | Frozen BEs | Vanilla Avg MSPT | Vanilla P95 MSPT | BIU Sealed Avg MSPT | BIU Sealed P95 MSPT | MSPT Reduction |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 171 | 168 | 0.600 ms | 0.908 ms | 0.308 ms | 0.512 ms | **-48.6%** |
| 4 | 684 | 672 | 0.762 ms | 0.976 ms | 0.397 ms | 0.630 ms | **-47.8%** |
| 8 | 1,368 | 1,344 | 1.342 ms | 1.752 ms | 0.511 ms | 0.740 ms | **-61.9%** |
| 12 | 2,052 | 2,016 | 1.402 ms | 1.969 ms | 0.543 ms | 0.798 ms | **-61.3%** |
| 16 | 2,736 | 2,688 | 1.726 ms | 2.429 ms | 0.540 ms | 0.773 ms | **-68.7%** |
| 24 | 4,104 | 4,032 | 2.307 ms | 3.162 ms | 0.741 ms | 1.017 ms | **-67.9%** |
| 36 | 6,156 | 6,048 | 2.948 ms | 3.710 ms | 0.990 ms | 1.442 ms | **-66.4% (3.0x faster)** |

---

## Visual Showcase (14 Real-Client 1280×720 Captures)

| 3D Blocks & Diagnostic Wrench | 3D Envelope Preview & Arrows | Laser Sampling Scanner |
|---|---|---|
| ![Blocks](docs/screenshots/01_controller_and_ports.png) | ![Preview](docs/screenshots/02_manual_preview_3d.png) | ![Sampling](docs/screenshots/03_manual_sampling_laser.png) |

### Selectable Seal Display Modes (Cycle with Wrench Sneak+Right-Click or `/biu style`)

| **1. Time-Freeze Grayscale** *(Default)* | **2. Connected Armored Shell (CTM)** *(Max FPS)* |
|---|---|
| ![Monochrome](docs/screenshots/04_style_monochrome.png) | ![Armored](docs/screenshots/05_style_armored_ctm.png) |
| **3. Energy Barrier Field** | **4. Enchantment Glint Field** |
| ![Barrier](docs/screenshots/06_style_barrier_field.png) | ![Glint](docs/screenshots/07_style_glint_overlay.png) |

*(Also includes **5. Frosted Crystal Casing** and **6. Minimal Corner Brackets**.)*

### Zero-Config Silent Mode, Lossless Wake & Full 7-Item Toolkit

| Silent Thermal Overlay + Jade | Wake-on-Touch Native GUI | All 7 BIU Items & Blueprint Tooltip |
|---|---|---|
| ![Silent](docs/screenshots/08_silent_auto_wrench.png) | ![Wake GUI](docs/screenshots/09_silent_wake_gui.png) | ![Items](docs/screenshots/10_items_tooltip.png) |

### Blueprints, Factory Assembler & Packaged Factories (`v0.2.0`)

| Blueprint 3D Build Ghost | Assembler Smart BOM + Jade Progress |
|---|---|
| ![Blueprint Ghost](docs/screenshots/11_blueprint_ghost.png) | ![Assembler Jade](docs/screenshots/12_assembler_ghost_jade.png) |
| **Packaged Factory 3D Hologram (`90°` Rotated)** | **Deployed & Sealed in One Click** |
| ![Packaged Preview](docs/screenshots/13_packaged_factory_preview.png) | ![Packaged Deployed](docs/screenshots/14_packaged_factory_deployed.png) |

---

## How Core Modes Work

### Mode 1: Zero-Config Silent Auto-Takeover (`silent.enabled = true`)
No controller or port placement required. Loaded chunks are scanned periodically (`scanIntervalTicks = 40`):
- **L1 — Idle / Full Sleep (`L1_IDLE_SLEEP`)**: Idle or output-backed hoppers, furnaces, smokers, blast furnaces, and vanilla containers unchanged for `idleThresholdTicks` (100 ticks) have their `BlockEntityTicker` swapped to a cold-path `FrozenTicker`. Neighbor changes, dropped items above hoppers, block breaking/placing, explosions, or pistons wake them immediately.
- **L2-A — Single Furnace Stepped Virtualization (`L2_ACTIVE_VIRTUAL`)**: Steadily smelting furnaces/blast furnaces/smokers (`activeObserveTicks = 60`) jump with `O(completions)` arithmetic while preserving burn times and lit states. Right-clicking or opening the GUI catches up exact fractional progress before restoring the vanilla ticker on the same tick.
- **L2-B — Small Connected Cluster Virtualization**: Connected multi-block chains (2 to `maxClusterSize = 16` block entities in one chunk) fed by adjacent external chests undergo background dual-window conservation sampling (`silentWindowTicks = 200`), then freeze and execute via atomic transactions.
- **Manual Priority & Per-Block Exemption**: Any manual Seal Box automatically wakes silent nodes inside its volume. Sneak-right-clicking any machine with the **Seal Diagnostic Wrench** toggles persistent chunk exemption (`EXEMPT`).

### Mode 2: Manual Seal Boxes & Exact Black-Box Execution
1. Place one **Proxy Input Port**, one **Proxy Output Port**, and one **Box Controller** in the same chunk (up to `16×16×16`). Holding any of them displays a holographic AABB preview, chunk borders, and 3D port direction arrows.
2. Point both ports' inner blue/orange faces **into** the factory (sneak-right-click empty-handed or right-click with wrench while unlocked to rotate).
3. Activate the **Box Controller** by right-clicking or via redstone rising edge (`AUDIT → PREWARM → SAMPLING → SEALED`):
   - **Boundary Audit**: Rejects cross-chunk boxes, >16 edges, entity leaks, blacklisted blocks, or external hopper/pipe/comparator leaks, pulsing offending coordinates red for 12s.
   - **Dual-Window Sampling**: Requires two consecutive steady windows (`prewarmTicks = 240`, `windowTicks = 400`) matching within `tolerance = 0.10`.
   - **Cumulative Black-Box Execution**: Transfers `floor(rate × elapsed) − moved` per resource every `pollTicks = 20` inside an atomic `Transaction.openRoot()`. Zero bursts, zero resource duplication, bounded error `~1 / (sampled count)`.
4. Unseal losslessly at any time via **Sneak-Right-Click** on the controller, removing/moving the controller, or `/biu unsealall`.

---

## Player Blueprints, Packaged Factories & Assemblers (`v0.2.0`)

### 1. Factory Blueprint (`freezefactory:blueprint`)
- **Imprint**: Right-click any `SEALED` **Box Controller** with a blank blueprint to snapshot its `1:1` `BlockState` palette (container inventories stripped), Bill of Materials (BOM), and verified `Recipe` into a `FactoryBlueprintData` component.
- **Lossless Duplication**: Craft **1× Imprinted Blueprint + 1× Blank Blueprint** in any crafting grid (`freezefactory:blueprint_duplicate`) to produce **2× Imprinted Blueprints**.
- **3D Build Ghost & Direct Seal**: Hold an imprinted or preset blueprint near an unsealed controller to project a translucent 3D block ghost (`[R]` or `Sneak+Scroll` rotates 4 ways; missing blocks render cyan, conflicting blocks highlight red). Right-click the unsealed controller once built to match rotation and seal directly without re-sampling.

### 2. Packaged Factory (`freezefactory:packaged_factory`)
- **Lossless Pack**: Right-click any `SEALED` **Box Controller** with an empty **Packaged Factory** to safely thaw, clear drops without duplication, and pack every real block, full block-entity metadata (upgrades, filters, configs), port buffers, and recipe into a single boxed item.
- **Holographic Preview & One-Click Deploy**: Hold a boxed factory and aim at the ground to preview the full 3D hologram (`[R]` or `Sneak+Scroll` rotates 4 ways; cross-chunk or blocked positions highlight red). Right-click to place and restore everything directly into `SEALED` state.

### 3. Factory Assembler (`freezefactory:assembler`)
- **Smart-Whitelist BOM Automation**: Right-click with an imprinted or preset blueprint to project a 3D build ghost behind the assembler. The assembler exposes a smart-whitelist `ResourceHandler<ItemResource>` (compatible with hoppers and pipes) that accepts **only** the remaining missing BOM materials, with **Jade** rendering a live progress bar (`JadeUI`) and missing-item list.
- **Two Output Modes**: **Sneak+Right-Click with the Seal Diagnostic Wrench** to toggle between **In-Place Deploy** (`DEPLOY_IN_PLACE`, constructs & seals directly along the ghost) and **Boxed Output** (`BOX_OUTPUT`, outputs a ready-to-place **Packaged Factory**).
- **Safe Extraction & Redstone Retry**: Sneak-right-click empty-handed to extract the blueprint and refund buffered BOM items; redstone rising edges retry blocked deployments. Exempt from `SilentOptManager` L1 sleep.

### 4. Tier 1–3 Anti-Exploit Protection
- **Tier 1 (Inventory & Transient Stripping)**: Standard vanilla machines (furnaces, blast furnaces, smokers, hoppers, brewing stands, comparators, campfires, chiseled bookshelves) and unconfigured mod blocks have inventories and transient keys stripped so they blueprint cleanly.
- **Tier 2 (Upgraded / Custom BE Guard)**: During blueprint capture, BIU diffs each boxed block entity against a fresh default instance (`saveCustomOnly` + data components) alongside `#freezefactory:blueprint_blacklist`. Machines with custom upgrades, locks, loot tables, or configured slots (such as Crafter `disabled_slots`) are rejected with red coordinate markers and prompted to use an empty **Packaged Factory** instead (overrideable by modpacks via `#freezefactory:blueprint_whitelist`).
- **Tier 3 (Server-Authoritative Templates)**: Datapack/KubeJS presets resolve on the server, overriding client blueprint tampering and honoring `allow_unseal_to_blocks: false`.

---

## Datapacks, `ResourceChannelRegistry` SPI & KubeJS

Modpacks and server owners can define custom multi-recipe multiblocks without touching Java — see the full guide in [`docs/modpacks/DATAPACK_AND_KUBEJS.md`](docs/modpacks/DATAPACK_AND_KUBEJS.md):

- **Hot-Reloadable Datapacks (`/reload`)**: Place JSON definitions under `data/<namespace>/freezefactory/multiblocks/<id>.json` with 3D `pattern` + `key` (exact blocks, `#tag`s, state properties), 4-way horizontal rotation matching, `default_display_style`, `allow_unseal_to_blocks`, and `extra_channels`.
- **Deterministic Multi-Recipe Execution (`MultiRecipeExecutor`)**: Evaluates ordered recipe tables under a single `Transaction.openRoot()` with independent `progressTicks` timers and nested per-cycle rollback safety.
- **Extensible `ResourceChannelRegistry` SPI**: Implements `freezefactory:item` in `v0.2.0` while natively reserving `freezefactory:fluid` and `freezefactory:energy` schema & `ExecutorChannelSlot` hooks for future or addon channels.
- **KubeJS Soft-Dependency Bridge**: Isolated under `compat/kubejs` (`ModList.get().isLoaded("kubejs")` — zero overhead when absent) supporting `KubeJSMultiblockEvent`, `KubeJSBridge`, and `ServiceLoader` SPI `KubeJSMultiblockProvider`.

---

## Blocks, Items, Controls & Crafting Recipes

All items are craftable in Survival and grouped under the **Redstone Blocks** creative tab:

| Item / Block | Registry ID | Crafting Ingredients |
|---|---|---|
| **Box Controller** | `freezefactory:controller` | 5× Iron Ingot, 1× Redstone Comparator, 2× Redstone Dust, 1× Block of Copper |
| **Proxy Input Port** | `freezefactory:input_port` | 2× Iron Ingot, 1× Hopper, 1× Copper Ingot, 1× Redstone Dust |
| **Proxy Output Port** | `freezefactory:output_port` | 2× Iron Ingot, 1× Hopper, 1× Copper Ingot, 1× Redstone Dust |
| **Factory Assembler** | `freezefactory:assembler` | 4× Iron Ingot, 1× Redstone Comparator, 2× Redstone Dust, 1× Crafting Table, 1× Block of Copper |
| **Seal Diagnostic Wrench** | `freezefactory:seal_wrench` | 2× Iron Ingot, 2× Copper Ingot, 1× Redstone Dust |
| **Factory Blueprint** | `freezefactory:blueprint` | 5× Paper, 2× Lapis Lazuli, 1× Copper Ingot, 1× Redstone Dust *(Duplication: 1× Imprinted + 1× Blank → 2× Imprinted)* |
| **Packaged Factory** | `freezefactory:packaged_factory` | 3× Iron Ingot, 4× Copper Ingot, 1× Barrel, 1× Glass |

### Controls & Seal Diagnostic Wrench Actions
- **Rotate Blueprint / Packaged Factory Preview**: Press **`[R]`** (`key.freezefactory.rotate_preview`) or **`Sneak + Mouse Scroll`**.
- **Hold Wrench**: Renders see-through thermal overlays over nearby synced silent nodes (**cyan-blue** L1 sleep, **pulsing green** L2 virtualized, **amber-gold** exempt).
- **Right-Click / Sneak-Right-Click Port**: Rotates inner facing (safely locked once isolated/sealed).
- **Right-Click / Sneak-Right-Click Controller**: Activates/inspects/sneak-unseals; **Sneak-right-click with wrench** cycles through all **6 Seal Visual Styles**.
- **Right-Click / Sneak-Right-Click Assembler with Wrench**: **Right-click** displays missing BOM status; **Sneak-right-click** toggles `In-Place Deploy` vs `Boxed Output`.
- **Right-Click / Sneak-Right-Click Any Machine with Wrench**: Prints live seal/silent status in action bar; **Sneak-right-click** toggles persistent silent exemption.

---

## Commands (Permission Level 2 / Gamemaster)

Both `/biu` and `/freezefactory` root commands support the exact same subcommands:

| Command | Effect |
|---|---|
| `/biu blueprint export <id>` | Exports a targeted/nearby `SEALED` box, held imprinted blueprint, or loaded template to `config/freezefactory/exported_blueprints/<id>.json`. |
| `/biu bench <n>` | Generates `n` (1–64) standard 24-furnace benchmark boxes (`171` factory BEs each) in neighboring chunks. |
| `/biu style <mode>` | Sets default & active seal style (`monochrome`, `armored`, `barrier`, `glint`, `frost`, `minimal`). |
| `/biu unsealall` | Losslessly unseals every non-inactive box across loaded chunks and wakes all silent nodes. |
| `/biu silent status` | Displays counts of L1 sleeping nodes, L2 virtualized clusters/blocks, and exempt positions. |
| `/biu silent wakeall` | Wakes every silent-optimized node across all loaded dimensions with lossless catch-up. |

---

## Mod Compatibility & Automated Verification

Tested with optional **Jade** integration (`26.3.5+neoforge`), optional **KubeJS** soft-dependency bridge, **153** FreezeFactory headless GameTests (**23** baseline + **107** CR-5 Tiers 1–4 + **23** CR-5 Tier 5 adversarial hardening), and **28** frozen active 26.3 tech/storage/logistics mod compatibility suites (`src/compatTest/`):

`pipez`, `copper-hopper`, `trash-cans`, `powah`, `cc-tweaked`, `chunk-loaders`, `additional-enchanted-miner`, `alternate-current`, `mekanism-core`, `mekanism-generators`, `enderio`, `ae2-core`, `energizedpower`, `moderndynamics`, `rftoolspower`, `rftoolsutility`, `rftoolsbuilder`, `xnet`, `integratedtunnels`, `sophisticated-storage`, `storagedrawers`, `toms-storage`, `easy-villagers`, `easy-mob-farm`, `hoppergadgetry`, `simple-copper-pipes`, `tesseract`, `entangled`.

---

## Building & Running Tests

Requires **Java 25** (Mojang's MC 26.3 runtime target):

```bash
# Guard checks & full compilation (main + gametest + compatTest)
scripts/anchor-verify.sh && scripts/api-guard.sh && scripts/stub-guard.sh
./gradlew build compileGametestJava compileCompatTestJava --no-daemon

# Headless GameTest server suite (153 FreezeFactory tests)
FF_TEST_FILTER=all ./gradlew runGameTestServer --no-daemon

# Frozen 28-mod compatibility matrix & Jade client smoke test
scripts/compat.sh all
FF_EXPECT_JADE=1 scripts/smoke-client.sh

# Reproduce MSPT scaling benchmark & chart
scripts/run-benchmark.sh
```

Output mod JAR: `build/libs/freezefactory-0.2.0.jar`

---

## License

Licensed under the [MIT License](LICENSE). Copyright (c) 2026 jackmeds.
