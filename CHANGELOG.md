# Changelog

All notable changes to **Box It Up (BIU)** (`modId`: `freezefactory`) are documented in this file.

## [0.2.0] - 2026-11-25

Player-authored multiblocks, Blueprints, Packaged Factories, Factory Assemblers, Tier 1–3 anti-exploit protections, and datapack/KubeJS/SPI architecture for **Minecraft 26.3** and **NeoForge 26.3.0.103+**.

### Added
- **Factory Blueprint (`freezefactory:blueprint`)**:
  - Blank blueprint imprints a 1:1 structural snapshot (`BlockState` palette, stripped container inventories, BOM, and verified `Recipe` via `FactoryBlueprintData`) on right-click against any `SEALED` Box Controller.
  - Lossless crafting duplication (`freezefactory:blueprint_duplicate`: 1× Imprinted Blueprint + 1× Blank Blueprint → 2× Imprinted Blueprint).
  - Holding an imprinted or preset blueprint renders a 3D holographic build ghost around nearby unsealed controllers (`Sneak+Scroll` or `[R]` rotates 4 ways); right-clicking an unsealed controller matches 4-way rotation and seals directly without re-sampling.
- **Packaged Factory (`freezefactory:packaged_factory`)**:
  - Empty box right-clicking a `SEALED` controller losslessly packs real blocks, full block-entity data (`PackagedFactoryData`), port buffers, and active recipe without item duplication.
  - Boxed factory renders a 4-way rotatable 3D holographic placement preview (highlighting cross-chunk or blocked cells in red) and deploys directly into `SEALED` on right-click.
- **Factory Assembler (`freezefactory:assembler`)**:
  - Accepts an imprinted or preset blueprint to project a 3D build ghost behind the assembler and exposes a smart-whitelist `ResourceHandler<ItemResource>` accepting only missing BOM materials.
  - **Jade** integration (`JadeUI`) displays mode, blueprint label, BOM progress bar, and missing items; **Seal Diagnostic Wrench** `Sneak+Right-Click` toggles `In-Place Deploy` (`DEPLOY_IN_PLACE`) vs `Boxed Output` (`BOX_OUTPUT`).
  - Redstone rising edge retries blocked deployments; exempt from `SilentOptManager` L1 sleep.
- **Tier 1–3 Anti-Exploit System (`TieredAntiExploit`)**:
  - **Tier 1**: Strips container inventories and vanilla BE transient runtime keys (furnaces, brewing stands, hoppers, comparators, campfires, chiseled bookshelves) so standard machines blueprint cleanly.
  - **Tier 2**: Compares boxed BEs against fresh default BEs (`saveCustomOnly` + components) alongside `#freezefactory:blueprint_blacklist` and `#freezefactory:blueprint_whitelist`; rejects upgraded/customized machines, pulses red diagnostic coordinates, and prompts using an empty Packaged Factory.
  - **Tier 3**: Server-authoritative datapack templates override client tampering and support `allow_unseal_to_blocks: false`.
- **Datapacks, `MultiRecipeExecutor`, `ResourceChannelRegistry` SPI & KubeJS Bridge**:
  - Hot-reloadable `data/<namespace>/freezefactory/multiblocks/<id>.json` (`pattern`, `key`, 4-way rotation matching, `default_display_style`, `allow_unseal_to_blocks`, `extra_channels`, eager `MultiblockDefinition.validate`).
  - `MultiRecipeExecutor` evaluates multi-recipe tables deterministically under `Transaction.openRoot()` with nested per-cycle rollback safety.
  - Extensible `ResourceChannelRegistry` SPI implementing `freezefactory:item` while reserving `freezefactory:fluid` and `freezefactory:energy` schema/slots.
  - `/biu blueprint export <id>` and `/freezefactory blueprint export <id>` commands exporting to `config/freezefactory/exported_blueprints/<id>.json`.
  - Isolated KubeJS soft-dependency bridge (`ModList.get().isLoaded("kubejs")`, `KubeJSMultiblockEvent`, `KubeJSBridge`, `KubeJSMultiblockProvider` SPI) and `docs/modpacks/DATAPACK_AND_KUBEJS.md`.
- **Client Rendering, Assets & Bilingual Localization**:
  - `SubmitCustomGeometryEvent` + `BlockStateModelSet` 3D ghost renderer (`ClientPreviewRenderer`), `RotatePreviewPayload` / `SyncMultiblocksPayload` / `RejectionMarkersPayload`, multi-line tooltips, 11 new SVG/PNG assets (`27` total SVGs), and 100% EN/ZH localization parity (`182` keys in `en_us.json` and `zh_cn.json`).

### Changed & Hardened
- Updated `ControllerBlock.useItemOn` to pass through `SEAL_WRENCH` interactions cleanly; scoped vanilla transient key stripping per BE subclass (preserving `CrafterBlockEntity` `disabled_slots`); added Assembler BOM buffer refund/drop safety, exponential deploy retry backoff with redstone re-trigger, and transactional block rollback on failed deploys.
- Updated English showcase (`14` real-client `1280x720` screenshots), `README.md`, and Modrinth / CurseForge `v0.2.0` release packages.

### Verification
- **153** FreezeFactory GameTests (`23` baseline + `107` CR-5 Tiers 1–4 + `23` CR-5 Tier 5 adversarial hardening), **28** frozen third-party mod compatibility suites (`compat.sh all`), `FF_EXPECT_JADE=1` client smoke test, 14-shot English showcase capture, `520` `.ref/` API anchors, `api-guard`, and `stub-guard`.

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
