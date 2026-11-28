# Box It Up (BIU)

**Zero-Config Silent Optimization, Transactional Factory Freezing & Player Blueprints for Minecraft 26.3 (NeoForge)**

*(Internal mod ID remains `freezefactory` so existing worlds and third-party addons stay 100% compatible.)*

---

## Core Highlights

- **Zero-Config Silent Auto-Takeover (`silent.enabled = true`)**: Drop the mod in and play. BIU automatically detects idle/blocked machines (**L1 Sleep**) and steady single furnaces / small multi-block production lines (**L2 Virtualization**) in the background with zero walls obstructing your build. Touching or modifying any machine catches up exact progress and wakes it natively on the same tick.
- **Manual Factory Seal Boxes (Up to 16×16×16)**: Enclose larger production lines between a **Box Controller**, **Proxy Input Port**, and **Proxy Output Port**. BIU verifies boundaries, isolates external leaks, samples two steady conservation windows, puts interior block entities to sleep, and moves exact item rates every `pollTicks` via atomic `Transaction.openRoot()` commits.
- **Player Blueprints, Packaged Factories & Assemblers (`v0.2.0`)**:
  - **Factory Blueprint**: Imprint `1:1` snapshots from `SEALED` controllers (container inventories stripped), duplicate losslessly (`1× Imprinted + 1× Blank → 2× Imprinted`), project 4-way rotatable 3D ghosts (`[R]` / `Sneak+Scroll`), and verify & seal manual builds directly.
  - **Packaged Factory**: Losslessly pack and relocate entire `SEALED` factories (preserving upgraded block entities, port buffers, and recipe without duplication) with a 4-way rotatable 3D holographic preview and one-click deploy into `SEALED`.
  - **Factory Assembler**: Insert a blueprint to project a 3D build ghost; exposes a smart-whitelist `ResourceHandler<ItemResource>` accepting only missing BOM items with live **Jade** BOM progress bars (`JadeUI`). Sneak-right-click with the Seal Diagnostic Wrench to toggle **In-Place Deploy** vs **Boxed Output**.
  - **Tier 1–3 Anti-Exploit**: Tier 1 inventory & vanilla transient stripping; Tier 2 default-BE & component diffing + `#freezefactory:blueprint_blacklist` / `#freezefactory:blueprint_whitelist`; Tier 3 server-authoritative datapack templates.
- **Datapacks, `ResourceChannelRegistry` SPI & KubeJS (`v0.2.0`)**:
  - Hot-reloadable `data/<namespace>/freezefactory/multiblocks/<id>.json` with 3D `pattern` + `key`, 4-way rotation matching, deterministic `MultiRecipeExecutor`, active `freezefactory:item` + reserved `fluid`/`energy` channel slots, `/biu blueprint export <id>`, and an isolated KubeJS soft-dependency bridge (`KubeJSMultiblockEvent`, `KubeJSBridge`, `KubeJSMultiblockProvider`).
- **6 Selectable Visual Freeze Modes**: Time-Freeze Grayscale *(Default)*, Connected Armored Shell (CTM), Energy Barrier Field, Enchantment Glint Field, Frosted Crystal Casing, and Minimal Corner Brackets.
- **Real Headless Server Benchmark (`-66.4% MSPT`)**: Measured across 1 to 36 standard 24-furnace factories (`171` to `6,156` factory block entities) on NeoForge 26.3 (`Java 25.0.5`, `i9-9900`): cuts average server tick latency from `2.948 ms` to `0.990 ms` (**3.0x faster**).

---

## Craftable Items & Controls

- **Box Controller**: 5× Iron Ingot + 1× Comparator + 2× Redstone + 1× Block of Copper
- **Proxy Input Port**: 2× Iron Ingot + 1× Hopper + 1× Copper Ingot + 1× Redstone
- **Proxy Output Port**: 2× Iron Ingot + 1× Hopper + 1× Copper Ingot + 1× Redstone
- **Factory Assembler**: 4× Iron Ingot + 1× Comparator + 2× Redstone + 1× Crafting Table + 1× Block of Copper
- **Factory Blueprint**: 5× Paper + 2× Lapis Lazuli + 1× Copper Ingot + 1× Redstone *(Duplication: 1× Imprinted + 1× Blank → 2× Imprinted)*
- **Packaged Factory**: 3× Iron Ingot + 4× Copper Ingot + 1× Barrel + 1× Glass
- **Seal Diagnostic Wrench**: 2× Iron Ingot + 2× Copper Ingot + 1× Redstone
  - Hold to highlight nearby silent nodes (**Blue**: L1 sleep, **Green**: L2 virtualized, **Gold**: Exempt).
  - Right-click ports to rotate facing (locked while sealed).
  - Sneak-right-click controller to cycle 6 seal visual styles.
  - Right-click / Sneak-right-click assembler to inspect BOM status or toggle **In-Place Deploy** vs **Boxed Output**.
  - Right-click / Sneak-right-click machines to inspect state or toggle persistent silent exemption.
- **Preview Rotation**: Press **`[R]`** or **`Sneak + Scroll`** to rotate Blueprint and Packaged Factory 3D ghosts.

---

## Commands & Compatibility

- `/biu blueprint export <id>` (or `/freezefactory`) — Export a sealed box, held blueprint, or loaded template to `config/freezefactory/exported_blueprints/<id>.json`.
- `/biu bench <1-64>` — Generate standard 24-furnace benchmark boxes in neighboring chunks.
- `/biu style <monochrome|armored|barrier|glint|frost|minimal>` — Apply a visual freeze style.
- `/biu silent status` / `/biu silent wakeall` / `/biu unsealall` — Global silent and manual controls.
- Optional **Jade** & **KubeJS** integrations + **153 passing GameTests** & **28 verified Minecraft 26.3 tech, pipe, storage, and logistics mods**.
