package dev.jackmeds.freezefactory.compat;

import com.mojang.logging.LogUtils;
import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFConfig;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.slf4j.Logger;

/**
 * 26.3 headless third-party mod compatibility GameTest registry (PLAN §5.2, §8.1, §8.2, §8.3).
 *
 * <p>Activated exclusively when {@code ff.test.filter == "compat"} (or {@code FF_TEST_FILTER=compat}) and filtered by
 * {@code FF_COMPAT_MOD} / {@code ff.compat.mod} and {@link ModList#isLoaded(String)}.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class FFCompatGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Identifier EMPTY_STRUCTURE = Identifier.withDefaultNamespace("empty");
    private static final int DEFAULT_PADDING = 12;
    private static final String BASELINE_SMOKE_NAME = "compat_baseline_smoke";

    private record CompatEntry(String name, String slug, String modId, int maxTicks, Consumer<GameTestHelper> body) {
        Identifier id() {
            return Identifier.fromNamespaceAndPath(FreezeFactory.MODID, name);
        }

        boolean shouldRegister(String targetMod) {
            if (!ModList.get().isLoaded(modId)) {
                return false;
            }
            if (targetMod.isEmpty() || "all".equals(targetMod)) {
                return true;
            }
            return targetMod.equals(slug) || targetMod.equals(modId) || name.equals(targetMod);
        }
    }

    private static final List<CompatEntry> ENTRIES = List.of(
            new CompatEntry("compat_pipez", "pipez", "pipez", 3400, CompatModGameTests::pipez),
            new CompatEntry("compat_copper_hopper", "copper-hopper", "copperhopper", 3400, CompatModGameTests::copperHopper),
            new CompatEntry("compat_trash_cans", "trash-cans", "trashcans", 3400, CompatModGameTests::trashCans),
            new CompatEntry("compat_powah", "powah", "powah", 400, CompatModGameTests::powah),
            new CompatEntry("compat_cc_tweaked", "cc-tweaked", "computercraft", 400, CompatModGameTests::ccTweaked),
            new CompatEntry("compat_chunk_loaders", "chunk-loaders", "chunkloaders", 400, CompatModGameTests::chunkLoaders),
            new CompatEntry(
                    "compat_additional_enchanted_miner",
                    "additional-enchanted-miner",
                    "quarryplus",
                    400,
                    CompatModGameTests::additionalEnchantedMiner),
            new CompatEntry(
                    "compat_alternate_current",
                    "alternate-current",
                    "alternate_current",
                    400,
                    CompatModGameTests::alternateCurrent));

    private FFCompatGameTests() {
    }

    @SubscribeEvent
    public static void registerFunctions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> {
            Identifier baselineId = Identifier.fromNamespaceAndPath(FreezeFactory.MODID, BASELINE_SMOKE_NAME);
            registry.register(baselineId, wrap(BASELINE_SMOKE_NAME, CompatModGameTests::baselineSmoke));
            for (CompatEntry entry : ENTRIES) {
                registry.register(entry.id(), wrap(entry.name(), entry.body()));
            }
        });
    }

    @SubscribeEvent
    public static void registerTests(RegisterGameTestsEvent event) {
        String filter = readSetting("ff.test.filter", "FF_TEST_FILTER", "all").toLowerCase(Locale.ROOT);
        if (!"compat".equals(filter)) {
            return;
        }

        Holder<TestEnvironmentDefinition<?>> env = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "compat_env"));

        String noFF = readSetting("ff.compat.noFF", "FF_COMPAT_NO_FF", "0");
        if ("1".equals(noFF) || "true".equalsIgnoreCase(noFF)) {
            registerSingleTest(event, env, BASELINE_SMOKE_NAME, 100);
            LOGGER.info("FFCompatGameTests: FF_COMPAT_NO_FF=1 -> registered baseline smoke test only");
            return;
        }

        String targetMod = readSetting("ff.compat.mod", "FF_COMPAT_MOD", "").toLowerCase(Locale.ROOT);
        int registered = 0;
        for (CompatEntry entry : ENTRIES) {
            if (!entry.shouldRegister(targetMod)) {
                continue;
            }
            registerSingleTest(event, env, entry.name(), entry.maxTicks());
            registered++;
        }

        if (registered == 0) {
            registerSingleTest(event, env, BASELINE_SMOKE_NAME, 100);
            LOGGER.info(
                    "FFCompatGameTests: no matching loaded compat mod for target='{}' -> registered baseline smoke",
                    targetMod);
        } else {
            LOGGER.info("FFCompatGameTests: registered {} compat test(s) for target='{}'", registered, targetMod);
        }
    }

    private static void registerSingleTest(
            RegisterGameTestsEvent event,
            Holder<TestEnvironmentDefinition<?>> env,
            String name,
            int maxTicks) {
        Identifier id = Identifier.fromNamespaceAndPath(FreezeFactory.MODID, name);
        TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                env,
                Level.OVERWORLD,
                EMPTY_STRUCTURE,
                maxTicks,
                0,
                true,
                Rotation.NONE,
                false,
                1,
                1,
                true,
                DEFAULT_PADDING);
        event.registerTest(id, new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, id),
                data));
    }

    private static String readSetting(String sysProp, String envVar, String defaultValue) {
        String prop = System.getProperty(sysProp);
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        String env = System.getenv(envVar);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        return defaultValue;
    }

    private static Consumer<GameTestHelper> wrap(String testName, Consumer<GameTestHelper> body) {
        return helper -> {
            helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
            FFConfig.useTestDefaults();
            helper.testInfo.addListener(new CompatOutcomeLogListener(testName));
            try {
                body.accept(helper);
            } catch (AssertionError err) {
                String msg = err.getMessage() != null ? err.getMessage() : err.toString();
                helper.fail("FF_FAULT: " + msg);
            }
        };
    }

    private static final class CompatOutcomeLogListener implements GameTestListener {
        private final String testName;

        CompatOutcomeLogListener(String testName) {
            this.testName = testName;
        }

        @Override
        public void testStructureLoaded(GameTestInfo testInfo) {
            LOGGER.debug("COMPAT_GAMETEST_LOADED {}:{}", FreezeFactory.MODID, testName);
        }

        @Override
        public void testPassed(GameTestInfo testInfo, GameTestRunner runner) {
            LOGGER.info("COMPAT_GAMETEST_PASS {}:{}", FreezeFactory.MODID, testName);
        }

        @Override
        public void testFailed(GameTestInfo testInfo, GameTestRunner runner) {
            GameTestException error = testInfo.getError();
            String raw = error != null && error.getMessage() != null ? error.getMessage() : "unknown failure";
            String singleLine = raw.replace('\r', ' ').replace('\n', ' ').trim();
            if (singleLine.isEmpty()) {
                singleLine = "unknown failure";
            }
            LOGGER.error("COMPAT_GAMETEST_FAIL [FF_FAULT] {}:{}: {}", FreezeFactory.MODID, testName, singleLine);
        }

        @Override
        public void testAddedForRerun(GameTestInfo original, GameTestInfo copy, GameTestRunner runner) {
            copy.addListener(this);
        }
    }
}
