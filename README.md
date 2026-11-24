# FreezeFactory

FreezeFactory is a **performance mod** for Minecraft 26.3 (NeoForge). It provides **two complementary optimization modes**:

1. **Zero-Config Silent Auto-Takeover (`silent.enabled = true` by default)**: install and play without placing any mod blocks. The engine automatically sleeps idle/full machines (**L1**) and virtualizes steady running furnaces or small connected production clusters (**L2**) in the background, keeping machines visually unobstructed and waking them losslessly on the same tick you touch or modify them.
2. **Manual Seal Box**: enclose a larger steady-state factory (up to 16×16×16 in a single chunk) using a Controller and two Proxy Ports. After audit, prewarm, and dual-window conservation sampling, all interior block entity tickers sleep under an armored curtain while the black box executes exact cumulative-target item throughput.

- Purely performance-focused: no new ores, fuels, or resource multiplication; zero FE or upkeep cost.
- Unsealing or waking (by interacting, wrench, breaking controller, piston, `/freezefactory wakeall`, `/freezefactory unsealall`, or world reload) preserves exact state and loses nothing.

---

## Mode 1: Silent Auto-Takeover (Zero-Config)

Once enabled (default in gameplay), FreezeFactory periodically scans loaded chunks in the background (`scanIntervalTicks = 40`):

- **L1 — Idle / Full Ticker Sleep (`L1_IDLE_SLEEP`)**: idle/full hoppers, furnaces, smokers, blast furnaces, and container block entities that show zero state/inventory/neighbor/drop delta for `idleThresholdTicks` (100 ticks) have their `BlockEntityTicker` swapped to cold-path `FrozenTicker` while keeping block appearance untouched. Any neighbor change, entity drop above a hopper, or probe change wakes them immediately.
- **L2-A — Single Furnace Stepped Virtualization (`L2_ACTIVE_VIRTUAL`)**: steadily smelting vanilla furnaces, blast furnaces, and smokers (`activeObserveTicks = 60`) have their native ticker replaced by exact `O(completions)` stepped virtualization (`SilentVirtualKernels`), tracking fuel/burn/cook progress and updating lit block state cleanly. Opening or interacting with the furnace catches up exact ticks before restoring the native ticker in the same tick.
- **L2-B — Small Connected Cluster Virtualization (`L2_ACTIVE_VIRTUAL`)**: small connected production chains (2 to `maxClusterSize = 16` block entities in a single chunk, excluding controllers/ports) that draw from and output into adjacent external containers are sampled over two conservation windows (`silentWindowTicks = 200`, `silentMinCount = 2`), then frozen and driven atomically with cumulative targets. External container disturbance, starvation, fullness, or player touch wakes the cluster cleanly.
- **Manual Priority & Per-Block Exemption**: any machine covered by a manual Seal Box (`PREWARM`/`SAMPLING`/`SEALED`) immediately wakes from silent mode and yields to the box. Sneak-right-clicking any block with the **Seal Diagnostic Wrench** toggles persistent chunk exemption (`EXEMPT`).

---

## Mode 2: Manual Seal Box

### Blocks, Items & Crafting Recipes

Every block and item has a survival recipe (and is listed in the Redstone Blocks creative tab):

| ID | Recipe Ingredients | Role |
|---|---|---|
| `freezefactory:controller` | 5× Iron Ingot, 1× Comparator, 2× Redstone, 1× Block of Copper | Audits, samples, seals, and renders the 6-face armored curtain / laser scanner. |
| `freezefactory:input_port` | 2× Iron Ingot, 1× Hopper, 1× Copper Ingot, 1× Redstone | Proxy input placed on box boundary; `facing` points into the factory. |
| `freezefactory:output_port` | 2× Iron Ingot, 1× Hopper, 1× Copper Ingot, 1× Redstone | Proxy output placed on box boundary; `facing` points into the factory. |
| `freezefactory:seal_wrench` | 2× Iron Ingot, 2× Copper Ingot, 1× Redstone | Diagnostic & tuning wrench (rotates unlocked ports, inspects silent/seal state, toggles silent exemptions, and highlights silent nodes when held). |

All recipes live in `src/main/resources/data/freezefactory/recipe/`.

### Building & Activating a Manual Box

1. Place one `input_port`, one `output_port`, and one `controller` in the same chunk (within ±15 blocks vertically). Holding any of those three blocks renders a throttled holographic AABB preview (plus chunk boundaries and 3D port direction arrows).
2. Ensure both ports face **into** the factory (sneak-right-click empty-handed or right-click with `seal_wrench` while unlocked to rotate) and no external pipe/hopper/comparator leaks across non-port faces.
3. **Right-click the controller** (or apply a redstone rising edge) to run `AUDIT → PREWARM → SAMPLING → SEALED`:
   - `REJECTED`: offending coordinates pulse red in world for 12s and appear in chat + Jade.
   - `PREWARM` / `SAMPLING`: animated laser scanning plane sweeps the envelope while tracking dual conservation windows.
   - `SEALED`: interior tickers freeze behind an armored steel-blue curtain with 1×1 cutouts exposing controller and ports; right-clicking an isolated port refuses rotation (`seal_wrench` included) so steady geometry stays locked.
4. **Sneak-right-click the controller** (or break/move it, or run `/freezefactory unsealall`) to unseal losslessly with a 0.65s reverse blade animation.

### Seal Diagnostic Wrench (`freezefactory:seal_wrench`) Controls

- **Hold in hand**: renders see-through thermal overlays over nearby chunk-synced silent nodes — **cyan-blue** (`L1` sleep), **pulsing green** (`L2` virtualized), and **amber-gold** (`EXEMPT`).
- **Right-click a port**: rotates inner facing (blocked with warning sound/message if owning box is isolated/sealed).
- **Right-click a controller**: triggers inspect/activate/unseal.
- **Right-click any other block**: prints real-time optimization status (Manual Sealed / Silent L1 / Silent L2 cluster size / Exempt / Native) to the action bar.
- **Sneak-right-click any other block**: toggles persistent silent-mode exemption for that block position.

With [Jade](https://modrinth.com/mod/jade) installed, looking at any sealed-box member **or** any silent-optimized node shows live status, throughput per minute (`items/min`), and frozen/cluster count.

---

## Operator Commands (Permission Level 2)

| Command | Effect |
|---|---|
| `/freezefactory bench <n>` | Builds `n` (1–64) 24-furnace benchmark boxes (`~170` block entities per box) in a per-chunk grid at feet level. |
| `/freezefactory unsealall` | Losslessly unseals every non-`INACTIVE` manual box across all loaded chunks/dimensions and wakes all silent nodes. |
| `/freezefactory silent status` | Reports live counts of `L1` sleeping nodes, `L2` active groups/blocks, and `EXEMPT` positions per dimension. |
| `/freezefactory silent wakeall` | Immediately wakes all `L1`/`L2` silent-optimized nodes across all loaded dimensions (with lossless L2 catch-up). |

---

## Screenshots (Real Game Client, 1280×720)

| Scene | Preview | Notes |
|---|---|---|
| Manual Holographic Preview | [`01_manual_preview.png`](docs/screenshots/01_manual_preview.png) | Chunk boundary lines, green AABB envelope, 3D port arrows while holding `controller`. |
| Manual Sampling Scanner | [`02_manual_sampling.png`](docs/screenshots/02_manual_sampling.png) | Cyan laser scanning plane, yellow top indicator, Jade progress & Chinese status. |
| Manual Sealed + Jade | [`03_manual_sealed_jade.png`](docs/screenshots/03_manual_sealed_jade.png) | Seamless riveted armored curtain with 1×1 controller/port cutouts and Jade 3-line telemetry. |
| Silent Mode + Wrench Overlay | [`04_silent_auto_wrench.png`](docs/screenshots/04_silent_auto_wrench.png) | Held `seal_wrench` highlighting L2 green cluster/furnace and L1 blue edge with zero curtain obstruction + Jade throughput. |
| Wake-on-Touch GUI | [`05_silent_wake_gui.png`](docs/screenshots/05_silent_wake_gui.png) | Right-clicking a silently virtualized L2-A furnace wakes it on the same tick and opens the vanilla furnace screen seamlessly. |
| Items & Tooltip | [`06_items_tooltip.png`](docs/screenshots/06_items_tooltip.png) | All 4 mod items in creative hotbar with localized multi-line `seal_wrench` tooltip. |

---

## Error Statement (§2.5.6)

Black-box execution (both manual `SEALED` boxes and silent `L2-B` clusters) uses cumulative integer targets (`floor(rate × elapsed) − already moved`) rather than bursty batches. Long-run expected throughput equals the converged sampling measurement within relative bound `~1 / (sampled count)`. Known accepted deviations: boundary `litTime` fractional fuel inside furnaces at window edges, and uncollected furnace XP while frozen (for L2-A single-furnace virtualization, burn/cook progress and fuel consumption are stepped directly).

---

## Configuration Defaults (`config/freezefactory-local.toml`)

- **`sampling`**: `prewarmTicks` (240), `windowTicks` (400), `minCount` (8), `tolerance` (0.10), `maxStallRatio` (0.02), `maxSamplingTicks` (12000)
- **`executor`**: `pollTicks` (20), `backlogPolls` (1)
- **`silent`**: `enabled` (`true`), `scanIntervalTicks` (40), `idleThresholdTicks` (100), `activeObserveTicks` (60), `silentWindowTicks` (200), `silentMinCount` (2), `wakeCooldownTicks` (200), `maxClusterSize` (16), `l1ProbeTicks` (40)
