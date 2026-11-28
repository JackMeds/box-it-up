## Box It Up (BIU) 0.2.0 — NeoForge 26.3

Major feature release adding **Player Blueprints**, **Lossless Packaged Factories**, **Factory Assemblers**, **Tier 1–3 Anti-Exploit**, and **Datapack / `ResourceChannelRegistry` SPI / KubeJS** multiblock support for **Box It Up (BIU)** (`modId`: `freezefactory`).

### Highlights
- **Factory Blueprint (`freezefactory:blueprint`)**: Imprint `1:1` snapshots (container inventories stripped) from `SEALED` controllers, duplicate losslessly (`1× Imprinted + 1× Blank → 2× Imprinted`), project 4-way rotatable 3D ghosts (`[R]` / `Sneak+Scroll`), and verify & seal manual builds without re-sampling.
- **Packaged Factory (`freezefactory:packaged_factory`)**: Losslessly pack and relocate entire `SEALED` factories (preserving upgraded block entities, port buffers, and recipe without duplication) with a 4-way rotatable 3D holographic preview and one-click deployment.
- **Factory Assembler (`freezefactory:assembler`)**: Insert a blueprint to project a 3D ghost; smart-whitelist `ResourceHandler<ItemResource>` pulls only missing BOM materials with live **Jade** BOM progress bars & missing-item lists. **Sneak+Right-Click with Seal Diagnostic Wrench** toggles *In-Place Deploy* vs *Boxed Output*.
- **Tier 1–3 Anti-Exploit**: Tier 1 inventory/transient stripping; Tier 2 default-BE & component diffing + `#freezefactory:blueprint_blacklist` / `#freezefactory:blueprint_whitelist`; Tier 3 server-authoritative datapack templates (`allow_unseal_to_blocks`).
- **Datapacks, SPI & KubeJS**: Hot-reloadable `freezefactory/multiblocks/*.json`, `MultiRecipeExecutor` under `Transaction.openRoot()`, active `freezefactory:item` + reserved `fluid`/`energy` channel slots, `/biu blueprint export <id>`, isolated KubeJS bridge, and `docs/modpacks/DATAPACK_AND_KUBEJS.md`.
- **Verification**: **153** FreezeFactory GameTests, **28** frozen 26.3 mod-compat suites, `FF_EXPECT_JADE=1` client smoke test, 100% EN/ZH localization parity (`182` keys), and 14 English showcase captures.
