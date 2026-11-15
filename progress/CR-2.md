# CR-2 Task Definition & Tracking

## 1. DoD (Definition of Done)
1. CR-2 specification authored in `docs/cr/CR-2.md` according to PLAN §9.4 and approved.
2. Baseline tag `stage0-cr2` created and recognized by `scripts/accept.sh` and `scripts/scope-check.sh`.
3. 5 verified NeoForge 26.3 API anchors appended to `docs/API_ANCHORS.md` and verified clean via `scripts/anchor-verify.sh`.
4. Implementation of the 9 UX, visual, and gameplay polish items:
   - Item 1: Intelligent connected bounding envelope in `BoxValidation.java` (BFS along connected BE/containers within chunk, axis <= 16, surface preservation for ports/controller, port outer normal boundary exclusion; degenerate to `fromThreePoints` when empty).
   - Item 2: In-hand holographic preview in `FFClientEvents.java` and `ClientPreviewRenderer.java` (`SubmitCustomGeometryEvent`, chunk boundary `0x6000E5FF`, candidate AABB turning red `0xFFFF2222` on violation, 3D directional arrows: blue in / orange out).
   - Item 3: Custom 16x16 PNG textures (`input_port_front.png`, `output_port_front.png`, `armored_curtain.png`), updated port models, 4-state indicator light on controller, and sneak+empty hand rotate port facing with action bar notification & sound.
   - Item 4: Standby pass-through in `PortBlockEntity.java` for `input_port` when not `SEALED` (pushing items every tick to inner neighbor, recording ledger only when `isProfiling()`).
   - Item 5: Layered anti-accidental touch gestures in `ControllerBlock.java` & `ControllerBlockEntity.java` (normal click activates when INACTIVE/REJECTED; in PREWARM/SAMPLING/SEALED displays action bar rate/progress report and 3s holographic pulse; sneak+empty hand cancels/unseals; redstone pulse preserves auto toggle).
   - Item 6: 12-second see-through pulse red box around violation coordinates on REJECTED with rejection sound (`DISPENSER_FAIL`). Localize Jade rejection reason via `Component.translatable(d.reason().translationKey())`. Sound & action bar notifications for sampling start (`BEACON_ACTIVATE`), sealed (`BEACON_POWER_SELECT`), timeout rejection, and protected block interactions (`SHIELD_BLOCK` + `CHAT_PROTECTED`).
   - Item 7: Sampling progress laser scanning plane in `CurtainRenderer.java` and `CurtainRenderState.java` (edge stream lights on 12 box edges, thin wireframe, smooth rising laser plane 0‰→1000‰: warm amber in prewarm, ice cyan in sampling).
   - Item 8: Industrial dark gray-blue armored curtain with 0.85s blade closing transition, 1x1 block UV tiling on curtain texture, precise geometric cutouts exposing controller/ports, zero-tick static geometry in sealed state, opening transition + depressurization sound (`FIRE_EXTINGUISH` + `PISTON_CONTRACT`).
   - Item 9: Tuning and survival loop in `FFConfig.java` (`prewarmTicks=240`, `windowTicks=400`), adaptive window extension for slow non-zero resource rates in `SamplingSessionImpl.java`, vanilla crafting recipes, pickaxe mineable tags, and block loot tables.
5. All verification gates pass:
   - `scripts/anchor-verify.sh`, `scripts/api-guard.sh`, `scripts/stub-guard.sh` pass cleanly.
   - Headless GameTests pass with zero failures.
   - Client smoke test passes cleanly (`scripts/smoke-client.sh`).
   - `scripts/accept.sh S2` passes and tags `gate-S2-pass`.
   - `scripts/accept.sh COMPAT` passes for all 28 active mods.
   - Final jar built via `./gradlew jar`, overwrites `/mnt/lab-data/NAS/FreezeFactory-26.3-Mods/1_已自动测通_28款核心与科技模组/freezefactory-0.1.0.jar`, verified with `unzip -tq`.
6. Trace report `progress/CR-2-trace.md` authored.

## 2. Allowed Paths
- `docs/cr/CR-2.md`
- `scripts/accept.sh`
- `scripts/scope-check.sh`
- `docs/API_ANCHORS.md`
- `src/main/java/dev/jackmeds/freezefactory/api/FFConfig.java`
- `src/main/java/dev/jackmeds/freezefactory/server/BoxValidation.java`
- `src/main/java/dev/jackmeds/freezefactory/core/ControllerBlock.java`
- `src/main/java/dev/jackmeds/freezefactory/core/ControllerBlockEntity.java`
- `src/main/java/dev/jackmeds/freezefactory/profiling/PortBlock.java`
- `src/main/java/dev/jackmeds/freezefactory/profiling/PortBlockEntity.java`
- `src/main/java/dev/jackmeds/freezefactory/profiling/SamplingSessionImpl.java`
- `src/main/java/dev/jackmeds/freezefactory/protection/ProtectionEvents.java`
- `src/main/java/dev/jackmeds/freezefactory/client/FFClientEvents.java`
- `src/main/java/dev/jackmeds/freezefactory/client/ClientPreviewRenderer.java`
- `src/main/java/dev/jackmeds/freezefactory/client/CurtainRenderer.java`
- `src/main/java/dev/jackmeds/freezefactory/client/CurtainRenderState.java`
- `src/main/java/dev/jackmeds/freezefactory/compat/jade/FFJadePlugin.java`
- `src/main/resources/assets/freezefactory/**`
- `src/main/resources/data/**`
- `progress/**`

## 3. Specification Items
- PLAN §1.2 D3 / §2.1 (Envelope & validation)
- PLAN §2.2 / §2.3.1 (Controller & Ports)
- PLAN §2.5.7 (Tuning & Sampling session)
- PLAN §2.6 (Client visuals & curtain)
- PLAN §9.4 (Change Request process)
- R3 Items 1 through 9

## 4. Budget
- Implementation: 60m
- Verification: 30m
