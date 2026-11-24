package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.FFCommands;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Automated headless MSPT scaling benchmark harness (CR-4).
 * <p>
 * Active ONLY when {@code -Dfreezefactory.benchmark=true} or {@code FF_BENCHMARK=1}. Sweeps 1..24 standard 24-furnace
 * factories (~171–4,104 factory block entities) comparing unsealed Vanilla server tick latency vs. Box It Up sealed
 * black-box execution, then writes exact nanosecond-timed results to {@code docs/release/benchmark_data.json}.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class ServerBenchmarkHook {
    private static final Logger LOGGER = LoggerFactory.getLogger("FreezeFactory/Benchmark");
    private static final boolean ENABLED =
            Boolean.getBoolean("freezefactory.benchmark") || "1".equals(System.getenv("FF_BENCHMARK"));

    private static final int[] SCALES = {1, 4, 8, 12, 16, 24, 36};
    private static final int BASE_Y = 64;
    private static final int WARMUP_TICKS = 60;
    private static final int MEASURE_TICKS = 150;

    private enum Phase {
        INIT,
        PREPARE_VANILLA,
        WARMUP_VANILLA,
        MEASURE_VANILLA,
        PREPARE_SEALED,
        WARMUP_SEALED,
        MEASURE_SEALED,
        WRITE_AND_HALT,
        DONE
    }

    private record ScaleResult(
            int factories,
            int factoryBlockEntities,
            int sleepingBlockEntities,
            double vanillaAvgMspt,
            double vanillaMedianMspt,
            double vanillaP95Mspt,
            double sealedAvgMspt,
            double sealedMedianMspt,
            double sealedP95Mspt) {
    }

    private static Phase phase = Phase.INIT;
    private static int scaleIndex = 0;
    private static int builtCount = 0;
    private static int builtBeTotal = 0;
    private static int tickCounter = 0;
    private static long tickStartNanos = 0L;
    private static final List<BlockPos> controllers = new ArrayList<>();
    private static final List<Long> vanillaSamples = new ArrayList<>(MEASURE_TICKS);
    private static final List<Long> sealedSamples = new ArrayList<>(MEASURE_TICKS);
    private static final List<ScaleResult> results = new ArrayList<>();

    private ServerBenchmarkHook() {
    }

    @SubscribeEvent
    public static void onTickPre(ServerTickEvent.Pre event) {
        if (!ENABLED || phase == Phase.DONE) {
            return;
        }
        if (phase == Phase.MEASURE_VANILLA || phase == Phase.MEASURE_SEALED) {
            tickStartNanos = System.nanoTime();
        }
    }

    @SubscribeEvent
    public static void onTickPost(ServerTickEvent.Post event) {
        if (!ENABLED || phase == Phase.DONE) {
            return;
        }
        long elapsedNanos = (phase == Phase.MEASURE_VANILLA || phase == Phase.MEASURE_SEALED)
                ? (System.nanoTime() - tickStartNanos)
                : 0L;

        MinecraftServer server = event.getServer();
        ServerLevel overworld = server.overworld();

        switch (phase) {
            case INIT -> {
                overworld.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
                overworld.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
                // Disable silent auto-takeover during benchmark so Vanilla baseline runs 100% native vanilla tickers
                FFConfig.setBooleanOverride(FFConfig.Key.SILENT_ENABLED, false);
                FFConfig.setOverride(FFConfig.Key.POLL_TICKS, 20);
                scaleIndex = 0;
                phase = Phase.PREPARE_VANILLA;
            }
            case PREPARE_VANILLA -> {
                int targetN = SCALES[scaleIndex];
                while (builtCount < targetN) {
                    int idx = builtCount;
                    int cx = 10 + (idx % 6);
                    int cz = 10 + (idx / 6);
                    ChunkPos cp = new ChunkPos(cx, cz);
                    overworld.setChunkForced(cp.x(), cp.z(), true);
                    overworld.getChunk(cp.x(), cp.z());
                    builtBeTotal += FFCommands.buildBenchBox(overworld, cp, BASE_Y);
                    controllers.add(new BlockPos(cp.getMinBlockX() + 14, BASE_Y, cp.getMinBlockZ() + 10));
                    builtCount++;
                }
                // Ensure every existing factory is completely unsealed for pure Vanilla measurement
                for (BlockPos ctrlPos : controllers) {
                    if (overworld.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity ctrl) {
                        ctrl.unsealForBenchmark(overworld);
                    }
                }
                vanillaSamples.clear();
                sealedSamples.clear();
                tickCounter = 0;
                LOGGER.info("FF_BENCH scale N={} ({} factory BEs): warming up Vanilla...", targetN, builtBeTotal);
                phase = Phase.WARMUP_VANILLA;
            }
            case WARMUP_VANILLA -> {
                if (++tickCounter >= WARMUP_TICKS) {
                    tickCounter = 0;
                    phase = Phase.MEASURE_VANILLA;
                }
            }
            case MEASURE_VANILLA -> {
                vanillaSamples.add(elapsedNanos);
                if (vanillaSamples.size() >= MEASURE_TICKS) {
                    phase = Phase.PREPARE_SEALED;
                }
            }
            case PREPARE_SEALED -> {
                Recipe benchRecipe = benchmarkRecipe();
                int sealedOk = 0;
                for (BlockPos ctrlPos : controllers) {
                    if (overworld.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity ctrl
                            && ctrl.sealForBenchmark(overworld, benchRecipe)) {
                        sealedOk++;
                    }
                }
                tickCounter = 0;
                LOGGER.info("FF_BENCH scale N={}: sealed {}/{} factories, warming up Sealed...",
                        SCALES[scaleIndex], sealedOk, controllers.size());
                phase = Phase.WARMUP_SEALED;
            }
            case WARMUP_SEALED -> {
                if (++tickCounter >= WARMUP_TICKS / 2) {
                    tickCounter = 0;
                    phase = Phase.MEASURE_SEALED;
                }
            }
            case MEASURE_SEALED -> {
                sealedSamples.add(elapsedNanos);
                if (sealedSamples.size() >= MEASURE_TICKS) {
                    recordScaleResult(overworld);
                    scaleIndex++;
                    if (scaleIndex < SCALES.length) {
                        phase = Phase.PREPARE_VANILLA;
                    } else {
                        phase = Phase.WRITE_AND_HALT;
                    }
                }
            }
            case WRITE_AND_HALT -> {
                writeReport();
                FFConfig.clearOverrides();
                phase = Phase.DONE;
                LOGGER.info("FF_BENCHMARK_OK");
                server.halt(false);
            }
            case DONE -> { }
        }
    }

    private static Recipe benchmarkRecipe() {
        Map<ItemResource, Long> in = new LinkedHashMap<>();
        in.put(ItemResource.of(Blocks.OAK_LOG.asItem()), 24L);
        Map<ItemResource, Long> out = new LinkedHashMap<>();
        out.put(ItemResource.of(Items.CHARCOAL), 24L);
        return new Recipe(in, out, 200L);
    }

    private static void recordScaleResult(ServerLevel level) {
        int sleeping = 0;
        for (BlockPos cPos : controllers) {
            sleeping += SealDataAccess.boxByController(level, cPos)
                    .map(SealBox::sleepingBlockEntityCount).orElse(0);
        }
        List<Long> vSorted = new ArrayList<>(vanillaSamples);
        List<Long> sSorted = new ArrayList<>(sealedSamples);
        Collections.sort(vSorted);
        Collections.sort(sSorted);

        double vAvg = avgMs(vSorted);
        double vMed = percentileMs(vSorted, 0.50);
        double vP95 = percentileMs(vSorted, 0.95);
        double sAvg = avgMs(sSorted);
        double sMed = percentileMs(sSorted, 0.50);
        double sP95 = percentileMs(sSorted, 0.95);

        ScaleResult sr = new ScaleResult(
                SCALES[scaleIndex], builtBeTotal, sleeping,
                vAvg, vMed, vP95, sAvg, sMed, sP95);
        results.add(sr);
        LOGGER.info(String.format(Locale.ROOT,
                "FF_BENCH_POINT N=%d (%d BEs, %d frozen): Vanilla=%.3f ms (P95=%.3f) vs BIU Sealed=%.3f ms (P95=%.3f)",
                sr.factories(), sr.factoryBlockEntities(), sr.sleepingBlockEntities(),
                vAvg, vP95, sAvg, sP95));
    }

    private static double avgMs(List<Long> nanos) {
        long sum = 0L;
        for (long n : nanos) {
            sum += n;
        }
        return (sum / (double) Math.max(1, nanos.size())) / 1_000_000.0;
    }

    private static double percentileMs(List<Long> sorted, double q) {
        if (sorted.isEmpty()) {
            return 0.0;
        }
        int idx = Math.clamp((int) Math.floor(q * (sorted.size() - 1)), 0, sorted.size() - 1);
        return sorted.get(idx) / 1_000_000.0;
    }

    private static void writeReport() {
        String outEnv = System.getProperty("ff.benchmark.out",
                System.getenv().getOrDefault("FF_BENCHMARK_OUT", "docs/release/benchmark_data.json"));
        Path outPath = Paths.get(outEnv).toAbsolutePath();
        try {
            Files.createDirectories(outPath.getParent());
            String cpu = readCpuModel();
            StringBuilder sb = new StringBuilder(2048);
            sb.append("{\n");
            sb.append("  \"mod\": \"Box It Up (BIU)\",\n");
            sb.append("  \"mc_version\": \"26.3\",\n");
            sb.append("  \"neoforge_version\": \"26.3.0.103\",\n");
            sb.append("  \"java\": \"").append(escapeJson(System.getProperty("java.version", "25"))).append("\",\n");
            sb.append("  \"cpu\": \"").append(escapeJson(cpu)).append("\",\n");
            sb.append("  \"measured_ticks\": ").append(MEASURE_TICKS).append(",\n");
            sb.append("  \"warmup_ticks\": ").append(WARMUP_TICKS).append(",\n");
            sb.append("  \"points\": [\n");
            for (int i = 0; i < results.size(); i++) {
                ScaleResult r = results.get(i);
                sb.append("    {\n");
                sb.append("      \"factories\": ").append(r.factories()).append(",\n");
                sb.append("      \"factory_block_entities\": ").append(r.factoryBlockEntities()).append(",\n");
                sb.append("      \"sleeping_block_entities\": ").append(r.sleepingBlockEntities()).append(",\n");
                sb.append(String.format(Locale.ROOT, "      \"vanilla_avg_mspt\": %.4f,\n", r.vanillaAvgMspt()));
                sb.append(String.format(Locale.ROOT, "      \"vanilla_median_mspt\": %.4f,\n", r.vanillaMedianMspt()));
                sb.append(String.format(Locale.ROOT, "      \"vanilla_p95_mspt\": %.4f,\n", r.vanillaP95Mspt()));
                sb.append(String.format(Locale.ROOT, "      \"sealed_avg_mspt\": %.4f,\n", r.sealedAvgMspt()));
                sb.append(String.format(Locale.ROOT, "      \"sealed_median_mspt\": %.4f,\n", r.sealedMedianMspt()));
                sb.append(String.format(Locale.ROOT, "      \"sealed_p95_mspt\": %.4f\n", r.sealedP95Mspt()));
                sb.append("    }").append(i + 1 < results.size() ? "," : "").append("\n");
            }
            sb.append("  ]\n");
            sb.append("}\n");
            Files.writeString(outPath, sb.toString(), StandardCharsets.UTF_8);
            LOGGER.info("Wrote benchmark data to {}", outPath);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to write benchmark JSON: " + outPath, e);
        }
    }

    private static String readCpuModel() {
        try {
            Path cpuinfo = Paths.get("/proc/cpuinfo");
            if (Files.isReadable(cpuinfo)) {
                for (String line : Files.readAllLines(cpuinfo, StandardCharsets.UTF_8)) {
                    if (line.startsWith("model name")) {
                        int colon = line.indexOf(':');
                        if (colon > 0) {
                            return line.substring(colon + 1).trim();
                        }
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return System.getProperty("os.arch", "x86_64");
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
