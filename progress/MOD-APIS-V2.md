# MOD-APIS-V2 — Verified 26.3 NeoForge Compat Mod APIs & Blacklist IDs

All 43 jars (29 mod jars + 14 prerequisite library jars) are staged in `run/compat-jars/` with unique `<slug>*.jar` prefixes and verified via `unzip -tq`.

---

## 1. Verified Blacklist Block IDs (`assets/<modid>/blockstates/*.json`)

- **`mekanism`**:
  - `mekanism:digital_miner`
  - `mekanism:dimensional_stabilizer`
  - `mekanism:quantum_entangloporter`
  - `mekanism:teleporter`
- **`rftoolsbuilder`**:
  - `rftoolsbuilder:builder`
  - `rftoolsbuilder:mover`, `rftoolsbuilder:invisible_mover`, `rftoolsbuilder:mover_control`, `rftoolsbuilder:mover_control2`, `rftoolsbuilder:mover_control3`, `rftoolsbuilder:mover_control4`, `rftoolsbuilder:mover_controller`, `rftoolsbuilder:mover_status`
  - `rftoolsbuilder:space_chamber`, `rftoolsbuilder:space_chamber_controller`
  - `rftoolsbuilder:vehicle_builder`
- **`rftoolsutility`**:
  - `rftoolsutility:matter_transmitter`
  - `rftoolsutility:matter_receiver`
  - `rftoolsutility:spawner`
- **`rftoolspower`**:
  - `rftoolspower:dimensionalcell`, `rftoolspower:dimensionalcell_simple`, `rftoolspower:dimensionalcell_advanced`, `rftoolspower:dimensionalcell_creative`
- **`enhanced_quarries`**:
  - `enhanced_quarries:normal_quarry`, `enhanced_quarries:enhanced_quarry`, `enhanced_quarries:optimum_quarry`, `enhanced_quarries:enhanced_optimum_quarry`, `enhanced_quarries:fluid_quarry`, `enhanced_quarries:fluid_optimum_quarry`, `enhanced_quarries:experimental_quarry_type_a`
  - `enhanced_quarries:normal_pump`, `enhanced_quarries:enhanced_pump`
  - `enhanced_quarries:normal_filler`, `enhanced_quarries:enhanced_filler`, `enhanced_quarries:enhanced_filler_with_chest`
  - `enhanced_quarries:normal_builder`, `enhanced_quarries:normal_scanner`, `enhanced_quarries:normal_library`, `enhanced_quarries:normal_marker`, `enhanced_quarries:backup_marker`, `enhanced_quarries:frame`, `enhanced_quarries:energy_generator`
- **`tesseract`**:
  - `tesseract:tesseract`
- **`entangled`**:
  - `entangled:block`
- **`ae2`**:
  - `ae2:spatial_io_port`, `ae2:spatial_pylon`, `ae2:spatial_anchor` (confirmed present in 26.3!)
  - `ae2:quantum_ring`, `ae2:quantum_link`
- **`powah`**:
  - `powah:ender_cell_starter`, `powah:ender_cell_basic`, `powah:ender_cell_hardened`, `powah:ender_cell_blazing`, `powah:ender_cell_niotic`, `powah:ender_cell_spirited`, `powah:ender_cell_nitro`
  - `powah:ender_gate_starter`, `powah:ender_gate_basic`, `powah:ender_gate_hardened`, `powah:ender_gate_blazing`, `powah:ender_gate_niotic`, `powah:ender_gate_spirited`, `powah:ender_gate_nitro`
- **`enderio`**:
  - `enderio:powered_spawner`, `enderio:vacuum_chest`, `enderio:xp_vacuum`, `enderio:farming_station`

---

## 2. Headless Setup & Capability Details (21 New/Upgraded Tests)

### 1. `mekanism-core` (`mekanism`)
- **Capabilities**: `mekanism.common.capabilities.Capabilities` delegates directly to NeoForge `Capabilities.Energy.BLOCK` (`EnergyHandler`), `Capabilities.Item.BLOCK` (`ResourceHandler<ItemResource>`), `Capabilities.Fluid.BLOCK`.
- **CRITICAL Headless Gotcha (`TileComponentConfig` / `AttachedSideConfig`)**:
  - `ConfigInfo` initializes **all sides to `DataType.NONE`** in `TileEntityMekanism`. Default side config (`AttachedSideConfig.ELECTRIC_MACHINE`) is stored as a `DataComponent` on the `Item` (`BlockItem`) and applied via `applyImplicitComponents`!
  - If placed via `level.setBlock(...)`, **you MUST call `be.applyComponentsFromItemStack(new ItemStack(block))`** (or place via `BlockItem`) so `SIDE_CONFIG` is populated!
  - Once applied (`LightConfigInfo.MACHINE` + `INPUT_ONLY` for Energy):
    - **Energy**: all 6 sides accept `DataType.INPUT`.
    - **Item**: all sides default to `DataType.INPUT` EXCEPT `RelativeSide.RIGHT` = `DataType.OUTPUT` and `RelativeSide.BACK` = `DataType.ENERGY` (`isEjecting = false`).
    - When `facing=north`: `UP/DOWN/NORTH/WEST` = item `INPUT`, `EAST` (`RIGHT`) = item `OUTPUT`, `SOUTH` (`BACK`) = energy slot.
- **Transmitters**: `mekanism:basic_universal_cable` (`TileEntityUniversalCable`) and `mekanism:basic_logistical_transporter` (`TileEntityLogisticalTransporter`) extend `TileEntityTransmitter` and expose `Capabilities.Energy.BLOCK` / `Capabilities.Item.BLOCK` on all 6 faces.

### 2. `mekanism-generators` (`mekanismgenerators`)
- **`mekanismgenerators:heat_generator`** (`TileEntityHeatGenerator extends TileEntityGenerator`):
  - Passive lava boost (`getBoost()`): checks all 6 adjacent blocks for `minecraft:lava`. Also accepts burnable fuel in `fuelSlot`.
  - **Energy output side**: `TileEntityGenerator.ENERGY_SIDES` = `Set.of(RelativeSide.FRONT)`. When `facing=north`, `NORTH` face exposes/pushes FE (`Capabilities.Energy.BLOCK`).
- **`mekanismgenerators:solar_generator`** (`TileEntitySolarGenerator`):
  - **Energy output side**: `RelativeSide.BOTTOM` (`Direction.DOWN`). Requires sky access (`checkCanSeeSun()`) + daytime.
- **Reactor/Turbine Block IDs**:
  - Fission: `mekanismgenerators:fission_reactor_casing`, `fission_reactor_port`, `fission_fuel_assembly`, `fission_reactor_logic_adapter`
  - Fusion: `mekanismgenerators:fusion_reactor_controller`, `fusion_reactor_frame`, `fusion_reactor_port`, `fusion_reactor_logic_adapter`
  - Turbine: `mekanismgenerators:turbine_casing`, `turbine_valve`, `turbine_vent`, `turbine_rotor`

### 3. `powah` (upgraded)
- **`powah:furnator_starter`** (`FurnatorBlockEntity extends PowahBaseGeneratorBlockEntity`):
  - Exposes `Capabilities.Item.BLOCK` (slot 1 or 0 accepts coal/charcoal) and `Capabilities.Energy.BLOCK` on all sides; auto-pushes FE to adjacent `EnergyHandler` neighbors on tick.
- **`powah:energizing_orb`** + **`powah:energizing_rod_starter`**:
  - `EnergizingRodBlock.onPlace` scans `±energizing_range` around the rod and auto-links `orbPos`. **Place `energizing_orb` first, then `energizing_rod_starter` within 2 blocks**; feed FE into the rod via `Capabilities.Energy.BLOCK`.
  - `EnergizingOrbBlockEntity` (`Capabilities.Item.BLOCK`, 7 slots): slot `0` = output (`canInsert(0)` is `false`, `canExtract(0)` is `true`), slots `1..6` = inputs (limit 1 item per slot).
  - Verified recipe (`data/powah/recipe/energizing/energized_steel.json`): `minecraft:iron_ingot` + `minecraft:gold_ingot` + `10000` FE -> `2x powah:steel_energized`.
- **`powah:reactor_starter`** (`ReactorBlockEntity`, `BooleanProperty CORE`):
  - 3x4x3 multiblock auto-built by `Builder` from 36 `ReactorBlock` items; when `CORE == true`, exposes `Capabilities.Energy.BLOCK` and `Capabilities.Item.BLOCK`.

### 4. `enderio` (`enderio`)
- **CRITICAL Capacitor Requirement (`PoweredMachineBlockEntity`)**:
  - `requiresCapacitor()` is `true` for `stirling_generator`, `alloy_smelter`, `sag_mill`. Without a capacitor (`enderio:basic_capacitor`) in the `CAPACITOR` slot, `getMaxEnergyStored()` is `0` and `canAcceptTask()` / energy storage will not work!
  - Insert `enderio:basic_capacitor` via `Capabilities.Item.BLOCK` (accepts capacitor into the `CAPACITOR` slot).
- **Default `IOConfig`**: `MachineBlockEntity.getDefaultIOConfig()` returns `IOConfig.empty()` (`IOMode.NONE` on all sides), which allows external `Capabilities.Item.BLOCK` / `Capabilities.Energy.BLOCK` insertion & extraction.
- **Blocks**:
  - `enderio:stirling_generator`: `FUEL` + `CAPACITOR` slots, pushes FE to adjacent consumers.
  - `enderio:alloy_smelter` / `enderio:sag_mill`: `INPUTS` + `OUTPUT` + `CAPACITOR` slots.
  - `enderio:basic_capacitor_bank`: exposes `Capabilities.Energy.BLOCK` on all sides.
  - `enderio:conduit` (`ConduitBundleBlockEntity`): empty bundle block; requires conduit data (`enderio:energy`, `enderio:item`, etc.).

### 5. `ae2-core` (`ae2`)
- **`ae2:charger`** (`ChargerBlockEntity extends AENetworkedPoweredBlockEntity`):
  - `getGridConnectableSides`: all sides EXCEPT `FRONT`.
  - Exposes `Capabilities.Item.BLOCK` (1-slot inventory) and `Capabilities.Energy.BLOCK`.
  - Verified recipe (`data/ae2/recipe/charger/charged_certus_quartz_crystal.json`): `ae2:certus_quartz_crystal` -> `ae2:charged_certus_quartz_crystal`.
  - **Headless power**: Place `ae2:crystal_resonance_generator` adjacent to `ae2:charger` (not on `FRONT`, e.g. `UP` or `BACK`) — it generates AE power passively with no fuel!
- **`ae2:inscriber`** (`InscriberBlockEntity`): sided `Capabilities.Item.BLOCK` (top/bottom/sides) + `Capabilities.Energy.BLOCK` + grid connectable.
- **`ae2:cable_bus`** (`CableBusBlockEntity`): empty container block until parts/cables are added.

### 6. `energizedpower` (`energizedpower`)
- **`energizedpower:coal_engine`** (`CoalEngineBlockEntity`): exposes `Capabilities.Item.BLOCK` (accepts coal) and `Capabilities.Energy.BLOCK` on all sides.
- **`energizedpower:crusher`** (`CrusherBlockEntity`): `initDefaultSlotConfiguration` sets ALL `RelativeDirection`s to slot group `2` (both input & output!). Exposes `Capabilities.Item.BLOCK` and `Capabilities.Energy.BLOCK` on all sides. (e.g. `minecraft:deepslate` -> `minecraft:cobbled_deepslate`).
- **`energizedpower:powered_furnace`** / **`energizedpower:compressor`**: expose `Capabilities.Item.BLOCK` and `Capabilities.Energy.BLOCK` on all sides.
- **`energizedpower:copper_cable`** (`CableBlockEntity`): exposes `Capabilities.Energy.BLOCK` on all sides and transfers FE between connected producers & consumers.
- **`energizedpower:item_conveyor_belt`** (`ItemConveyorBeltBlockEntity`): exposes `Capabilities.Item.BLOCK` on all sides (front = extract, others = insert).

### 7. `moderndynamics` (`moderndynamics`)
- **`moderndynamics:lv_cable`** (`EnergyPipeBlockEntity extends PipeBlockEntity`): exposes `Capabilities.Energy.BLOCK` on all sides and transfers FE across connected network.
- **`moderndynamics:item_pipe`** (`ItemPipeBlockEntity`): pipe network node (`PipeBlockEntity`).
- **`moderndynamics:machine_extender`** (`MachineExtenderBlockEntity`): forwards `Capabilities.Energy.BLOCK` / `Capabilities.Item.BLOCK` / `Capabilities.Fluid.BLOCK` from adjacent block.

### 8. `rftoolspower` (`rftoolspower`)
- **`rftoolspower:coalgenerator`** (`CoalGeneratorTileEntity`): exposes `Capabilities.Item.BLOCK` (`SLOT_COALINPUT = 0`) and `Capabilities.Energy.BLOCK` on all sides; `handleSendingEnergy()` pushes FE to adjacent `EnergyHandler` neighbors automatically (no redstone needed by default).
- **`rftoolspower:cell1`** (`PowerCellTileEntity`): exposes `Capabilities.Energy.BLOCK` on all sides.

### 9. `rftoolsutility` (`rftoolsutility`)
- **`rftoolsutility:timer`** (`TimerTileEntity`): ticks on server (`tickOnServer()`) and emits redstone pulse via `getRedstoneOutput(...)` every `delay` ticks (configurable, no energy required).
- **`rftoolsutility:crafter1`**: exposes `Capabilities.Item.BLOCK` and `Capabilities.Energy.BLOCK`.

### 10. `xnet` (`xnet`)
- **Exact Block IDs**: `xnet:controller` (`TileEntityController`), `xnet:connector` (`ConnectorTileEntity`), `xnet:netcable` (`NetCableBlock`), `xnet:advanced_connector`. (Note: `xnet:netcable_blue` etc. are `Item`s, not `Block`s.)
- Both `xnet:controller` and `xnet:connector` expose `Capabilities.Energy.BLOCK`.

### 11. `integratedtunnels` / `integrateddynamics`
- **`integrateddynamics:coal_generator`** (`BlockEntityCoalGenerator`): exposes `Capabilities.Item.BLOCK` (`SLOT_FUEL = 0`) and `Capabilities.Energy.BLOCK`; generates FE from coal and pushes to `IEnergyNetwork` / adjacent `EnergyHandler`.
- **`integrateddynamics:mechanical_drying_basin`** (`BlockEntityMechanicalDryingBasin`): exposes `Capabilities.Energy.BLOCK` and `Capabilities.Item.BLOCK`.
- **`integrateddynamics:drying_basin`** & **`integrateddynamics:cable`**: passive basin & cable network block.

### 12. `sophisticated-storage` (`sophisticatedstorage`)
- **`sophisticatedstorage:barrel`** (`BarrelBlockEntity extends StorageBlockEntity`): exposes `Capabilities.Item.BLOCK` on all sides.
- Upgrade item IDs: `sophisticatedstorage:compacting_upgrade`, `sophisticatedstorage:advanced_compacting_upgrade`.

### 13. `storagedrawers` (`storagedrawers`)
- **`storagedrawers:compacting_drawers_3`** (`BlockEntityDrawersComp$Slot3`): exposes `Capabilities.Item.BLOCK` on all sides (3 linked slots: slot 0 = compressed e.g. `iron_block`, slot 1 = base e.g. `iron_ingot`, slot 2 = nugget e.g. `iron_nugget`). Inserting 9 `iron_ingot` allows extracting 1 `iron_block` or 81 `iron_nugget`.

### 14. `toms-storage` (`toms_storage`)
- **`toms_storage:inventory_connector`** (`InventoryConnectorBlockEntity`): detects adjacent inventories (`minecraft:chest`, etc.) on `updateServer()` tick and exposes merged `Capabilities.Item.BLOCK`!
- **`toms_storage:inventory_cable`**: extends connector reach across cables.
- **`toms_storage:basic_inventory_hopper`** (`BasicInventoryHopperBlockEntity`): transfers items between adjacent `Capabilities.Item.BLOCK` inventories on `updateServer()`.

### 15. `easy-villagers` (`easy_villagers`)
- **`easy_villagers:iron_farm`** (`IronFarmTileentity extends VillagerTileentity`): exposes `Capabilities.Item.BLOCK` (`getItemHandler()`, output-only delegate) and `getOutputInventory()` (`Container`).
- **`easy_villagers:farmer`** (`FarmerTileentity`): same `VillagerTileentity` base (`setVillager(ItemStack)`).

### 16. `easy-mob-farm` (`easy_mob_farm`)
- **`easy_mob_farm:creative_mob_farm`** / **`easy_mob_farm:iron_golem_farm`** (`MobFarmBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer`): implements `WorldlyContainer` (`Container`), ticks via `MobFarmBlockEntity.serverTick(...)`.

### 17. `hoppergadgetry` (`hoppergadgetry`)
- Blocks: `hoppergadgetry:chute`, `hoppergadgetry:duct`, `hoppergadgetry:grated_hopper`.
- All 3 BlockEntities (`ChuteBlockEntity`, `DuctBlockEntity`, `GratedHopperBlockEntity`) extend `net.minecraft.world.level.block.entity.HopperBlockEntity` (implementing `net.minecraft.world.Container`).
- `HopperGadgetryNeoForge.registerCapabilities()` explicitly registers `Capabilities.Item.BLOCK` for `GRATED_HOPPER_BLOCK_ENTITY_TYPE` and `DUCT_BLOCK_ENTITY_TYPE` (all 3 also work as `Container`).

### 18. `simple-copper-pipes` (`simple_copper_pipes`)
- Blocks: `simple_copper_pipes:copper_pipe`, `simple_copper_pipes:copper_fitting` (plus weathered/waxed variants).
- Both `CopperPipeBlockEntity` and `CopperFittingBlockEntity` extend `AbstractSimpleCopperBlockEntity extends RandomizableContainerBlockEntity implements net.minecraft.world.Container`.
- `SimpleCopperPipesNeoForge` does **not** register `Capabilities.Item.BLOCK` — interact via `Container` (`be instanceof Container`), or vanilla hopper/dispenser interaction!
