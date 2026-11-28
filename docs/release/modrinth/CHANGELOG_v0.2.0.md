## Box It Up (BIU) `0.2.0` — Player Blueprints, Assemblers & Datapack/KubeJS Multiblocks (Minecraft 26.3 / NeoForge)

### Added
- **Factory Blueprint (`freezefactory:blueprint`)**: Imprint `1:1` structural snapshots (container inventories stripped) from `SEALED` controllers, duplicate losslessly (`1× Imprinted + 1× Blank → 2× Imprinted`), project 4-way rotatable 3D ghosts (`[R]` / `Sneak+Scroll`), and verify & seal manual builds without re-sampling.
- **Packaged Factory (`freezefactory:packaged_factory`)**: Losslessly pack real blocks, full upgraded block entities, port buffers, and recipe from any `SEALED` factory and redeploy in place with a 4-way rotatable 3D holographic preview (marking cross-chunk/blocked positions red).
- **Factory Assembler (`freezefactory:assembler`)**: Accepts blueprints to project a 3D build ghost, exposes a smart-whitelist `ResourceHandler<ItemResource>` pulling only missing BOM items, renders live BOM progress bars & missing items in **Jade**, and toggles **In-Place Deploy** vs **Boxed Output** via **Sneak+Right-Click** with the Seal Diagnostic Wrench.
- **Tier 1–3 Anti-Exploit**: Tier 1 inventory & vanilla transient key stripping; Tier 2 default-BE & component diffing + `#freezefactory:blueprint_blacklist` / `#freezefactory:blueprint_whitelist` tags; Tier 3 server-authoritative datapack templates (`allow_unseal_to_blocks`).
- **Datapacks, `ResourceChannelRegistry` SPI & KubeJS Bridge**: Hot-reload `data/<ns>/freezefactory/multiblocks/<id>.json` (`/reload`), `MultiRecipeExecutor` under `Transaction.openRoot()`, active `freezefactory:item` + reserved `fluid`/`energy` channel slots, `/biu blueprint export <id>`, and isolated KubeJS soft-dependency bridge + `docs/modpacks/DATAPACK_AND_KUBEJS.md`.
- **Full Localization & Visual Polish**: 100% EN/ZH localization parity (`182` keys) and 11 new SVG-mastered textures/models (`27` total SVGs).

### Changed & Hardened
- Fixed `ControllerBlock` wrench pass-through, BE-subclass-scoped transient key stripping (preserving Crafter `disabled_slots`), Assembler BOM buffer refund/drop safety, eager `MultiblockDefinition.validate`, and transactional block rollback on failed deployments.

### Verification
- **153** FreezeFactory GameTests (`23` baseline + `107` CR-5 Tiers 1–4 + `23` CR-5 Tier 5), **28** frozen mod compatibility suites, `FF_EXPECT_JADE=1` client smoke test, and 14 English showcase captures.
