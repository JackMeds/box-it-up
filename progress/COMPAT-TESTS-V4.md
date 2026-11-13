# Task Card: COMPAT-TESTS-V4

- **Role**: TEST-AUTHOR (`compat-author-v4`)
- **DoD**:
  1. Fix `hopperGadgetry` P1 block order in `CompatStorageLogisticsTests.java` so `grated_hopper` (`FACING = DOWN`) at `(4, 3, 4)` pulls from `srcChest` `(4, 4, 4)`, `hoppergadgetry:duct` (`FACING = DOWN`) at `(4, 2, 4)` feeds `dstChest` `(4, 1, 4)`, and `chute` at `(5, 2, 4)` inside `box` is also asserted with `isTickerReplaced` while frozen. Keep P2 (`assertExternalLeak`) unchanged.
  2. `compat.sh hoppergadgetry` PASS.
  3. Guards (`anchor-verify.sh`, `api-guard.sh`, `stub-guard.sh`, `scope-check.sh COMPAT-TESTS`) PASS.
  4. `accept.sh COMPAT-TESTS` PASS (exit 0).
- **Allowed Paths**:
  - `src/compatTest/**`
  - `progress/**`
- **Spec References**: PLAN §6 / COMPAT-TESTS (Hopper Gadgetry P1 + P2)
- **Budget**: 15m
