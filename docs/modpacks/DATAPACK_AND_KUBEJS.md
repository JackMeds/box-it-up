# Box It Up (BIU) / FreezeFactory — Datapack & KubeJS Modpack Guide (MC 26.3 / v0.2.0)

## 1. Overview

FreezeFactory / **Box It Up (BIU)** supports server-authoritative multiblock definitions loaded from datapacks and optional KubeJS scripts. Compared to player-sampled factories, datapack templates provide:

- **Hot-reload support (`/reload`)** without restarting the server, including automatic tag re-resolution (`#c:...`, `#minecraft:...`) and player preset blueprint hydration.
- **4-way horizontal rotation matching** (`NONE`, `CLOCKWISE_90`, `CLOCKWISE_180`, `COUNTERCLOCKWISE_90`) directly from a `freezefactory:controller` or by right-clicking an unsealed controller with a preset `freezefactory:blueprint`.
- **Deterministic multi-recipe execution** (`MultiRecipeExecutor`) under a single root transaction (`Transaction.openRoot()`) with nested per-cycle rollback safety.
- **Tier 3 server authority** (`allow_unseal_to_blocks: false`) to prevent players from unsealing preset black-box multiblocks into physical blocks, plus custom `default_display_style` defaults.

---

## 2. Datapack File Layout

Place multiblock definitions inside any datapack under:

```text
data/<namespace>/freezefactory/multiblocks/<id>.json
```

If `"id"` is omitted from the JSON root, FreezeFactory automatically assigns `<namespace>:<id>` from the file path (for example, `data/modpack/freezefactory/multiblocks/alloy_smelter.json` becomes `modpack:alloy_smelter`). Definitions are loaded in deterministic sorted order by resource location; if two files declare the same explicit `"id"`, the later definition overwrites the earlier one and logs a warning.

You can also grant players a preset blueprint pointing to a datapack multiblock using Minecraft 26.3 data components:

```mcfunction
/give @p freezefactory:blueprint[freezefactory:blueprint_id="modpack:alloy_smelter"]
```

When inserted into a `freezefactory:assembler` or synced to a player on login/reload, the server automatically hydrates `freezefactory:blueprint_data` from the server-authoritative datapack template.

---

## 3. JSON Schema Reference

| Field | Type | Required | Default | Description |
|---|---|---|---|---|
| `id` | `Identifier` string | No | `<namespace>:<file_id>` | Unique multiblock template ID. |
| `pattern` | `string[][]` | **Yes** | — | 3D block layout: outer array = `Y` layers (bottom-to-top), middle array = `Z` rows (north-to-south), characters = `X` columns (west-to-east). Each axis must be `1..16`, rectangular across all layers/rows. `' '` (space) matches air when unmapped in `key`. |
| `key` | `map<char, Matcher>` | **Yes** | — | Single-character symbol mappings. Every non-space character in `pattern` must appear in `key`. Value can be `"namespace:block"`, `"#namespace:tag"`, or `{ "block" \| "tag": "...", "properties": { ... } }`. |
| `recipes` | `MultiRecipeEntry[]` | **Yes** | — | Non-empty ordered list of black-box recipe entries executed by `MultiRecipeExecutor`. Each entry accepts optional `name` (`string`), optional `inputs` (`ChannelResourceSpec[]`), optional `outputs` (`ChannelResourceSpec[]`), required `ticks` (`long > 0`), and optional per-recipe `extra_channels` (`map<Identifier, Json>`). |
| `default_display_style` | string | No | `"monochrome"` | Default seal visual shell when the controller has no manual wrench override: `"monochrome"`, `"armored"`, `"barrier"`, `"glint"`, `"frost"`, `"minimal"`. |
| `allow_unseal_to_blocks` | boolean | No | `true` | If `false`, sneak-right-click or redstone rising edge cannot unseal a `SEALED` controller back into blocks (admin `/biu unsealall` and controller block removal still clean up safely). |
| `extra_channels` | `map<Identifier, Json>` | No | `{}` | Reserved per-multiblock metadata map for extended resource channels (`freezefactory:fluid`, `freezefactory:energy`, or custom SPI channels). |

### Sealable Structure Requirement

For a template to be sealable and hydratable into a blueprint, its `pattern` + `key` must contain:
- Exactly **1** `freezefactory:controller`
- Exactly **1** `freezefactory:input_port`
- Exactly **1** `freezefactory:output_port`

### Annotated Example

```json
{
  "id": "modpack:dual_smelter",
  "pattern": [
    [
      "CFI",
      "BBO"
    ]
  ],
  "key": {
    "C": "freezefactory:controller",
    "I": {
      "block": "freezefactory:input_port",
      "properties": {
        "facing": "south"
      }
    },
    "O": {
      "block": "freezefactory:output_port",
      "properties": {
        "facing": "west"
      }
    },
    "F": {
      "block": "minecraft:furnace",
      "properties": {
        "facing": "south"
      }
    },
    "B": "#minecraft:stone_bricks"
  },
  "recipes": [
    {
      "name": "iron_smelt",
      "inputs": [
        {
          "type": "freezefactory:item",
          "resource": { "id": "minecraft:raw_iron" },
          "count": 2
        }
      ],
      "outputs": [
        {
          "type": "freezefactory:item",
          "resource": { "id": "minecraft:iron_ingot" },
          "count": 2
        }
      ],
      "ticks": 200
    },
    {
      "name": "gold_smelt",
      "inputs": [
        {
          "type": "freezefactory:item",
          "resource": { "id": "minecraft:raw_gold" },
          "count": 1
        }
      ],
      "outputs": [
        {
          "type": "freezefactory:item",
          "resource": { "id": "minecraft:gold_ingot" },
          "count": 1
        }
      ],
      "ticks": 200
    }
  ],
  "default_display_style": "armored",
  "allow_unseal_to_blocks": false,
  "extra_channels": {
    "freezefactory:fluid": {
      "reserved": true
    }
  }
}
```

---

## 4. Extensible Resource Channels (`ResourceChannelRegistry` SPI)

Each `inputs` / `outputs` entry in `MultiRecipeEntry` uses `ChannelResourceSpec`:

| Field | Type | Default | Description |
|---|---|---|---|
| `type` | `Identifier` | `"freezefactory:item"` | Known channel ID registered in `ResourceChannelRegistry`. |
| `resource` | `ItemResource` | omitted | Required when `type` is `"freezefactory:item"`. |
| `fluid` | `FluidResource` | omitted | Reserved schema field for `"freezefactory:fluid"`. |
| `count` | positive `long` | **required** | Quantity extracted/inserted per recipe cycle (`> 0`). |
| `extra` | `JsonElement` | omitted | Arbitrary per-entry metadata for custom channels. |

Built-in channels:
- **`freezefactory:item`** — **Active** in v0.2.0 (`ItemChannel`). Extracts from `input_port` and inserts into `output_port` transactionally.
- **`freezefactory:fluid`** — **Reserved** (`isActive() == false`). Schema and `ExecutorChannelSlot` metadata are preserved cleanly without blocking item execution.
- **`freezefactory:energy`** — **Reserved** (`isActive() == false`). Schema and `ExecutorChannelSlot` metadata are preserved cleanly without blocking item execution.

Addon mods can register custom `ResourceChannelRegistry.ChannelHandler<T>` implementations during mod setup to activate additional channels without altering `Recipe`, `SealBox`, or datapack schemas.

---

## 5. Multi-Recipe Execution & 4-Way Rotation Matching

### Deterministic Multi-Recipe Execution (`MultiRecipeExecutor`)
1. On each poll interval (`FFConfig.pollTicks()`), `MultiRecipeExecutor` opens a single root `Transaction.openRoot()`.
2. Recipe entries are evaluated **strictly in list order (`0 .. n-1`)**.
3. Each entry maintains an independent `progressTicks[i]` timer so a starved recipe never stalls other entries in the table.
4. Every ready cycle executes inside a nested `Transaction.open(rootTx)`:
   - All active inputs are extracted from `input_port`; all active outputs are inserted into `output_port`.
   - If any input is short or any output slot is full, the nested transaction closes uncommitted and rolls back **only that cycle**, guaranteeing zero item loss and zero duplication.

### 4-Way Horizontal Rotation Matching
When a player right-clicks or redstone-pulses an unsealed `freezefactory:controller` (or right-clicks it with a preset `freezefactory:blueprint`):
1. FreezeFactory tests `Rotation.NONE`, `CLOCKWISE_90`, `CLOCKWISE_180`, and `COUNTERCLOCKWISE_90` anchored at the controller position.
2. Each world block state is inverse-rotated (`worldState.rotate(level, worldPos, rot.getInverse())`) back into canonical `NORTH` orientation before checking `BlockMatcher` (`block` / `#tag` + `StatePropertiesPredicate`).
3. Once matched, boundary validation and boundary leak audit run against the explicit `[minPos, maxPos]` box; on pass, the factory seals directly into `SealState.SEALED` using `MultiRecipeExecutor` without requiring a sampling phase.

---

## 6. Exporting Existing Factories (`/biu blueprint export <id>`)

Operators (`Commands.LEVEL_GAMEMASTERS`) can export factories directly into datapack-ready JSON using either command alias:

```text
/biu blueprint export <id>
/freezefactory blueprint export <id>
```

### Target Resolution Order
1. **Targeted or nearby `SEALED` controller** (crosshair raycast first, then closest `SEALED` box within 8 blocks). Preserves multi-recipe tables and `allow_unseal_to_blocks` when exported from a datapack-sealed controller.
2. **Held imprinted `freezefactory:blueprint`** (main hand, then offhand).
3. **Loaded datapack/KubeJS multiblock definition** matching `<id>`.

### Export Path & Safe ID Rules
- Valid `<id>` format: `^[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}$` (normalized to lowercase; `..`, `/`, `\`, `:`, whitespace, and NUL bytes are rejected).
- Output path: `config/freezefactory/exported_blueprints/<id>.json`.
- When converting in-world blocks into key matchers, `BlueprintExporter` omits transient runtime blockstate properties (`lit`, `open`, `triggered`, `crafting`, `powered`) so exported templates match regardless of active block animation state.

---

## 7. KubeJS Integration (Soft Dependency)

FreezeFactory ships an isolated soft-dependency bridge under `dev.jackmeds.freezefactory.compat.kubejs` that is activated **only** when `ModList.get().isLoaded("kubejs")` is `true` (zero KubeJS classloading or runtime overhead when KubeJS is absent).

### Option A: NeoForge Reload Event (`NativeEvents`)

Subscribe to `KubeJSMultiblockEvent` in a KubeJS server script (`kubejs/server_scripts/biu_multiblocks.js`):

```javascript
NativeEvents.onEvent('dev.jackmeds.freezefactory.compat.kubejs.KubeJSMultiblockEvent', event => {
  event.create('modpack:kubejs_smelter')
    .pattern([
      ['CFI', 'BBO']
    ])
    .where('C', 'freezefactory:controller')
    .where('I', 'freezefactory:input_port', { facing: 'south' })
    .where('O', 'freezefactory:output_port', { facing: 'west' })
    .where('F', 'minecraft:furnace', { facing: 'south' })
    .where('B', '#minecraft:stone_bricks')
    .recipe({ 'minecraft:raw_iron': 2 }, { 'minecraft:iron_ingot': 2 }, 160)
    .displayStyle('barrier')
    .allowUnsealToBlocks(false)
    .extraChannel('freezefactory:fluid', '{"reserved":true}')
    .buildAndRegister();
});
```

Builder & event methods validate definitions eagerly via `MultiblockDefinition.validate(...)` (`build()`, `registerDefinition(...)`, and `KubeJSBridge.registerMultiblock(...)`).

### Option B: Direct JSON, Persistent Bridge & `ServiceLoader` SPI

- **Reload-scoped JSON**: `KubeJSBridge.onReload(event => event.registerJson(id, json))`
- **Persistent registration**: `KubeJSBridge.registerMultiblock(definition)`, `KubeJSBridge.registerJson(id, json)` (or with `HolderLookup.Provider`), `KubeJSBridge.unregisterMultiblock(id)`, and `KubeJSBridge.clearPersistentMultiblocks()`
- **Addon SPI**: Implement `dev.jackmeds.freezefactory.compat.kubejs.KubeJSMultiblockProvider` and declare it via `META-INF/services/dev.jackmeds.freezefactory.compat.kubejs.KubeJSMultiblockProvider` (invoked automatically during `collectOnReload` when KubeJS is loaded)

```javascript
const KubeJSBridge = Java.loadClass('dev.jackmeds.freezefactory.compat.kubejs.KubeJSBridge');

KubeJSBridge.onReload(event => {
  event.registerJson('modpack:json_smelter', JSON.stringify({
    pattern: [['CFI', 'BBO']],
    key: {
      C: 'freezefactory:controller',
      I: { block: 'freezefactory:input_port', properties: { facing: 'south' } },
      O: { block: 'freezefactory:output_port', properties: { facing: 'west' } },
      F: { block: 'minecraft:furnace', properties: { facing: 'south' } },
      B: '#minecraft:stone_bricks'
    },
    recipes: [
      {
        inputs: [{ type: 'freezefactory:item', resource: { id: 'minecraft:cobblestone' }, count: 4 }],
        outputs: [{ type: 'freezefactory:item', resource: { id: 'minecraft:stone' }, count: 4 }],
        ticks: 100
      }
    ],
    default_display_style: 'frost',
    allow_unseal_to_blocks: true
  }));
});
```
