# FIX-1 trace (spec item → file:line)

Path prefix: `src/main/java/dev/jackmeds/freezefactory/`

| Item | Location |
|---|---|
| §2.3 audit item 2: hopper pointing into the box, or directly below it and pulling up. Matched with `instanceof HopperBlock` plus `hasProperty(FACING_HOPPER)`, so modded subclasses such as `copperhopper:copper_hopper` (`CohoBlock extends HopperBlock`) are caught | `server/BoundaryAudit.java` `leaksThrough` (block ②) |
| §2.3 audit item 2: dropper or dispenser, matched with `instanceof DispenserBlock` (`DropperBlock extends DispenserBlock`) | `server/BoundaryAudit.java` `leaksThrough` |
| §2.3 audit item 2: crafter, matched with `instanceof CrafterBlock` plus `hasProperty(ORIENTATION)` | `server/BoundaryAudit.java` `leaksThrough` |
| §2.3 audit item 3: comparator, matched with `instanceof ComparatorBlock` plus `hasProperty(HORIZONTAL_FACING)` | `server/BoundaryAudit.java` `isComparatorFacing` |
| Anchor added: `HopperBlock` | `docs/API_ANCHORS.md` (last row) |

Checked with javap against `copper-hopper-neoforge-0.25.2+26.3.jar`:

- `CohoBlock extends HopperBlock`.
- `CohoBlockEntity extends HopperBlockEntity`. It therefore uses vanilla's hopper transfer, which Track A's `HopperBlockEntityMixin` (`getContainerOrHandlerAt`) already isolates.
