# Box It Up (BIU)

**Zero-Config Silent Optimization, Transactional Factory Freezing & Player Blueprints for Minecraft 26.3 (NeoForge)**

> *Box your mega-factories or optimize your base automatically — keep exact long-run vanilla item throughput while cutting up to **66.4% of factory server tick time (3.0x faster)**.*

*(Note: Retains internal mod ID `freezefactory` for full backwards compatibility with saves and addons.)*

---

## Core Systems

### 1. Zero-Config Silent Mode (Works Automatically!)
Just drop **Box It Up** into your mods folder and play — **no setup blocks needed**:
- **L1 Idle / Full Sleep**: Hoppers, furnaces, blast furnaces, smokers, and vanilla containers sitting idle or output-blocked automatically enter cold-path sleep (`FrozenTicker`). Any dropped item, neighbor update, block break/place, piston, or redstone change wakes them instantly.
- **L2 Single & Small Cluster Virtualization**: Steadily smelting furnaces and compact multi-block chains (`2–16` connected blocks) with external input/output chests transition silently into exact virtual execution — **with zero visual walls** obstructing your build.
- **Instant Lossless Wake-on-Touch**: Open a GUI or right-click any silent machine and BIU catches up exact burn/cook progress and restores its native vanilla ticker on the exact same tick.
- **Per-Block Exemption**: Sneak-right-click any block with the **Seal Diagnostic Wrench** to exempt it permanently from silent optimization.

### 2. Manual Seal Boxes (16×16×16 Transactional Black Boxes)
For large high-throughput lines, build a **Seal Box** with one **Box Controller**, one **Proxy Input Port**, and one **Proxy Output Port** inside a single chunk:
1. Hold any BIU block to preview the envelope AABB, chunk borders, and 3D port direction arrows.
2. Point both ports **into** the production line (no external hopper/pipe/comparator leaks across boundaries).
3. Right-click the **Box Controller** (or send a redstone pulse): BIU runs **Audit → Prewarm → Dual-Window Conservation Sampling → Sealed**.
4. While **Sealed**, every interior block entity sleeps in cold storage and items flow deterministically every `pollTicks` via cumulative integer targets inside atomic `Transaction.openRoot()` commits. Zero bursts, zero dupes, lossless unseal on demand.

### 3. Player Blueprints, Packaged Factories & Factory Assemblers (`v0.2.0`)
- **Factory Blueprint (`freezefactory:blueprint`)**: Right-click a `SEALED` controller with a blank blueprint to imprint a `1:1` structural snapshot, BOM, and verified recipe. Duplicate losslessly (`1× Imprinted + 1× Blank → 2× Imprinted`). Hold near an unsealed controller to project a 4-way rotatable 3D build ghost (`[R]` or `Sneak+Scroll`) and right-click to recognize & seal directly without re-sampling.
- **Packaged Factory (`freezefactory:packaged_factory`)**: Right-click a `SEALED` controller with an empty box to losslessly pack real blocks, full upgraded block-entity metadata, port buffers, and recipe without duplication. Hold the boxed item for a 4-way rotatable 3D holographic preview (cross-chunk or obstructed cells highlight red) and right-click to deploy directly into `SEALED`.
- **Factory Assembler (`freezefactory:assembler`)**: Insert an imprinted or preset blueprint to project a 3D build ghost; exposes a smart-whitelist `ResourceHandler<ItemResource>` accepting only missing BOM items while **Jade** shows a live `ProgressView` bar and missing list. **Sneak-right-click with the Seal Diagnostic Wrench** to toggle **In-Place Deploy** vs **Boxed Output**.
- **Tier 1–3 Anti-Exploit**:
  - **Tier 1**: Strips container inventories and vanilla transient runtime keys so standard machines blueprint cleanly.
  - **Tier 2**: Diffs boxed BEs against fresh default BEs + `#freezefactory:blueprint_blacklist` (with `#freezefactory:blueprint_whitelist` override); blocks upgraded/customized machines from blueprint cloning and prompts using a lossless **Packaged Factory**.
  - **Tier 3**: Server-authoritative datapack templates override client tampering and support `allow_unseal_to_blocks: false`.

### 4. Datapacks, `ResourceChannelRegistry` SPI & KubeJS (`v0.2.0`)
- Hot-reload custom multi-recipe multiblocks from `data/<namespace>/freezefactory/multiblocks/<id>.json` via `/reload` with 3D `pattern` + `key` (`#tag` & state properties), 4-way rotation matching, and deterministic `MultiRecipeExecutor` under `Transaction.openRoot()`.
- Extensible `ResourceChannelRegistry` SPI implementing `freezefactory:item` while reserving `freezefactory:fluid` and `freezefactory:energy` schema/slots.
- Isolated KubeJS soft-dependency bridge (`KubeJSMultiblockEvent`, `KubeJSBridge`, `KubeJSMultiblockProvider`) + `/biu blueprint export <id>` JSON exporter.

---

## 6 Selectable Seal Display Styles

Sneak-right-click a **Box Controller** with the **Seal Diagnostic Wrench** (or run `/biu style <mode>`) to pick how a sealed factory looks:

1. **Time-Freeze Grayscale** *(Default)* — Desaturates every machine inside into cold frosted silver-gray stasis with subtle corner brackets while stopping all animations and particles.
2. **Connected Armored Shell (CTM)** — Wraps the box in a 4×4 connected alloy shell with copper corners, edge beams, vented roof panels, and 1×1 controller/port cutouts. Culls interior meshes for **maximum client FPS**.
3. **Energy Barrier Field** — Animated scrolling cyan forcefield lattice over visible frozen machines.
4. **Enchantment Glint Field** — Shimmering enchanted overlay across the sealed factory perimeter.
5. **Frosted Crystal Casing** — Translucent connected frosted glass enclosure.
6. **Minimal Corner Brackets** — Lightweight glowing corner outlines for zero visual intrusion.

---

## Proven Server Performance (-66.4% MSPT)

Tested on **Minecraft 26.3 / NeoForge 26.3.0.103** (`Java 25.0.5`, `Intel Core i9-9900 @ 3.10 GHz`) across **1 to 36** standard 24-furnace factories (**171 to 6,156 active factory block entities**):

| Scale | Factory BEs | Frozen BEs | Vanilla Avg MSPT | BIU Sealed Avg MSPT | Reduction |
|---:|---:|---:|---:|---:|---:|
| 1 box | 171 | 168 | 0.600 ms | 0.308 ms | **-48.6%** |
| 8 boxes | 1,368 | 1,344 | 1.342 ms | 0.511 ms | **-61.9%** |
| 16 boxes | 2,736 | 2,688 | 1.726 ms | 0.540 ms | **-68.7%** |
| 24 boxes | 4,104 | 4,032 | 2.307 ms | 0.741 ms | **-67.9%** |
| 36 boxes | 6,156 | 6,048 | 2.948 ms | 0.990 ms | **-66.4% (3.0x faster)** |

---

## Craftable Items & Tool Highlights

- **Box Controller** (`5× Iron Ingot + 1× Comparator + 2× Redstone + 1× Copper Block`)
- **Proxy Input Port** (`2× Iron Ingot + 1× Hopper + 1× Copper Ingot + 1× Redstone`)
- **Proxy Output Port** (`2× Iron Ingot + 1× Hopper + 1× Copper Ingot + 1× Redstone`)
- **Factory Assembler** (`4× Iron Ingot + 1× Comparator + 2× Redstone + 1× Crafting Table + 1× Copper Block`)
- **Factory Blueprint** (`5× Paper + 2× Lapis Lazuli + 1× Copper Ingot + 1× Redstone`) · Duplication: `1× Imprinted + 1× Blank → 2× Imprinted`
- **Packaged Factory** (`3× Iron Ingot + 4× Copper Ingot + 1× Barrel + 1× Glass`)
- **Seal Diagnostic Wrench** (`2× Iron Ingot + 2× Copper Ingot + 1× Redstone`):
  - **Hold**: Thermal overlay highlighting L1 (cyan), L2 (pulsing green), and Exempt (gold) nodes.
  - **Right-click port**: Rotate inner facing (locked once sealed).
  - **Sneak-right-click controller**: Cycle all 6 seal visual styles.
  - **Right-click / Sneak-right-click assembler**: Inspect BOM status or toggle `In-Place Deploy` vs `Boxed Output`.
  - **Right-click / Sneak-right-click machine**: Inspect live state or toggle silent exemption.
- **Rotation Keybind**: `[R]` or `Sneak+Scroll` rotates Blueprint and Packaged Factory 3D previews.

---

## Commands & Mod Support

- `/biu blueprint export <id>` (alias `/freezefactory`) — Export a sealed box, held blueprint, or loaded template to `config/freezefactory/exported_blueprints/<id>.json`.
- `/biu bench <1-64>` — Spawn benchmark boxes for testing MSPT locally.
- `/biu style <monochrome|armored|barrier|glint|frost|minimal>` — Switch seal display style globally.
- `/biu silent status` / `/biu silent wakeall` / `/biu unsealall` — Server admin controls.
- **Jade Integration**: Optional HUD on controllers, ports, silent nodes, and Factory Assemblers (live BOM progress bar & missing items).
- **KubeJS Integration**: Optional isolated bridge for script-authored multiblocks.
- **153 Passing GameTests & 28 Verified Tech/Storage/Logistics Mods**: Pipez, Powah, Mekanism, AE2, Ender IO, XNet, Integrated Tunnels, Sophisticated Storage, Storage Drawers, Tom's Simple Storage, Easy Villagers, CC: Tweaked, RFtools, Entangled, Tesseract, and more.
