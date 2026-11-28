# Modrinth Submission Metadata — Box It Up (BIU)

Copy these exact fields into the **Modrinth Project Creation & Version Upload** forms:

---

## Project Details

| Field | Exact Value |
|---|---|
| **Project Type** | Mod |
| **Name** | `Box It Up (BIU)` |
| **URL Slug** | `box-it-up` |
| **Summary** *(162 chars, ≤200 limit)* | `Zero-config silent factory optimization, transactional seal boxes, 3D blueprints, lossless packaged factories, smart BOM assemblers & datapack/KubeJS multiblocks.` |
| **License** | `MIT` (SPDX: `MIT`, file: `LICENSE`) |
| **Status** | Release (`0.2.0`) |
| **Open Source** | Yes |
| **Source URL** | `https://github.com/jackmeds/box-it-up` *(update if your GitHub username differs)* |
| **Issues URL** | `https://github.com/jackmeds/box-it-up/issues` |
| **Wiki / Documentation URL** | `https://github.com/jackmeds/box-it-up/blob/main/docs/modpacks/DATAPACK_AND_KUBEJS.md` |

## Categories & Tags (Modrinth Filters)

- **Primary / Active Categories**:
  1. `Optimization`
  2. `Technology`
  3. `Mechanics`
- **Environments (Side)**: `Client and Server` (`Required on both`)

## Version Upload (`0.2.0`)

| Field | Value |
|---|---|
| **File** | `build/libs/freezefactory-0.2.0.jar` |
| **Version Number** | `0.2.0` |
| **Version Title** | `Box It Up (BIU) 0.2.0 — NeoForge 26.3` |
| **Release Channel** | `Release` |
| **Game Versions** | `26.3` |
| **Loaders** | `NeoForge` |
| **Dependencies** | `NeoForge` (Required) · `Jade` (Optional) · `KubeJS` (Optional) |

## Assets & Gallery Order (Exact Local Paths)

1. **Icon**: `docs/release/assets/icon_512.png` (512×512 PNG — matches `icon.png` inside the JAR)
2. **Gallery #1 (Hero Banner / Featured)**: `docs/release/assets/banner_1920x600.png`
   - *Title*: `Box It Up (BIU) — Overview`
   - *Description*: `Zero-config silent factory optimization, transactional sealing, and player blueprint workflows for Minecraft 26.3 NeoForge.`
3. **Gallery #2 (Performance Benchmark)**: `docs/release/assets/performance_comparison.png`
   - *Title*: `Real Headless Server Benchmark (-66.4% MSPT @ 6,156 Block Entities)`
   - *Description*: `ServerTickEvent nanosecond scaling from 1 to 36 24-furnace factories comparing Vanilla Unsealed vs. Box It Up Sealed.`
4. **Gallery #3**: `docs/screenshots/11_blueprint_ghost.png`
   - *Title*: `Factory Blueprint 3D Build Ghost`
   - *Description*: `Holding an imprinted Blueprint near an unsealed controller projects a 4-way rotatable 3D build ghost for one-click direct sealing.`
5. **Gallery #4**: `docs/screenshots/12_assembler_ghost_jade.png`
   - *Title*: `Factory Assembler & Jade BOM Progress`
   - *Description*: `Smart-whitelist Factory Assembler pulling only missing BOM items with live Jade progress bar and missing-material breakdown.`
6. **Gallery #5**: `docs/screenshots/13_packaged_factory_preview.png`
   - *Title*: `Packaged Factory 3D Holographic Preview`
   - *Description*: `Losslessly packed factory rotated 90 degrees clockwise in 3D holographic preview with safe chunk boundary indicators.`
7. **Gallery #6**: `docs/screenshots/14_packaged_factory_deployed.png`
   - *Title*: `Packaged Factory One-Click Deployment`
   - *Description*: `Deployed and immediately sealed in-place with all block entities, upgrades, port buffers, and recipe preserved.`
8. **Gallery #7**: `docs/screenshots/04_style_monochrome.png`
   - *Title*: `Style 1: Time-Freeze Grayscale (Default)`
   - *Description*: `Sealed production line desaturated into silver-gray stasis with glowing corners and Jade throughput HUD.`
9. **Gallery #8**: `docs/screenshots/05_style_armored_ctm.png`
   - *Title*: `Style 2: Connected Armored Shell (CTM)`
   - *Description*: `Multi-tile 4x4 connected armor casing with interior chunk culling for maximum client FPS.`
10. **Gallery #9**: `docs/screenshots/06_style_barrier_field.png`
    - *Title*: `Style 3: Energy Barrier Field`
    - *Description*: `Animated translucent cyan energy forcefield keeping frozen machines visible underneath.`
11. **Gallery #10**: `docs/screenshots/07_style_glint_overlay.png`
    - *Title*: `Style 4: Enchantment Glint Field`
    - *Description*: `Scrolling enchantment glint field over a sealed blast-furnace production box.`
12. **Gallery #11**: `docs/screenshots/08_silent_auto_wrench.png`
    - *Title*: `Zero-Config Silent Auto-Takeover & Diagnostic Wrench`
    - *Description*: `Automatic L1 idle sleep (blue) and L2 cluster/furnace virtualization (green) with no shell obstruction.`
13. **Gallery #12**: `docs/screenshots/09_silent_wake_gui.png`
    - *Title*: `Instant Lossless Wake-on-Touch`
    - *Description*: `Opening or touching any silently virtualized furnace restores exact progress and native vanilla ticking on the same tick.`
14. **Gallery #13**: `docs/screenshots/01_controller_and_ports.png`
    - *Title*: `3D Block Family & Seal Diagnostic Wrench`
    - *Description*: `SVG-mastered 3D recessed Box Controller, Proxy Input Port, Proxy Output Port, and Seal Diagnostic Wrench.`
15. **Gallery #14**: `docs/screenshots/02_manual_preview_3d.png`
    - *Title*: `3D Envelope Preview & Port Arrows`
    - *Description*: `In-world AABB preview, chunk borders, and directional conduit arrows when holding any Seal Box component.`
16. **Gallery #15**: `docs/screenshots/03_manual_sampling_laser.png`
    - *Title*: `Dual-Window Sampling Scanner & Leak Protection`
    - *Description*: `Animated cyan laser plane verifying resource conservation before freezing.`
17. **Gallery #16**: `docs/screenshots/10_items_tooltip.png`
    - *Title*: `All 7 BIU Items & Interactive Blueprint Tooltips`
    - *Description*: `Full 7-item toolkit in the Redstone Blocks tab with multi-line BOM, recipe, and rotation tooltips.`

---

## Modrinth Reviewer Notes (Paste into Submission Review Notes if Requested)

- **No network calls / no telemetry**: Zero outbound connections, analytics, or updaters.
- **Technical Mod ID (`freezefactory`)**: Internally retains `mod_id=freezefactory` so existing worlds and 28 frozen third-party compatibility tests remain backwards-compatible under the public title **Box It Up (BIU)**. Both `/biu` and `/freezefactory` command roots are registered.
- **Isolated KubeJS Soft-Dependency**: `dev.jackmeds.freezefactory.compat.kubejs` is strictly gated behind `ModList.get().isLoaded("kubejs")` with zero compile-time KubeJS imports or runtime overhead when KubeJS is absent.
- **Standard NeoForge Networking & Recipes**: Uses registered NeoForge `CustomPacketPayload` channels (`RotatePreviewPayload`, `SyncMultiblocksPayload`, `RejectionMarkersPayload`), standard `CustomRecipe` (`BlueprintDuplicateRecipe`), and `SimpleJsonResourceReloadListener` for `freezefactory/multiblocks/*.json`.
- **No coremod / unsafe bytecode**: Uses narrow Mixin hooks strictly for ticker pausing (`FrozenTicker`), capability isolation along explicitly sealed boundaries, chunk section interior visibility culling, and furnace burn/cook catch-up (`AbstractFurnaceAccessor`).
- **Source & Assets**: Open source under the MIT License (`LICENSE`). 27 vector SVGs and deterministic asset generator are included in the repository under `docs/design/svg/` and `scripts/render-assets.py`.
