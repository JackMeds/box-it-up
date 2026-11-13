# FIX-3: Catch modded `HopperBlockEntity` / `Hopper` BlockEntities with 0 slots and non-`HopperBlock` block (`hoppergadgetry:chute`)

- **DoD**: `scripts/accept.sh FIX-3` exits 0 (and tags `gate-FIX-3-pass`)
- **Allowed paths**:
  - `src/main/java/dev/jackmeds/freezefactory/server/BoundaryAudit.java`
  - `docs/API_ANCHORS.md`
  - `progress/FIX-3*`
- **Spec**: `docs/PLAN.md` §2.3
- **Budget**: 20m
