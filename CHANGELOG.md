# Changelog

All notable changes to **Box It Up (BIU)** (`modId`: `freezefactory`) are documented in this file.

## [0.1.0] - 2026-11-24

Initial public release targeting **Minecraft 26.3** and **NeoForge 26.3.0.103+** under the **MIT License**.

### Added
- **Box It Up (BIU) Identity & `/biu` Command**:
  - Public branding as **Box It Up (BIU)** (`icon.png`, MIT license, `/biu` command alias alongside `/freezefactory` for full compatibility).
- **Zero-Config Silent Auto-Takeover Engine (`silent.enabled = true`)**:
  - **L1 Idle / Full Ticker Sleep**: Automatically sleeps static hoppers, furnaces, smokers, blast furnaces, and container block entities with instant wake on neighbor/item/player changes.
  - **L2-A Single Furnace Virtualization**: Stepped `O(completions)` furnace processing with exact fractional catch-up when opened or touched.
  - **L2-B Small Cluster Virtualization**: Background dual-window conservation profiling and atomic transactional execution for small connected chains (`2..16` BEs).
- **6 Selectable Manual Seal Display Styles (`SealDisplayStyle`)**:
  - `MONOCHROME` (*Time-Freeze Grayscale*, default) using dynamic frosted-desaturated block atlas generation (`MonochromeBlockAtlas`).
  - `ARMORED_CTM` (*Connected Armored Shell*) with 4×4 connected corners, beams, alloy panels, vented roof, interior mesh culling, and seal/unseal animations.
  - `BARRIER_FORCEFIELD` (*Energy Barrier Field*), `GLINT_OVERLAY` (*Enchantment Glint Field*), `FROST_SHELL` (*Frosted Crystal Casing*), and `MINIMAL` (*Minimal Corner Brackets*).
  - Cycle styles per controller via **Seal Diagnostic Wrench** Sneak+Right-Click, globally in `freezefactory-local.toml`, or via `/biu style <mode>`.
- **SVG-Mastered 3D Models & Artwork**:
  - Vector SVG source masters (`docs/design/svg/`) and crisp 16×16 textures for 3D recessed **Box Controller**, **Proxy Input Port**, **Proxy Output Port**, and **Seal Diagnostic Wrench**, plus 64×64 CTM/effect sheets, 512×512 icon, and 1920×600 hero banner.
- **Manual Factory Sealing & Tools**:
  - Audit, boundary isolation, leak diagnostics (12s world highlights), dual-window sampling with laser scanner HUD, cumulative black-box item transfer (`Transaction.openRoot`), lossless unseal/reload persistence, optional Jade 3-line HUD integration, and survival crafting recipes.
- **Verification & Benchmark**:
  - 23 core & CR GameTests + client smoke test + 28 verified 26.3 mod compatibility tests + headless MSPT benchmark (-66.4% average MSPT / 3.0x faster at 6,156 factory BEs).
