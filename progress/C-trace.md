# C-trace — 规格条目 → 文件:行号

| 规格条目 | 实现 |
|---|---|
| §2.6.1 留壳去芯（内部坐标读作空气，跳过方块/流体网格与 BE 收集） | src/main/java/dev/jackmeds/freezefactory/mixin/client/SectionCompilerMixin.java:28 (Redirect RenderSectionRegion#getBlockState in SectionCompiler#compile) |
| §2.6.1 封存/解封标脏覆盖 section | src/main/java/dev/jackmeds/freezefactory/client/SealDirtyTracker.java:23 (onChunkChanged → levelExtractor.setBlocksDirty :36)；注册: src/main/java/dev/jackmeds/freezefactory/client/FFClientEvents.java:25 (ClientSealView.addListener) |
| §2.6.1 预批准降级 F-C1 | 未启用（注入可行） |
| §2.6.4 Sodium 兼容 | src/main/java/dev/jackmeds/freezefactory/client/FFClientMixinPlugin.java:19 (shouldApplyMixin 跳过 SectionCompilerMixin，:14)；挂载: src/main/resources/freezefactory.client.mixins.json ("plugin") |
| §2.6.2 盒内 BER 不提交 | src/main/java/dev/jackmeds/freezefactory/mixin/client/BlockEntityRenderDispatcherMixin.java:25 (HEAD cancel tryExtractRenderState → null) |
| §2.6.2 / §2.4.4 animateTick 跳过 | src/main/java/dev/jackmeds/freezefactory/mixin/client/ClientLevelMixin.java:24 (Redirect Block#animateTick in doAnimateTick) |
| §2.6.2 描边隐藏 | src/main/java/dev/jackmeds/freezefactory/client/FFClientEvents.java:31 (ExtractBlockOutlineRenderStateEvent.setCanceled) |
| §2.6.3 控制器 BER 幕布，6 面，外扩 0.01，原版纹理 scaffolding_side + 半透明着色 | src/main/java/dev/jackmeds/freezefactory/client/CurtainRenderer.java:33 (EXPAND), :72 (RenderTypes.entityTranslucent, ENTITY 格式六属性全写 :102-110), :73 (submitCustomGeometry, 6 面 :81-88)；状态: src/main/java/dev/jackmeds/freezefactory/client/CurtainRenderState.java |
| §2.6.3 仅 SEALED 绘制 | src/main/java/dev/jackmeds/freezefactory/client/CurtainRenderer.java:51 (state.sealed), :67 (submit 早退) |
| §2.6.3 渲染包围盒=整个盒子 / 允许屏幕外渲染 | src/main/java/dev/jackmeds/freezefactory/client/CurtainRenderer.java:113 (getRenderBoundingBox), :119 (shouldRenderOffScreen) |
| §2.6.3 BER 注册 | src/main/java/dev/jackmeds/freezefactory/client/FFClientEvents.java:20 (registerBlockEntityRenderer CONTROLLER_BE) |
| §2.6.5 状态读取 ClientSealView | 全部客户端类只读 ClientSealView (boxAt/shouldCullInterior/shouldSuppress) |
