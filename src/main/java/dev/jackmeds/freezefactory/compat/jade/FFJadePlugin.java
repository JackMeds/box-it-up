package dev.jackmeds.freezefactory.compat.jade;

import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.ClientSilentView;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SilentMode;
import dev.jackmeds.freezefactory.api.SilentNodeInfo;
import dev.jackmeds.freezefactory.core.AssemblerBlockEntity;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToDoubleFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.BoxStyle;
import snownee.jade.api.ui.JadeUI;
import snownee.jade.api.ui.MessageType;
import snownee.jade.api.view.ProgressView;

/**
 * Jade 26.3.5 soft-dependency integration (PLAN §2.7, CR-5 M4).
 * Displays sealed factory diagnostics, silent-opt status, and Assembler BOM progress via {@link JadeUI}.
 */
@WailaPlugin
public final class FFJadePlugin implements IWailaPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger(FFJadePlugin.class);

    public static final Identifier SEAL_INFO_UID = Identifier.fromNamespaceAndPath(FFLang.MODID, "seal_info");
    private static final String NBT_KEY_BOX = "ff_seal_box";
    private static final String NBT_KEY_SILENT = "ff_silent_node";
    private static final String NBT_KEY_ASSEMBLER = "ff_assembler";
    private static final String NBT_KEY_PRESET_ID = "ff_preset_id";
    private static final String NBT_KEY_UNSEAL_LOCKED = "ff_unseal_locked";

    private record AssemblerJadeInfo(
            AssemblerBlockEntity.Mode mode,
            boolean hasBlueprint,
            String blueprintLabel,
            long suppliedCount,
            long requiredCount,
            boolean bomReady,
            boolean hasBoxedOutput,
            List<ResourceCount> missing) {

        static final StreamCodec<RegistryFriendlyByteBuf, AssemblerJadeInfo> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT.map(
                                idx -> AssemblerBlockEntity.Mode.values()[
                                        Math.clamp(idx, 0, AssemblerBlockEntity.Mode.values().length - 1)],
                                Enum::ordinal),
                        AssemblerJadeInfo::mode,
                        ByteBufCodecs.BOOL, AssemblerJadeInfo::hasBlueprint,
                        ByteBufCodecs.STRING_UTF8, AssemblerJadeInfo::blueprintLabel,
                        ByteBufCodecs.VAR_LONG, AssemblerJadeInfo::suppliedCount,
                        ByteBufCodecs.VAR_LONG, AssemblerJadeInfo::requiredCount,
                        ByteBufCodecs.BOOL, AssemblerJadeInfo::bomReady,
                        ByteBufCodecs.BOOL, AssemblerJadeInfo::hasBoxedOutput,
                        ResourceCount.STREAM_CODEC.apply(ByteBufCodecs.list()), AssemblerJadeInfo::missing,
                        AssemblerJadeInfo::new);

        static AssemblerJadeInfo from(AssemblerBlockEntity assembler) {
            boolean hasBlueprint = assembler.hasBlueprint();
            FactoryBlueprintData bpData = hasBlueprint ? BlueprintItem.resolveData(assembler.getBlueprintStack()) : null;
            String label = "";
            if (bpData != null) {
                label = bpData.label()
                        .or(() -> bpData.blueprintId().map(Identifier::toString))
                        .orElseGet(() -> bpData.size().getX() + "x" + bpData.size().getY() + "x" + bpData.size().getZ());
            } else if (hasBlueprint) {
                Identifier id = BlueprintItem.getBlueprintId(assembler.getBlueprintStack());
                if (id != null) {
                    label = id.toString();
                }
            }
            Map<ItemResource, Long> requiredMap = assembler.getRequiredBom();
            Map<ItemResource, Long> bufferedMap = assembler.getBufferedCounts();
            long supplied = 0L;
            long required = 0L;
            for (Map.Entry<ItemResource, Long> entry : requiredMap.entrySet()) {
                long req = entry.getValue();
                required += req;
                supplied += Math.min(req, bufferedMap.getOrDefault(entry.getKey(), 0L));
            }
            List<ResourceCount> missingList = new ArrayList<>();
            assembler.getMissingBom().forEach((res, cnt) -> missingList.add(new ResourceCount(res, cnt)));
            return new AssemblerJadeInfo(
                    assembler.getMode(),
                    hasBlueprint,
                    label,
                    supplied,
                    required,
                    assembler.isBomReady(),
                    assembler.hasBoxedOutput(),
                    List.copyOf(missingList));
        }
    }

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(SealServerDataProvider.INSTANCE, Block.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(SealClientComponentProvider.INSTANCE, Block.class);
        LOGGER.info("FF_JADE_PLUGIN_OK");
    }

    public enum SealServerDataProvider implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public Identifier getUid() {
            return SEAL_INFO_UID;
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            Level level = accessor.getLevel();
            BlockPos pos = accessor.getPosition();
            if (level == null || pos == null) {
                return;
            }
            if (level.getBlockEntity(pos) instanceof AssemblerBlockEntity assembler) {
                AssemblerJadeInfo info = AssemblerJadeInfo.from(assembler);
                data.put(NBT_KEY_ASSEMBLER, accessor.encodeAsNbt(AssemblerJadeInfo.STREAM_CODEC, info));
                return;
            }
            Optional<SealBox> boxOpt = FFServices.throughput().inspect(level, pos);
            if (boxOpt.isPresent()) {
                SealBox box = boxOpt.get();
                Tag encoded = accessor.encodeAsNbt(SealBox.STREAM_CODEC, box);
                data.put(NBT_KEY_BOX, encoded);
                if (level instanceof ServerLevel serverLevel
                        && level.getBlockEntity(box.controllerPos()) instanceof ControllerBlockEntity ctrl) {
                    ctrl.getMultiblockId().ifPresent(id -> data.putString(NBT_KEY_PRESET_ID, id.toString()));
                    if (!ctrl.canUnsealToBlocks(serverLevel)) {
                        data.putBoolean(NBT_KEY_UNSEAL_LOCKED, true);
                    }
                }
                return;
            }
            Optional<SilentNodeInfo> silentOpt = FFServices.silent().inspect(level, pos);
            if (silentOpt.isPresent()) {
                Tag encoded = accessor.encodeAsNbt(SilentNodeInfo.STREAM_CODEC, silentOpt.get());
                data.put(NBT_KEY_SILENT, encoded);
            }
        }
    }

    public enum SealClientComponentProvider implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public Identifier getUid() {
            return SEAL_INFO_UID;
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            Optional<AssemblerJadeInfo> assemblerOpt = resolveAssembler(accessor);
            if (assemblerOpt.isPresent()) {
                appendAssemblerTooltip(tooltip, accessor, assemblerOpt.get());
                return;
            }
            Optional<SealBox> boxOpt = resolveBox(accessor);
            if (boxOpt.isPresent()) {
                SealBox box = boxOpt.get();
                tooltip.add(buildStatusLine(box));
                tooltip.add(buildThroughputLine(box));
                tooltip.add(buildSleepingLine(box));
                CompoundTag serverData = accessor.getServerData();
                if (serverData != null) {
                    String presetId = serverData.getStringOr(NBT_KEY_PRESET_ID, "");
                    if (!presetId.isEmpty()) {
                        tooltip.add(Component.translatable(FFLang.JADE_PRESET, presetId)
                                .withStyle(ChatFormatting.YELLOW));
                    }
                    if (serverData.getBooleanOr(NBT_KEY_UNSEAL_LOCKED, false)) {
                        tooltip.add(Component.translatable(FFLang.JADE_UNSEAL_LOCKED)
                                .withStyle(ChatFormatting.RED));
                    }
                }
                return;
            }
            Optional<SilentNodeInfo> silentOpt = resolveSilent(accessor);
            if (silentOpt.isEmpty()) {
                return;
            }
            SilentNodeInfo node = silentOpt.get();
            switch (node.mode()) {
                case L1_IDLE_SLEEP -> tooltip.add(Component.translatable(FFLang.JADE_SILENT_L1).withStyle(ChatFormatting.AQUA));
                case L2_ACTIVE_VIRTUAL -> {
                    tooltip.add(Component.translatable(FFLang.JADE_SILENT_L2, node.clusterSize()).withStyle(ChatFormatting.GREEN));
                    if (node.recipe().isPresent()) {
                        Recipe recipe = node.recipe().get();
                        Component inComp = formatSide(recipe.inputs(), recipe::inputsPerMinute);
                        Component outComp = formatSide(recipe.outputs(), recipe::outputsPerMinute);
                        tooltip.add(Component.translatable(FFLang.JADE_THROUGHPUT, inComp, outComp));
                    }
                }
                case EXEMPT -> tooltip.add(Component.translatable(FFLang.JADE_SILENT_EXEMPT).withStyle(ChatFormatting.GOLD));
                case NONE -> { }
            }
        }

        private static void appendAssemblerTooltip(ITooltip tooltip, BlockAccessor accessor, AssemblerJadeInfo info) {
            tooltip.add(Component.translatable(
                    FFLang.JADE_ASSEMBLER_MODE,
                    Component.translatable(info.mode().translationKey()))
                    .withStyle(ChatFormatting.AQUA));

            if (!info.hasBlueprint()) {
                tooltip.add(Component.translatable(FFLang.JADE_ASSEMBLER_EMPTY).withStyle(ChatFormatting.GRAY));
            } else {
                Object bpArg = info.blueprintLabel().isEmpty()
                        ? Component.translatable(FFLang.UNKNOWN)
                        : info.blueprintLabel();
                tooltip.add(JadeUI.smallItem(new ItemStack(FFRegistry.BLUEPRINT.get())));
                tooltip.append(JadeUI.spacer(2, 0));
                tooltip.append(Component.translatable(FFLang.JADE_ASSEMBLER_BLUEPRINT, bpArg)
                        .withStyle(ChatFormatting.WHITE));

                long req = Math.max(1L, info.requiredCount());
                float ratio = Math.clamp((float) info.suppliedCount() / (float) req, 0.0f, 1.0f);
                int percent = Math.clamp((int) Math.round(ratio * 100.0), 0, 100);
                Component progressText = info.bomReady()
                        ? Component.translatable(FFLang.JADE_ASSEMBLER_READY)
                        : Component.translatable(FFLang.JADE_ASSEMBLER_PROGRESS,
                                info.suppliedCount(), info.requiredCount(), percent);
                ProgressView progressView = new ProgressView(
                        ProgressView.Part.of(ratio, info.bomReady() ? MessageType.SUCCESS : MessageType.INFO),
                        progressText,
                        JadeUI.progressStyle(),
                        BoxStyle.nestedBox());
                tooltip.add(JadeUI.progress(progressView));

                if (!info.missing().isEmpty()) {
                    long totalMissing = 0L;
                    for (ResourceCount rc : info.missing()) {
                        totalMissing += rc.count();
                    }
                    tooltip.add(Component.translatable(FFLang.JADE_ASSEMBLER_MISSING, totalMissing)
                            .withStyle(ChatFormatting.GOLD));
                    int maxRows = accessor.showDetails() ? 8 : 4;
                    int shown = Math.min(maxRows, info.missing().size());
                    for (int i = 0; i < shown; i++) {
                        ResourceCount rc = info.missing().get(i);
                        ItemStack icon = rc.resource().toStack();
                        tooltip.add(JadeUI.smallItem(icon));
                        tooltip.append(JadeUI.spacer(2, 0));
                        tooltip.append(Component.translatable(
                                FFLang.JADE_THROUGHPUT_ENTRY, rc.count(), icon.getHoverName())
                                .withStyle(ChatFormatting.GRAY));
                    }
                    if (info.missing().size() > shown) {
                        tooltip.add(Component.translatable(FFLang.TOOLTIP_MORE_ENTRIES, info.missing().size() - shown)
                                .withStyle(ChatFormatting.DARK_GRAY));
                    }
                }
            }

            if (info.hasBoxedOutput()) {
                tooltip.add(JadeUI.smallItem(new ItemStack(FFRegistry.PACKAGED_FACTORY.get())));
                tooltip.append(JadeUI.spacer(2, 0));
                tooltip.append(Component.translatable(FFLang.JADE_ASSEMBLER_OUTPUT_READY)
                        .withStyle(ChatFormatting.GREEN));
            }
        }

        private static Optional<AssemblerJadeInfo> resolveAssembler(BlockAccessor accessor) {
            CompoundTag serverData = accessor.getServerData();
            if (serverData != null && serverData.contains(NBT_KEY_ASSEMBLER)) {
                Tag raw = serverData.get(NBT_KEY_ASSEMBLER);
                if (raw != null) {
                    Optional<AssemblerJadeInfo> decoded = accessor.decodeFromNbt(AssemblerJadeInfo.STREAM_CODEC, raw);
                    if (decoded.isPresent()) {
                        return decoded;
                    }
                }
            }
            if (accessor.getBlockEntity() instanceof AssemblerBlockEntity assembler) {
                return Optional.of(AssemblerJadeInfo.from(assembler));
            }
            return Optional.empty();
        }

        private static Optional<SilentNodeInfo> resolveSilent(BlockAccessor accessor) {
            CompoundTag serverData = accessor.getServerData();
            if (serverData != null && serverData.contains(NBT_KEY_SILENT)) {
                Tag raw = serverData.get(NBT_KEY_SILENT);
                if (raw != null) {
                    Optional<SilentNodeInfo> decoded = accessor.decodeFromNbt(SilentNodeInfo.STREAM_CODEC, raw);
                    if (decoded.isPresent()) {
                        return decoded;
                    }
                }
            }
            Level level = accessor.getLevel();
            BlockPos pos = accessor.getPosition();
            if (level != null && pos != null) {
                Optional<SilentNodeInfo> inspected = FFServices.silent().inspect(level, pos);
                if (inspected.isPresent()) {
                    return inspected;
                }
                return ClientSilentView.nodeAt(level.dimension(), pos);
            }
            return Optional.empty();
        }

        private static Optional<SealBox> resolveBox(BlockAccessor accessor) {
            CompoundTag serverData = accessor.getServerData();
            if (serverData != null && serverData.contains(NBT_KEY_BOX)) {
                Tag raw = serverData.get(NBT_KEY_BOX);
                if (raw != null) {
                    Optional<SealBox> decoded = accessor.decodeFromNbt(SealBox.STREAM_CODEC, raw);
                    if (decoded.isPresent()) {
                        return decoded;
                    }
                }
            }
            Level level = accessor.getLevel();
            BlockPos pos = accessor.getPosition();
            if (level != null && pos != null) {
                Optional<SealBox> inspected = FFServices.throughput().inspect(level, pos);
                if (inspected.isPresent()) {
                    return inspected;
                }
                return ClientSealView.boxAt(level.dimension(), pos);
            }
            return Optional.empty();
        }

        public static Component buildStatusLine(SealBox box) {
            int percent = Math.clamp(box.samplingProgressPermille() / 10, 0, 100);
            return switch (box.state()) {
                case INACTIVE -> Component.translatable(FFLang.JADE_STATUS_INACTIVE);
                case AUDIT -> Component.translatable(FFLang.JADE_STATUS_AUDIT);
                case PREWARM -> Component.translatable(FFLang.JADE_STATUS_PREWARM, percent);
                case SAMPLING -> Component.translatable(FFLang.JADE_STATUS_SAMPLING, percent);
                case SEALED -> Component.translatable(FFLang.JADE_STATUS_SEALED)
                        .append(" · ")
                        .append(Component.translatable(box.displayStyle().translationKey()));
                case REJECTED -> {
                    Optional<RejectDiagnostic> diag = box.rejectDiagnostic();
                    if (diag.isPresent()) {
                        RejectDiagnostic d = diag.get();
                        Component reasonComp = Component.translatable(d.reason().translationKey());
                        Component posComp = d.firstPosition()
                                .map(p -> (Component) Component.translatable(FFLang.POSITION, p.getX(), p.getY(), p.getZ()))
                                .orElseGet(Component::empty);
                        yield Component.translatable(FFLang.JADE_STATUS_REJECTED, reasonComp, posComp);
                    }
                    yield Component.translatable(FFLang.JADE_STATUS_REJECTED,
                            Component.translatable(FFLang.UNKNOWN), Component.empty());
                }
            };
        }

        public static Component buildThroughputLine(SealBox box) {
            Optional<Recipe> recipeOpt = box.activeRecipe();
            if (recipeOpt.isEmpty()) {
                Component none = Component.translatable(FFLang.JADE_THROUGHPUT_NONE);
                return Component.translatable(FFLang.JADE_THROUGHPUT, none, none);
            }
            Recipe recipe = recipeOpt.get();
            Component inComp = formatSide(recipe.inputs(), recipe::inputsPerMinute);
            Component outComp = formatSide(recipe.outputs(), recipe::outputsPerMinute);
            return Component.translatable(FFLang.JADE_THROUGHPUT, inComp, outComp);
        }

        public static Component buildSleepingLine(SealBox box) {
            return Component.translatable(FFLang.JADE_SLEEPING, box.sleepingBlockEntityCount());
        }

        private static Component formatSide(Map<ItemResource, Long> items, ToDoubleFunction<ItemResource> rateFn) {
            if (items.isEmpty()) {
                return Component.translatable(FFLang.JADE_THROUGHPUT_NONE);
            }
            MutableComponent result = Component.empty();
            boolean first = true;
            for (ItemResource resource : items.keySet()) {
                if (!first) {
                    result.append(Component.translatable(FFLang.JADE_THROUGHPUT_SEPARATOR));
                }
                first = false;
                String formattedRate = formatRate(rateFn.applyAsDouble(resource));
                Component itemName = resource.toStack().getHoverName();
                result.append(Component.translatable(FFLang.JADE_THROUGHPUT_ENTRY, formattedRate, itemName));
            }
            return result;
        }

        private static String formatRate(double rate) {
            DecimalFormat df = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
            return df.format(rate);
        }
    }
}
