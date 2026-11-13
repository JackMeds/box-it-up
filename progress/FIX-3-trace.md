# FIX-3 Trace

| 规格条目 | 实现位置 | 说明 |
|---|---|---|
| PLAN §2.3 边界审计（漏斗/溜槽朝向与 BE 判定） | `src/main/java/dev/jackmeds/freezefactory/server/BoundaryAudit.java:81-85,118-130` | `leaksThrough` 规则 ② 除 `outerBlock instanceof HopperBlock` 外同时检查 `level.getBlockEntity(outer) instanceof Hopper`，并通过 `isHopperLeak` 依次按 `FACING_HOPPER`、`FACING` 或无方向属性（上下/含 BE 邻居）判定是否向箱体注入或抽取，覆盖 `hoppergadgetry:chute` 等 0 槽位且不继承 `HopperBlock` 的漏斗类方块实体。 |
