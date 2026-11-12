# FIX-1 开工卡（copper-hopper P2 BOUNDARY_LEAK 漏检）
- 规格：PLAN §2.3 审计第 2、3 条（盒外漏斗/投掷器/发射器/合成器朝向盒内；比较器读取盒内）
- 根因：BoundaryAudit 使用 `is(Blocks.X)` 精确匹配，第三方子类（CohoBlock extends HopperBlock）漏检
- 修法：改为按类继承判断（HopperBlock/DispenserBlock/CrafterBlock/ComparatorBlock）+ hasProperty 安全检查
- DoD：`scripts/accept.sh FIX-1` 退出码 0（全部 GameTest + smoke）
- 允许路径：见 progress/FIX-1-allow.txt（只改 server/BoundaryAudit.java + anchors 末尾追加 + progress/FIX-1*）
- 预算：40m；accept 最多 2 次
