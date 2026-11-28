# CR-5 Task Definition & Tracking (v0.2.0)

- **Status**: DONE
- **Target Version**: 0.2.0 (MC 26.3 / NeoForge 26.3.0.103 / Jade 26.3.5+neoforge / Java 25)
- **Authorized Spec**: `docs/cr/CR-5.md` (R1–R4, Milestones M1–M5 & E2E)
- **Allowed Paths**: Per `docs/cr/CR-5.md` §2 (`docs/cr/CR-5.md`, `progress/CR-5*`, `docs/API_ANCHORS.md` append-only, `gradle.properties`, `neoforge.mods.toml`, `scripts/render-assets.py`, `docs/design/svg/**`, `docs/modpacks/**`, `docs/release/**`, `docs/screenshots/**`, `README.md`, `CHANGELOG.md`, `src/main/java/dev/jackmeds/freezefactory/**` with additive-only `api/`, `src/main/resources/{assets,data}/**`, additive CR-5 tests in `src/gametest/`)
- **Forbidden Paths**: `AGENTS.md`, `docs/PLAN.md`, `src/compatTest/**` (`compat-tests-frozen`), `scripts/*.sh`, existing 23 GameTest methods
- **DoD Commands**:
  - `python3 scripts/render-assets.py`
  - `bash scripts/anchor-verify.sh && bash scripts/api-guard.sh && bash scripts/stub-guard.sh`
  - `./gradlew build compileGametestJava compileCompatTestJava --no-daemon`
  - `FF_TEST_FILTER=all ./gradlew runGameTestServer --no-daemon` + `scripts/compat.sh all` + `FF_EXPECT_JADE=1 scripts/smoke-client.sh` + `scripts/capture-screenshots.sh`

## 1. DoD Checklist
1. [x] M1: Governance (`docs/cr/CR-5.md`, `progress/CR-5.md`), `0.2.0` bump, append-only `.ref/`-verified `docs/API_ANCHORS.md`, additive `api/` SPI/models, `FFRegistry` registrations, `render-assets.py` SVGs/PNGs, 26.3 models/recipes/loot/tags.
2. [x] M2: Datapack hot-reload (`freezefactory/multiblocks/*.json`), `MultiRecipeExecutor`, `/biu blueprint export <id>`, isolated KubeJS bridge, `docs/modpacks/DATAPACK_AND_KUBEJS.md`.
3. [x] M3: Tier 1 & Tier 2 anti-exploit, `BlueprintItem` imprint/duplication/manual-match-seal, `PackagedFactoryItem` lossless pack/deploy, `AssemblerBlockEntity` smart BOM & wrench toggle, `SilentOptManager` exemption.
4. [x] M4: Client 3D ghosts (`SubmitCustomGeometryEvent` + `BlockStateModelSet`), 4-way rotation input + payload sync, red blocked/cross-chunk highlights, tooltips, Jade Assembler progress (`JadeUI`), 100% `en_us`/`zh_cn` parity.
5. [x] E2E & M5: CR-5 server GameTests (`CR5GameTests.java` — 130 CR-5 / 153 FreezeFactory total), 23 existing GameTests + 28 frozen `compatTest`s + guards + smoke + 14 English screenshots, `README.md`, `CHANGELOG.md`, Modrinth/CurseForge v0.2.0 packages, `progress/CR-5-trace.md`, `build/libs/freezefactory-0.2.0.jar`.
