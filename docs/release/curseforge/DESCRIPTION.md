# Box It Up (BIU)

**Zero-Config Silent Optimization & Transactional Factory Freezing for Minecraft 26.3 (NeoForge)**

*(Internal mod ID remains `freezefactory` so existing worlds and third-party addons stay 100% compatible.)*

---

## Core Highlights

- **Zero-Config Silent Auto-Takeover (`silent.enabled = true`)**: Drop the mod in and play. BIU automatically detects idle/blocked machines (**L1 Sleep**) and steady single furnaces / small multi-block production lines (**L2 Virtualization**) in the background with zero walls obstructing your build. Touching or modifying any machine catches up exact progress and wakes it natively on the same tick.
- **Manual Factory Seal Boxes (Up to 16×16×16)**: Enclose larger production lines between a **Box Controller**, **Proxy Input Port**, and **Proxy Output Port**. BIU verifies boundaries, isolates external leaks, samples two steady conservation windows, puts interior block entities to sleep, and moves exact item rates every `pollTicks` via atomic `Transaction.openRoot()` commits.
- **6 Selectable Visual Freeze Modes**: Sneak-right-click any **Box Controller** with the **Seal Diagnostic Wrench** (or run `/biu style <mode>`) to switch between:
  1. **Time-Freeze Grayscale** *(Default)* — Desaturates all frozen machines inside into crisp silver-gray stasis.
  2. **Connected Armored Shell (CTM)** — Multi-tile alloy casing with interior mesh culling for maximum client FPS.
  3. **Energy Barrier Field** — Scrolling cyan energy forcefield wrapping visible frozen machines.
  4. **Enchantment Glint Field** — Animated enchanted shimmer across the sealed perimeter.
  5. **Frosted Crystal Casing** — Translucent connected ice-glass casing.
  6. **Minimal Corner Brackets** — Lightweight glowing corner outlines.
- **Real Headless Server Benchmark (`-66.4% MSPT`)**: Measured across 1 to 36 standard 24-furnace factories (`171` to `6,156` factory block entities) on NeoForge 26.3 (`Java 25.0.5`, `i9-9900`): cuts average server tick latency from `2.948 ms` to `0.990 ms` (**3.0x faster**).

---

## Craftable Items & Diagnostic Wrench

- **Box Controller**: 5× Iron Ingot + 1× Comparator + 2× Redstone + 1× Block of Copper
- **Proxy Input Port**: 2× Iron Ingot + 1× Hopper + 1× Copper Ingot + 1× Redstone
- **Proxy Output Port**: 2× Iron Ingot + 1× Hopper + 1× Copper Ingot + 1× Redstone
- **Seal Diagnostic Wrench**: 2× Iron Ingot + 2× Copper Ingot + 1× Redstone
  - Hold to highlight nearby silent nodes (**Blue**: L1 sleep, **Green**: L2 virtualized, **Gold**: Exempt).
  - Right-click ports to rotate facing (locked while sealed).
  - Sneak-right-click controller to cycle 6 seal visual styles.
  - Right-click / Sneak-right-click machines to inspect state or toggle persistent silent exemption.

---

## Commands & Compatibility

- `/biu bench <1-64>` (or `/freezefactory`) — Generate standard 24-furnace benchmark boxes in neighboring chunks.
- `/biu style <monochrome|armored|barrier|glint|frost|minimal>` — Apply a visual freeze style.
- `/biu silent status` / `/biu silent wakeall` / `/biu unsealall` — Global silent and manual controls.
- Optional **Jade** HUD support + verified compatibility across **28 Minecraft 26.3 tech, pipe, storage, and logistics mods**.
