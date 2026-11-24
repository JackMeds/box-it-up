# CR-4: Box It Up (BIU) Rebrand, SVG 3D Models, 6 Display Styles, Real MSPT Benchmark & English Release Kit

- **Status**: APPROVED (2026-11-24)
- **Scope**: Upgrade visual craft, UX flexibility, performance evidence, and distribution readiness while preserving 100% compatibility with existing `freezefactory` namespace, world saves, 22 GameTests, and 28 frozen mod-compat tests.

## 1. Deliverables
1. **Brand Identity & Licensing**:
   - Rebrand public display identity to **Box It Up (BIU)** (`neoforge.mods.toml`, `gradle.properties`, localization keys, `/biu` command alias) while keeping `modId="freezefactory"` and Java package untouched for save and `compatTest` stability.
   - Adopt standard **MIT License** (`LICENSE`).
2. **SVG-Mastered 3D Controller, Port Family & Multi-Tile Connected Textures**:
   - Deterministic Python/Cairo SVG generation pipeline (`scripts/render-assets.py`, source SVGs in `docs/design/svg/`) producing crisp 16×16 pixel-aligned block/item textures, 64×64 CTM/effect textures (`armored_ctm.png`, `frost_ctm.png`, `barrier_field.png`), `icon.png` (512×512), and `banner_1920x600.png`.
   - 3D recessed multi-element models for `controller`, `input_port`, and `output_port`, plus dynamic 4-state recessed emissive core lens in `CurtainRenderer`.
3. **Six Selectable Seal Display Styles (`SealDisplayStyle`)**:
   - `MONOCHROME` ("Time-Freeze Grayscale", default): desaturates sealed machines into cool frosted grayscale via `MonochromeBlockAtlas` while stopping all tickers/animations/particles cleanly.
   - `ARMORED_CTM` ("Connected Armored Shell"): 4×4 CTM corners, edge beams, smooth plates, vented roof, interior culling for max FPS.
   - `BARRIER_FORCEFIELD` ("Energy Barrier Field"): scrolling glowing cyan barrier grid wrapping visible frozen machines.
   - `GLINT_OVERLAY` ("Enchantment Glint Field"): scrolling enchanted shimmer overlay wrapping visible frozen machines.
   - `FROST_SHELL` ("Frosted Crystal Casing"): 4×4 CTM translucent frosted-ice enclosure.
   - `MINIMAL` ("Minimal Corner Brackets"): lightweight corner outline brackets.
   - Cycle per box with Seal Wrench Sneak+Right-Click on controller or set globally via `FFConfig.visual.defaultDisplayStyle` / `/biu style <mode>`.
4. **Real Headless MSPT Scaling Benchmark & Chart**:
   - `-Dfreezefactory.benchmark=true` (`ServerBenchmarkHook` + `scripts/run-benchmark.sh`) sweeping 1..24 standard 24-furnace factories, recording real measured MSPT to `docs/release/benchmark_data.json` and generating `docs/release/assets/performance_comparison.png`.
5. **100% English Client Screenshots & Full GitHub / Modrinth / CurseForge Release Kit**:
   - `scripts/capture-screenshots.sh` (`lang:en_us`) capturing 10 English 1280×720 screenshots in `docs/screenshots/`.
   - Complete English `README.md`, `CHANGELOG.md`, `CONTRIBUTING.md`, `.github/` templates, `docs/release/modrinth/*`, `docs/release/curseforge/*`, and `docs/release/UPLOAD_CHECKLIST.md`.
