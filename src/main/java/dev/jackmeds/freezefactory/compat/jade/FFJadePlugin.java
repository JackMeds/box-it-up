package dev.jackmeds.freezefactory.compat.jade;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToDoubleFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.ClientSilentView;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SilentMode;
import dev.jackmeds.freezefactory.api.SilentNodeInfo;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.transfer.item.ItemResource;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade 26.3 soft-dependency integration (PLAN §2.7).
 * Globally registers a block component and server data provider on {@link Block} so pointing at a controller,
 * proxy port, or any block inside a registered {@link SealBox} displays the 3-line diagnostic overlay.
 */
@WailaPlugin
public final class FFJadePlugin implements IWailaPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger(FFJadePlugin.class);

    public static final Identifier SEAL_INFO_UID = Identifier.fromNamespaceAndPath(FFLang.MODID, "seal_info");
    private static final String NBT_KEY_BOX = "ff_seal_box";
    private static final String NBT_KEY_SILENT = "ff_silent_node";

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
            Optional<SealBox> boxOpt = FFServices.throughput().inspect(level, pos);
            if (boxOpt.isPresent()) {
                Tag encoded = accessor.encodeAsNbt(SealBox.STREAM_CODEC, boxOpt.get());
                data.put(NBT_KEY_BOX, encoded);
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
            Optional<SealBox> boxOpt = resolveBox(accessor);
            if (boxOpt.isPresent()) {
                SealBox box = boxOpt.get();
                tooltip.add(buildStatusLine(box));
                tooltip.add(buildThroughputLine(box));
                tooltip.add(buildSleepingLine(box));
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
                    yield Component.translatable(FFLang.JADE_STATUS_REJECTED, "UNKNOWN", Component.empty());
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
