# FIX-2 trace (spec item → file:line)

Path prefix: `src/main/java/dev/jackmeds/freezefactory/`

| Item | Location |
|---|---|
| §2.3 audit rule ①: flag external neighbor exposing item/fluid/energy capability or container transfer (`WorldlyContainer` slots on `towardBox`, or plain `Container` with `getContainerSize() > 0`) against an in-box surface BE | `server/BoundaryAudit.java:70-76`, `server/BoundaryAudit.java:104-114` |
| Anchors verified (already present in `docs/API_ANCHORS.md`): `net.minecraft.world.Container`, `net.minecraft.world.WorldlyContainer`, `net.minecraft.world.level.block.entity.BlockEntity` | `docs/API_ANCHORS.md:80-81,85` |
