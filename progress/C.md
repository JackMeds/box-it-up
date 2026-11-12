# Track C — 客户端留壳去芯 / 盒内抑制 / 6 面幕布
- 规格: PLAN §2.6.1-§2.6.5, §2.4.4(客户端 animateTick), §4.5, §5.2
- DoD: `scripts/accept.sh C` 退出码 0（compileJava + smoke-client，含 MixinEnvironment.audit）
- 允许路径: ff/client/**, ff/mixin/client/**, freezefactory.client.mixins.json, docs/API_ANCHORS.md(仅末尾追加), docs/IDEAS.md, progress/C.md, progress/C-trace.md
- 禁: 新贴图、改 ClientSmokeHook、视觉判断、复跑 accept
- 条目: 去芯 Mixin(+F-C1 降级) / Sodium 插件 / BER+animateTick+描边抑制 / CurtainRenderer
- 预算: 120m；accept 最多 2 次
