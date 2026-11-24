# CR-4 Task Definition & Tracking

- **Status**: COMPLETED (all visuals, benchmark, English screenshots, release kit, and tests verified)

## 1. DoD (Definition of Done)
1. [x] CR-4 metadata (`Box It Up (BIU)` + `MIT`), `LICENSE`, and 18 new MC 26.3 API anchors verified (`anchor-verify OK (386 entries)`).
2. [x] SVG design pipeline (`scripts/render-assets.py` + `docs/design/svg/*.svg`), 3D recessed block models (`controller`, `input_port`, `output_port`), 4×4 CTM/effect sheets (`armored_ctm`, `frost_ctm`, `barrier_field`), `icon_512.png`, and `banner_1920x600.png` generated and visually inspected.
3. [x] 6 `SealDisplayStyle` visual modes (`MONOCHROME` Time-Freeze Grayscale default, `ARMORED_CTM`, `BARRIER_FORCEFIELD`, `GLINT_OVERLAY`, `FROST_SHELL`, `MINIMAL`), `MonochromeBlockAtlas`, upgraded `CurtainRenderer` with recessed 4-state crystal core, Seal Wrench style cycling, and `/biu` command root implemented.
4. [x] Real headless MSPT benchmark executed from 1 to 36 factories (`171` to `6,156` factory BEs, `docs/release/benchmark_data.json`): `-66.4% MSPT` (`3.0x faster`, Vanilla `2.948 ms` avg vs BIU `0.990 ms` avg) and chart (`docs/release/assets/performance_comparison.png`) rendered and visually inspected.
5. [x] 10 English (`lang:en_us`) 1280×720 screenshots captured (`docs/screenshots/01_*.png` .. `10_*.png`) and visually inspected.
6. [x] Complete 100% English GitHub, Modrinth, and CurseForge release kit written in repo root, `.github/`, and `docs/release/`.
7. [x] Full traceability recorded in `progress/CR-4-trace.md` and final post-edit verification passed.
