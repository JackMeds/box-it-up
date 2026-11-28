# CR-5: Player-Authored Multiblocks, Blueprints, Packaged Factories, Tiered Anti-Exploit & Datapack/KubeJS SPI (v0.2.0)

- **Status**: APPROVED (2026-11-25)
- **Baseline**: `78aafc6` (CR-4, MC 26.3 / NeoForge 26.3.0.103 / Jade 26.3.5+neoforge / Java 25)
- **Scope**: Deliver v0.2.0 player blueprint/assembler/packaged-factory workflows, Tier 1–3 anti-exploit protections, hot-reloaded datapack multiblocks with `MultiRecipeExecutor` & `ResourceChannelRegistry` SPI, isolated KubeJS soft-dependency bridge, full EN/ZH localization parity, English documentation/screenshots, and v0.2.0 release artifacts while keeping all 28 frozen `src/compatTest/` tests and 23 existing GameTests untouched and passing.

## 1. Deliverables
1. **Registrations & Assets (`M1`)**:
   - `freezefactory:blueprint` (`BlueprintItem`), `freezefactory:packaged_factory` (`PackagedFactoryItem`), `freezefactory:assembler` (`AssemblerBlock` + `BlockItem` + `ASSEMBLER_BE`).
   - `DATA_COMPONENTS`: `blueprint_data`, `blueprint_id`, `packaged_factory_data`, `preview_rotation`.
   - `freezefactory:blueprint_duplicate` (`RecipeSerializer<BlueprintDuplicateRecipe>`).
   - Deterministic SVGs/PNGs via `scripts/render-assets.py`, 26.3 item/block models, recipes, loot table, and `blueprint_blacklist` / `blueprint_whitelist` / `mineable/pickaxe` tags.
2. **Datapack Multiblocks, Multi-Recipe Executor, Export & KubeJS SPI (`M1`–`M2`)**:
   - Additive `ff/api/` SPI: `ResourceCount`, `FactoryBlueprintData`, `PackagedFactoryData`, `ResourceChannelRegistry` (`freezefactory:item` active + reserved `freezefactory:fluid` and `freezefactory:energy`), `MultiblockDefinition`, and multi-recipe execution support.
   - `data/<ns>/freezefactory/multiblocks/<id>.json` hot-reload (`pattern`, `key`, 4-way rotation, `default_display_style`, `allow_unseal_to_blocks`, `extra_channels`, `MultiblockDefinition.validate`), `/biu blueprint export <id>` & `/freezefactory blueprint export <id>`, isolated `ModList.get().isLoaded("kubejs")` bridge, `docs/modpacks/DATAPACK_AND_KUBEJS.md`.
3. **Blueprint, Packaged Factory, Assembler & Tier 1–2 Anti-Exploit (`M3`)**:
   - Tier 1 container inventory stripping; Tier 2 default-BE non-inventory NBT/component comparison + `blueprint_blacklist`/`blueprint_whitelist` tag overrides; blank blueprint imprint on `SEALED` controller; lossless crafting duplication (`BlueprintDuplicateRecipe`); manual build recognition & direct seal along imprinted ghost; `PackagedFactoryItem` lossless pack/deploy; `AssemblerBlockEntity` smart-whitelist `ResourceHandler<ItemResource>` + wrench mode toggle (`DEPLOY_IN_PLACE` / `BOX_OUTPUT`) + `SilentOptManager` exemption.
4. **Client 3D Ghosts, Rotation Sync, Jade & Bilingual Parity (`M4`)**:
   - `SubmitCustomGeometryEvent` + `BlockStateModelSet` 3D ghost rendering with 4-way rotation (`InputEvent` + `RegisterKeyMappingsEvent` + `RotatePreviewPayload`) and red cross-chunk/blocked markers; item tooltips; Jade Assembler missing-BOM progress via `JadeUI`; 100% `zh_cn.json` parity with `en_us.json`.
5. **Verification & v0.2.0 Release Kit (`E2E` & `M5`)**:
   - CR-5 server GameTests (`src/gametest/`), 23 existing GameTests + 28 frozen `compatTest`s passing, `anchor-verify.sh` / `api-guard.sh` / `stub-guard.sh` / `smoke-client.sh` passing, English `lang:en_us` screenshots, `README.md`, `CHANGELOG.md`, Modrinth & CurseForge v0.2.0 packages, `progress/CR-5-trace.md`, `build/libs/freezefactory-0.2.0.jar`.

## 2. Authorized Change Scope (Contract & Protected Path Authorization per `PLAN.md` §9.4)
- **Authorized CR-5 paths**:
  - `docs/cr/CR-5.md`, `progress/CR-5.md`, `progress/CR-5-trace.md`, `docs/API_ANCHORS.md` (append-only relative to `78aafc6`), `docs/modpacks/**`, `docs/release/**`, `docs/design/svg/**`, `docs/screenshots/**`, `README.md`, `CHANGELOG.md`
  - `gradle.properties`, `src/main/resources/META-INF/neoforge.mods.toml`
  - `scripts/render-assets.py` (ONLY `render-assets.py` in `scripts/`; all guard/accept/compat/smoke scripts remain untouched)
  - `src/main/java/dev/jackmeds/freezefactory/api/**` (additive SPI/data records and `FFLang` constants only; zero breaking changes to `Recipe`, `ResourceCounts`, `SealBox`, `BlackBoxExecutor`, `FFServices`, `RejectReason`, `SealState`, or any contract used by `src/compatTest/`)
  - `src/main/java/dev/jackmeds/freezefactory/{registry,core,profiling,server,silent,client,network,compat/jade,compat/kubejs}/**`
  - `src/main/resources/assets/freezefactory/**` (including `lang/{en_us,zh_cn}.json` 100% key parity) and `src/main/resources/data/**`
  - `src/gametest/java/dev/jackmeds/freezefactory/test/**` (additive CR-5 tests + `FFGameTests.ENTRIES` registration; existing 23 GameTest methods/assertions untouched)
- **Untouched Protected Paths**:
  - `AGENTS.md`, `docs/PLAN.md`, `src/compatTest/**` (`compat-tests-frozen`), `scripts/*.sh`, existing 23 GameTest methods.
- **Verification Gate**:
  - Because `scripts/accept.sh` targets `stage0-cr3` and `.accept/S2` attempt counter, CR-5 verifies directly via `scripts/anchor-verify.sh`, `scripts/api-guard.sh`, `scripts/stub-guard.sh`, `./gradlew compileJava compileGametestJava compileCompatTestJava runGameTestServer`, `scripts/compat.sh`, `scripts/smoke-client.sh`, and `scripts/capture-screenshots.sh`.
