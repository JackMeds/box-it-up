# Box It Up (BIU)

**Zero-Config Silent Optimization & Transactional Factory Freezing for Minecraft 26.3 (NeoForge)**

> *Box your mega-factories or optimize your base automatically — keep exact long-run vanilla item throughput while cutting up to **66.4% of factory server tick time (3.0x faster)**.*

*(Note: Retains internal mod ID `freezefactory` for full backwards compatibility with saves and addons.)*

---

## Two Ways to Optimize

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
- **Seal Diagnostic Wrench** (`2× Iron Ingot + 2× Copper Ingot + 1× Redstone`):
  - **Hold**: See-through thermal overlay highlighting L1 (cyan), L2 (pulsing green), and Exempt (gold) nodes.
  - **Right-click port**: Rotate inner facing (locked automatically once sealed).
  - **Sneak-right-click controller**: Cycle all 6 seal visual styles.
  - **Right-click machine / Sneak-right-click machine**: Inspect live state or toggle silent exemption.

---

## Commands & Mod Support

- `/biu bench <1-64>` (alias `/freezefactory`) — Spawn benchmark boxes for testing MSPT locally.
- `/biu style <monochrome|armored|barrier|glint|frost|minimal>` — Switch seal display style globally.
- `/biu silent status` / `/biu silent wakeall` / `/biu unsealall` — Server admin controls.
- **Jade Integration**: Optional 3-line HUD on controllers, ports, and silent-managed machines.
- **28+ Compatible Tech/Storage Mods Verified**: Pipez, Powah, Mekanism, AE2, Ender IO, XNet, Integrated Tunnels, Refined/Sophisticated Storage, Storage Drawers, Tom's Simple Storage, Easy Villagers, CC: Tweaked, RFtools, Entangled, Tesseract, and more.
