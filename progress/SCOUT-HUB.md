# SCOUT-HUB — Minecraft 26.3 NeoForge Tech/Factory/Storage/Logistics Mod Survey

- **Status**: COMPLETE
- **Target Platform**: Minecraft `26.3` / NeoForge `26.3.0.102`
- **Allowed Paths**: `run/compat-jars/`, `run/compat-jars/hub-staging/`, `progress/SCOUT-HUB.md`

---

## 1. Step 1: Already-Fetched 26.3 Jars Copied to `run/compat-jars/`
Copied from `/mnt/lab-data/NAS/FreezeFactory-26.3-Mods/2_人工扩展测试_未跑自动测试/` into `run/compat-jars/`:
- `appliedenergistics2-26.3.1-alpha.jar` (`modId=ae2`, 102 blockstates: `controller`, `charger`, `condenser`, `cable_bus`, `1k/4k/16k/64k/256k_crafting_storage`, `crystal_resonance_generator`, etc.)
- `sophisticatedstorage-26.3-1.5.131.2227.jar`
- `sophisticatedcore-26.3-1.5.34.2472.jar`
- `easy-villagers-neoforge-1.1.49+26.3.jar`

Also inspected `run/compat-jars/powah-9.0.0-alpha.jar` reactor & generator blockstates:
- **Powah Reactors**: `powah:reactor_starter`, `powah:reactor_basic`, `powah:reactor_hardened`, `powah:reactor_blazing`, `powah:reactor_niotic`, `powah:reactor_spirited`, `powah:reactor_nitro`
- **Powah Generators / Machines**: `furnator_*`, `magmator_*`, `thermo_generator_*`, `solar_panel_*`, `energy_cell_*`, `ender_cell_*`, `ender_gate_*`, `energy_cable_*`, `energizing_rod_*`, `energy_hopper_*`, `energy_discharger_*`, `player_transmitter_*`

---

## 2. Verified MC 26.3 NeoForge Mods in `run/compat-jars/hub-staging/`
All **56 jars** in `run/compat-jars/hub-staging/` passed `zipfile.testzip()` (`unzip -tq` equivalent), `META-INF/neoforge.mods.toml` inspection (`minecraft` allows `26.3`, `neoforge` allows `26.3.0.102`), and **0 missing required dependencies** across `compat-jars/` + `hub-staging/`.

> **Note on Overlap with `run/compat-jars/`**: 5 dependency jars downloaded into `hub-staging/` are already present in `run/compat-jars/` with slightly different filenames:
> - `appliedenergistics2-26.3.1-alpha.jar`
> - `guideme-26.3.7-alpha.jar`
> - `ScalableCatsForce-NeoForge-6.1.1-mc26.3-3.9.0-all.jar` (vs `scalable-cats-force-NeoForge-6.1.1-mc26.3-3.9.0-all.jar`; language provider jar without `neoforge.mods.toml`)
> - `supermartijn642configlib-1.1.8-neoforge-mc26.3.jar` (vs `supermartijn642s-config-lib-1.1.8-neoforge-mc26.3.jar`)
> - `supermartijn642corelib-1.1.26d-neoforge-mc26.3.jar` (vs `supermartijn642s-core-lib-1.1.26d-neoforge-mc26.3.jar`)

### 2.1 Tech, Power, Pipes & Automation Mods

| Jar File | `modId` | Version | Required Mod Deps | Key Block IDs (from `assets/<modid>/blockstates/`) |
|---|---|---|---|---|
| `energizedpower-3.0.7+26.3.x-neoforge.jar` | `energizedpower` | `3.0.7+26.3.x-neoforge` | *(none)* | 152 blocks: `coal_engine`, `heat_generator`, `lightning_generator`, `solar_panel_1..3`, `powered_furnace`, `advanced_powered_furnace`, `elite_powered_furnace`, `crusher`, `advanced_crusher`, `pulverizer`, `advanced_pulverizer`, `compressor`, `alloy_furnace`, `sawmill`, `assembling_machine`, `auto_crafter`, `advanced_auto_crafter`, `elite_auto_crafter`, `fluid_pump`, `advanced_fluid_pump`, `battery_box`, `advanced_battery_box`, `elite_battery_box`, `charger`, `copper_cable`, `gold_cable`, `energized_copper_cable`, `energized_gold_cable`, `energized_crystal_matrix_cable`, `fluid_pipe`, `copper_fluid_pipe`, `golden_fluid_pipe`, `pressurized_fluid_pipe` |
| `Modern-Dynamics-26.3.1.jar` | `moderndynamics` | `26.3.1` | *(none)* | 8 blocks: `item_pipe`, `fluid_pipe`, `lv_cable`, `mv_cable`, `hv_cable`, `ev_cable`, `superconductor_cable`, `machine_extender` |
| `rftoolsbase-26.3-9.0.2.jar` | `rftoolsbase` | `26.3-9.0.2` | `mcjtylib` | 7 blocks: `machine_frame`, `machine_base`, `machine_infuser`, `information_screen`, `dimensionalshard_*` |
| `rftoolspower-26.3-10.0.2.jar` | `rftoolspower` | `26.3-10.0.2` | `mcjtylib`, `rftoolsbase` | 16 blocks: `coalgenerator`, `endergenic`, `pearl_injector`, `ender_monitor`, `blazing_generator`, `blazing_agitator`, `blazing_infuser`, `cell1`, `cell2`, `cell3`, `dimensionalcell`, `dimensionalcell_simple`, `dimensionalcell_advanced`, `power_monitor`, `power_level` |
| `rftoolsutility-26.3-10.0.0.jar` | `rftoolsutility` | `26.3-10.0.0` | `mcjtylib`, `rftoolsbase` | 28 blocks: `crafter1..3`, `spawner`, `matter_beamer`, `matter_booster`, `matter_transmitter`, `matter_receiver`, `dialing_device`, `environmental_controller`, `sensor`, `sequencer`, `logic`, `timer`, `invchecker`, `screen` |
| `rftoolsbuilder-26.3-10.0.0.jar` | `rftoolsbuilder` | `26.3-10.0.0` | `mcjtylib`, `rftoolsbase` | 27 blocks: `builder`, `composer`, `scanner`, `projector`, `mover`, `mover_controller`, `shield_block1..4`, `space_chamber`, `space_chamber_controller` |
| `xnet-26.3-10.0.1.jar` | `xnet` | `26.3-10.0.1` | `mcjtylib`, `rftoolsbase` | 17 blocks: `controller`, `router`, `wireless_router`, `terminal`, `connector`, `advanced_connector`, `netcable`, `antenna`, `antenna_base`, `antenna_dish`, `redstone_proxy` |
| `integrateddynamics-26.3-neoforge-1.33.4-2445.jar` | `integrateddynamics` | `1.33.4-2445` | `cyclopscore`, `commoncapabilities` | 66 blocks: `cable`, `coal_generator`, `energy_battery`, `drying_basin`, `mechanical_drying_basin`, `squeezer`, `mechanical_squeezer`, `logic_programmer`, `materializer`, `proxy`, `variablestore` |
| `integratedtunnels-26.3-neoforge-1.9.6-832.jar` | `integratedtunnels` | `1.9.6-832` | `cyclopscore`, `integrateddynamics`, `commoncapabilities` | 21 blocks: `part_exporter_item`, `part_exporter_fluid`, `part_exporter_energy`, `part_importer_item`, `part_importer_fluid`, `part_importer_energy`, `part_interface_item`, `part_interface_fluid`, `part_interface_energy`, `part_player_simulator` |
| `integratedterminals-26.3-neoforge-1.7.0-1098.jar` | `integratedterminals` | `1.7.0-1098` | `cyclopscore`, `integrateddynamics`, `commoncapabilities` | 4 blocks: `part_terminal_storage`, `part_terminal_crafting_job`, `chorus_glass`, `menril_glass` |
| `integratedcrafting-26.3-neoforge-1.4.7-883.jar` | `integratedcrafting` | `1.4.7-883` | `cyclopscore`, `integrateddynamics`, `commoncapabilities` | 4 blocks: `part_crafting_writer`, `part_interface_crafting`, `part_interface_crafting_attuned`, `part_interface_crafting_enumerated` |
| `tesseract-1.0.40-neoforge-mc26.3.jar` | `tesseract` | `1.0.40` | `supermartijn642corelib`, `supermartijn642configlib` | 1 block: `tesseract` |
| `wirelesschargers-1.0.10-neoforge-mc26.3.jar` | `wirelesschargers` | `1.0.10` | `supermartijn642corelib`, `supermartijn642configlib` | 4 blocks: `basic_wireless_block_charger`, `advanced_wireless_block_charger`, `basic_wireless_player_charger`, `advanced_wireless_player_charger` |
| `entangled-1.3.21a-neoforge-mc26.3.jar` | `entangled` | `1.3.21+a` | `supermartijn642corelib`, `supermartijn642configlib` | 1 block: `block` |
| `SimpleCopperPipes-2.2-mc26.3-neoforge.jar` | `simple_copper_pipes` | `2.2` | `frozenlib` | 16 blocks: `copper_pipe`, `copper_fitting`, `exposed_*`, `weathered_*`, `oxidized_*`, `waxed_*` |
| `hoppergadgetry-v26.3.1-mc26.3.x+neoforge.jar` | `hoppergadgetry` | `26.3.1` | `puzzleslib` | 3 blocks: `chute`, `duct`, `grated_hopper` |
| `EnhancedQuarries-neoforge-1.7.4.jar` | `enhanced_quarries` | `1.7.4` | `mcpitanlib` | 19 blocks: `normal_quarry`, `enhanced_quarry`, `fluid_quarry`, `optimum_quarry`, `enhanced_optimum_quarry`, `fluid_optimum_quarry`, `normal_pump`, `enhanced_pump`, `normal_filler`, `enhanced_filler`, `normal_builder`, `energy_generator` |
| `SolarGeneration-26.3-8.1.0.jar` | `solargeneration` | `8.1.0` | `edivadlib` | 7 blocks: `solar_panel_leadstone`, `solar_panel_hardened`, `solar_panel_redstone`, `solar_panel_signalum`, `solar_panel_resonant`, `solar_panel_advanced`, `solar_panel_ultimate` |
| `SimplePocketMachines-NeoForge-26.3-1.0.4.jar` | `pocketmachines` | `1.0.4` | *(none)* | Item-based pocket machines (no blockstates) |
| `logistics-0.8.13-a.1+mc26.3.neoforge.jar` | `logistics` | `0.8.13-a.1+mc26.3.neoforge` | *(none)* | 3 blockstate entries (`autom`, `for`, etc.) |
| `itemcollectors-1.1.12-neoforge-mc26.3.jar` | `itemcollectors` | `1.1.12` | `supermartijn642corelib`, `supermartijn642configlib` | 2 blocks: `basic_collector`, `advanced_collector` |

### 2.2 Storage, Logistics, Farming & Mob Processing Mods

| Jar File | `modId` | Version | Required Mod Deps | Key Block IDs (from `assets/<modid>/blockstates/`) |
|---|---|---|---|---|
| `toms_storage-26.3-2.12.3.jar` | `toms_storage` | `2.12.3` | *(none)* | 15 blocks: `storage_terminal`, `crafting_terminal`, `inventory_connector`, `inventory_cable`, `inventory_cable_connector`, `inventory_interface`, `inventory_proxy`, `basic_inventory_hopper`, `filing_cabinet`, `level_emitter`, `open_crate`, `trim` |
| `StorageDrawers-neoforge-26.3.0.2.jar` | `storagedrawers` | `26.3.0.2` | *(none)* | 151 blocks: `*_full_drawers_1/2/4`, `*_half_drawers_1/2/4`, `*_trim`, `controller`, `controller_slave`, `compacting_drawers_2/3`, etc. |
| `colossalchests-26.3-neoforge-1.8.16-322.jar` | `colossalchests` | `1.8.16-322` | `cyclopscore` | 25 blocks: `colossal_chest_*`, `chest_wall_*`, `interface_*` (`wood`/`copper`/`iron`/`silver`/`gold`/`diamond`/`obsidian`/`netherite`), `uncolossal_chest` |
| `DimStorage-26.3-10.1.2.jar` | `dimstorage` | `10.1.2` | `edivadlib` | 2 blocks: `dimensional_chest`, `dimensional_tank` |
| `largefluidtank-neoforge-26.30.4.jar` | `fluidtank` | `26.30.4` | *(none)* | 15 blocks: `tank_wood`, `tank_stone`, `tank_copper`, `tank_iron`, `tank_gold`, `tank_diamond`, `tank_emerald`, `tank_star`, `tank_void`, `chest_as_tank`, `creative` |
| `beyonddimensions-26.3-neoforge-0.7.32.jar` | `beyonddimensions` | `0.7.32` | *(none)* | 12 blocks: `net_control`, `net_terminal_block`, `net_interface`, `net_pathway`, `net_energy_pathway`, `net_hopper_block`, `net_pump_block`, `net_furnace_block`, `net_blast_furnace_block`, `net_smoker_block`, `dimensional_connect_block` |
| `ae2wtlib-26.3.2-beta.jar` | `ae2wtlib` | `26.3.2-beta` | `ae2` | Wireless terminal lib for AE2 |
| `cookingforblockheads-neoforge-26.3-26.3.0.2.jar` | `cookingforblockheads` | `26.3.0.2` | `balm` | 159 blocks: `*_cooking_table`, `*_oven`, `*_fridge`, `*_sink`, `*_counter`, `*_cabinet`, `*_connector`, `*_kitchen_floor`, `*_chicken_sink` |
| `farmingforblockheads-neoforge-26.3-26.3.0.2.jar` | `farmingforblockheads` | `26.3.0.2` | `balm` | 12 blocks: `market`, `shipping_bin`, `feeding_trough`, `chicken_nest`, `rabbit_trap`, `sprinkler`, `fishing_barrel`, `fertilized_farmland_*` |
| `easy_mob_farm-neoforge-26.3-11.1.0.jar` | `easy_mob_farm` | `11.1.0` | *(none)* | 17 blocks: `tier0..3_mob_farm_template`, `animal_plains_farm`, `bee_hive_farm`, `iron_golem_farm`, `monster_plains_cave_farm`, `nether_fortress_farm`, `end_farm`, `ocean_farm`, etc. |
| `easy-piglins-neoforge-1.1.8+26.3.jar` | `easy_piglins` | `1.1.8+26.3` | *(none)* | 1 block: `barterer` |
| `DarkUtilities-neoforge-MC26.3-26.3.0.1.jar` | `darkutils` | `26.3.0.1` | `bookshelf` | 48 blocks: `damage_plate`, `vector_plate*`, `filter_*`, `blank_plate`, `alert_plate`, `anchor_plate`, etc. |

### 2.3 Required Libraries & Dependency Jars in `hub-staging/`
- `mcjtylib-26.3-11.0.5.jar` (`mcjtylib`)
- `cyclopscore-26.3-neoforge-1.30.0-1196.jar` (`cyclopscore`)
- `commoncapabilities-26.3-neoforge-2.11.8-402.jar` (`commoncapabilities`)
- `puzzleslib-v26.3.18-mc26.3.x+neoforge.jar` (`puzzleslib`)
- `FrozenLib-3.0.3-mc26.3-neoforge.jar` (`frozenlib`)
- `balm-neoforge-26.3-26.3.0.3.jar` (`balm`)
- `Bookshelf-neoforge-MC26.3-26.3.0.4.jar` (`bookshelf`)
- `PigPen-neoforge-MC26.3-26.3.0.1.jar` (`pigpen`, dep of DarkUtilities on Modrinth)
- `Runelic-neoforge-MC26.3-26.3.0.1.jar` (`runelic`, dep of DarkUtilities on Modrinth)
- `Nyctography-neoforge-MC26.3-26.3.0.1.jar` (`nyctography`, dep of DarkUtilities on Modrinth)
- `EdivadLib-26.3-4.1.1.jar` (`edivadlib`)
- `mcpitanlib-4.0.9-26.3-neoforge.jar` (`mcpitanlib`)
- *(Plus the 5 overlap jars already in `run/compat-jars/`: `appliedenergistics2`, `guideme`, `ScalableCatsForce`, `supermartijn642configlib`, `supermartijn642corelib`)*

---

## 3. Famous Mods Checked — NO MC `26.3` Release Found Yet
Checked via Modrinth API v2 and Maven repositories (`modmaven.dev`, `maven.blamejared.com`, `maven.k-4u.nl`, `maven.covers1624.net`, `maven.createmod.net`, `maven.ftb.dev`, `maven.twelveiterations.com`, `maven.zerono.it`):

| Mod | Latest Available Versions Found | Where Checked |
|---|---|---|
| **Mekanism** (+ Generators / Additions / Tools) | `1.21.1` (`10.7.19.85`) | Modrinth, `modmaven.dev` |
| **Modern Industrialization** | `1.21.1` | Modrinth |
| **Oritech** | `26.1.2` | Modrinth |
| **Industrial Foregoing** (+ Titanium) | `1.21.1` / `26.1.2` | Modrinth |
| **Ender IO** | `26.1.2` | Modrinth |
| **Immersive Engineering** | `1.21.1` (`12.4.3-pre.15`) | `maven.blamejared.com` |
| **Create** | `1.21.1` | Modrinth, `maven.createmod.net` |
| **PneumaticCraft: Repressurized** | `1.21.1` | Modrinth |
| **Extreme Reactors** (`zerocore`) | `1.21.1` | Modrinth (`maven.zerono.it` SSL EOF) |
| **Modular Routers** | `26.2` | Modrinth |
| **Refined Storage** (+ ExtraStorage) | `26.1.2` | Modrinth, `modmaven.dev` |
| **Functional Storage** | `26.1.2` | Modrinth |
| **Iron Furnaces** | `26.1.2` | Modrinth |
| **Iron Chests** | `26.2` | Modrinth |
| **Mystical Agriculture** (+ Cucumber / Agradditions) | `26.1.2` | Modrinth, `maven.blamejared.com` |
| **Botany Pots** | `1.21.1` | Modrinth, `maven.blamejared.com` |
| **Supplementaries** | `1.21.1` | Modrinth |
| **Quark** | `1.21.1` | Modrinth |
| **Ender Storage** | `1.21.1` / `1.19` | Modrinth, `maven.covers1624.net` |
| **Thermal Foundation / Expansion / CoFH Core** | `<1.21` (no 26.x on Modrinth) | Modrinth |
| **AppFlux / PackagedAuto / Hostile Neural Networks** | `26.1.2` / `1.21.1` | Modrinth |
| **FTB Chunks** | `26.1.2.11` | `maven.ftb.dev` |
