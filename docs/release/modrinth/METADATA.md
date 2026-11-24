# Modrinth Submission Metadata — Box It Up (BIU)

Copy these exact fields into the **Modrinth Project Creation & Version Upload** forms:

---

## Project Details

| Field | Exact Value |
|---|---|
| **Project Type** | Mod |
| **Name** | `Box It Up (BIU)` |
| **URL Slug** | `box-it-up` |
| **Summary** *(147 chars, ≤200 limit)* | `Zero-config silent factory optimization & transactional production freezing into time-frozen grayscale, armored CTM, barrier, or glint boxes.` |
| **License** | `MIT` (SPDX: `MIT`, file: `LICENSE`) |
| **Status** | Release (`0.1.0`) |
| **Open Source** | Yes |
| **Source URL** | `https://github.com/jackmeds/box-it-up` *(update if your GitHub username differs)* |
| **Issues URL** | `https://github.com/jackmeds/box-it-up/issues` |
| **Wiki / Documentation URL** | `https://github.com/jackmeds/box-it-up#readme` |

## Categories & Tags (Modrinth Filters)

- **Primary / Active Categories**:
  1. `Optimization`
  2. `Technology`
  3. `Mechanics`
- **Environments (Side)**: `Client and Server` (`Required on both`)

## Version Upload (`0.1.0`)

| Field | Value |
|---|---|
| **File** | `build/libs/freezefactory-0.1.0.jar` |
| **Version Number** | `0.1.0` |
| **Version Title** | `Box It Up (BIU) 0.1.0 — NeoForge 26.3` |
| **Release Channel** | `Release` |
| **Game Versions** | `26.3` |
| **Loaders** | `NeoForge` |
| **Dependencies** | `NeoForge` (Required) · `Jade` (Optional) |

## Assets & Gallery Order (Exact Local Paths)

1. **Icon**: `docs/release/assets/icon_512.png` (512×512 PNG — matches `icon.png` inside the JAR)
2. **Gallery #1 (Hero Banner / Featured)**: `docs/release/assets/banner_1920x600.png`
   - *Title*: `Box It Up (BIU) — Overview`
   - *Description*: `Zero-config silent factory optimization and transactional factory sealing for Minecraft 26.3 NeoForge.`
3. **Gallery #2 (Performance Benchmark)**: `docs/release/assets/performance_comparison.png`
   - *Title*: `Real Headless Server Benchmark (-66.4% MSPT @ 6,156 Block Entities)`
   - *Description*: `ServerTickEvent nanosecond scaling from 1 to 36 24-furnace factories comparing Vanilla Unsealed vs. Box It Up Sealed.`
4. **Gallery #3**: `docs/screenshots/04_style_monochrome.png`
   - *Title*: `Style 1: Time-Freeze Grayscale (Default)`
   - *Description*: `Sealed production line desaturated into silver-gray stasis with glowing corners and Jade throughput HUD.`
5. **Gallery #4**: `docs/screenshots/05_style_armored_ctm.png`
   - *Title*: `Style 2: Connected Armored Shell (CTM)`
   - *Description*: `Multi-tile 4x4 connected armor casing with interior chunk culling for maximum client FPS.`
6. **Gallery #5**: `docs/screenshots/06_style_barrier_field.png`
   - *Title*: `Style 3: Energy Barrier Field`
   - *Description*: `Animated translucent cyan energy forcefield keeping frozen machines visible underneath.`
7. **Gallery #6**: `docs/screenshots/07_style_glint_overlay.png`
   - *Title*: `Style 4: Enchantment Glint Field`
   - *Description*: `Scrolling enchantment glint field over a sealed blast-furnace production box.`
8. **Gallery #7**: `docs/screenshots/08_silent_auto_wrench.png`
   - *Title*: `Zero-Config Silent Auto-Takeover & Diagnostic Wrench`
   - *Description*: `Automatic L1 idle sleep (blue) and L2 cluster/furnace virtualization (green) with no shell obstruction.`
9. **Gallery #8**: `docs/screenshots/09_silent_wake_gui.png`
   - *Title*: `Instant Lossless Wake-on-Touch`
   - *Description*: `Opening or touching any silently virtualized furnace restores exact progress and native vanilla ticking on the same tick.`
10. **Gallery #9**: `docs/screenshots/01_controller_and_ports.png`
    - *Title*: `3D Block Family & Seal Diagnostic Wrench`
    - *Description*: `SVG-mastered 3D recessed Box Controller, Proxy Input Port, Proxy Output Port, and Seal Diagnostic Wrench.`
11. **Gallery #10**: `docs/screenshots/03_manual_sampling_laser.png`
    - *Title*: `Dual-Window Sampling Scanner & Leak Protection`
    - *Description*: `Animated cyan laser plane verifying resource conservation before freezing.`
12. **Gallery #11**: `docs/screenshots/10_items_tooltip.png`
    - *Title*: `All Craftable Items & Interactive Tooltips`
    - *Description*: `Full 4-item toolkit in the Redstone Blocks tab with multi-line control tooltips.`

---

## Modrinth Reviewer Notes (Paste into Submission Review Notes if Requested)

- **No network calls / no telemetry**: Zero outbound connections, analytics, or updaters.
- **Technical Mod ID (`freezefactory`)**: Internally retains `mod_id=freezefactory` so existing worlds and 28 third-party compatibility tests remain backwards-compatible under the public title **Box It Up (BIU)**. Both `/biu` and `/freezefactory` command roots are registered.
- **No coremod / unsafe bytecode**: Uses narrow Mixin hooks strictly for ticker pausing (`FrozenTicker`), capability isolation along explicitly sealed boundaries, chunk section interior visibility culling, and furnace burn/cook catch-up (`AbstractFurnaceAccessor`).
- **Source & Assets**: Open source under the MIT License (`LICENSE`). Vector SVGs and deterministic asset generator are included in the repository under `docs/design/svg/` and `scripts/render-assets.py`.
