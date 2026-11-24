# CR-3 Task Definition & Tracking

## 1. DoD (Definition of Done)
1. CR-3 spec (`docs/cr/CR-3.md`), `docs/API_ANCHORS.md` anchors verified, and `stage0-cr3` baseline tagged.
2. Dual-tier silent auto-takeover engine (`L1_IDLE_SLEEP` + `L2_ACTIVE_VIRTUAL` single furnace & small cluster) with instant wake-on-touch/change, exemption persistence, and zero curtain obstruction.
3. `freezefactory:seal_wrench` item, tooltips for all 4 items, `/freezefactory silent status|wakeall`, and Jade silent display.
4. 5 existing bugfixes (`SamplingSessionImpl`, `PortBlock`, `BoxValidation`, `ClientPreviewRenderer`, `CurtainRenderer`).
5. `scripts/accept.sh S2` passes all 22 GameTests + client smoke, `scripts/accept.sh COMPAT` passes all 28 active mods, and 6 real 1280x720 screenshots captured in `docs/screenshots/` and visually verified.

## 2. Specification Items
- CR-3 §§1.1–1.4 & PLAN §2 (100% backwards compatible)
