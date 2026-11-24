package dev.jackmeds.freezefactory.test;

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
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.slf4j.Logger;

/**
 * 26.3 pure-code GameTest registry &amp; track filter ({@code ff.test.filter} / {@code FF_TEST_FILTER}) for all 15
 * FreezeFactory acceptance tests (PLAN §5.2, §5.3).
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class FFGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Identifier EMPTY_STRUCTURE = Identifier.withDefaultNamespace("empty");
    private static final int DEFAULT_PADDING = 12;

    private record TestEntry(String name, String group, String envName, int maxTicks, Consumer<GameTestHelper> body) {
        Identifier id() {
            return Identifier.fromNamespaceAndPath(FreezeFactory.MODID, name);
        }

        boolean matchesFilter(String filter) {
            return switch (filter) {
                case "server" -> "server".equals(group);
                case "profiling" -> "profiling".equals(group);
                case "e2e" -> "e2e".equals(group);
                case "cr3" -> "cr3".equals(group);
                case "compat" -> false;
                case "", "all" -> true;
                default -> name.contains(filter);
            };
        }
    }

    private static final List<TestEntry> ENTRIES = List.of(
            // Track A: server_* (7 tests)
            new TestEntry("server_furnace_frozen", "server", "default", 400, ServerGameTests::furnaceFrozen),
            new TestEntry("server_ticker_cold_path", "server", "default", 400, ServerGameTests::tickerColdPath),
            new TestEntry("server_scheduled_ticks_preserved", "server", "default", 400, ServerGameTests::scheduledTicksPreserved),
            new TestEntry("server_isolation_blocks_external", "server", "default", 400, ServerGameTests::isolationBlocksExternal),
            new TestEntry("server_protection", "server", "default", 400, ServerGameTests::protection),
            new TestEntry("server_audit_leak", "server", "default", 400, ServerGameTests::auditLeak),
            new TestEntry("server_box_validation", "server", "default", 400, ServerGameTests::boxValidation),

            // Track B: profiling_* (4 tests)
            new TestEntry("profiling_recipe_positive", "profiling", "default", 3200, ProfilingGameTests::recipePositive),
            new TestEntry("profiling_recipe_negative_prestuffed", "profiling", "default", 3200, ProfilingGameTests::recipeNegativePrestuffed),
            new TestEntry("profiling_executor_atomic", "profiling", "default", 400, ProfilingGameTests::executorAtomic),
            new TestEntry("profiling_ledger_counts", "profiling", "default", 400, ProfilingGameTests::ledgerCounts),

            // Stage 2: e2e_* (4 tests)
            new TestEntry("e2e_full_flow", "e2e", "default", 3400, E2EGameTests::fullFlow),
            new TestEntry("e2e_bypass_rejected", "e2e", "default", 400, E2EGameTests::bypassRejected),
            new TestEntry("e2e_controller_removed", "e2e", "default", 400, E2EGameTests::controllerRemoved),
            new TestEntry("e2e_dangling_reconcile", "e2e", "default", 400, E2EGameTests::danglingReconcile),

            // CR-3: silent auto-takeover, wrench & bugfixes (7 tests; isolated environments for custom FFConfig overrides)
            new TestEntry("cr3_silent_l1_idle_sleep_and_wake", "cr3", "silent", 200, SilentAndPolishGameTests::l1IdleSleepAndWake),
            new TestEntry("cr3_silent_l2_single_furnace_virtualize", "cr3", "silent", 400, SilentAndPolishGameTests::l2SingleFurnaceVirtualize),
            new TestEntry("cr3_silent_l2_cluster_virtualize", "cr3", "silent", 700, SilentAndPolishGameTests::l2ClusterVirtualize),
            new TestEntry("cr3_silent_wake_on_interact_and_exempt", "cr3", "silent", 300, SilentAndPolishGameTests::silentWakeOnInteractAndExempt),
            new TestEntry("cr3_port_rotation_locked_while_sealed", "cr3", "default", 100, SilentAndPolishGameTests::portRotationLockedWhileSealed),
            new TestEntry("cr3_slow_sampling_no_window_inflation", "cr3", "custom_cfg", 200, SilentAndPolishGameTests::slowSamplingNoWindowInflation),
            new TestEntry("cr3_manual_overrides_silent", "cr3", "silent", 200, SilentAndPolishGameTests::manualOverridesSilent),
            new TestEntry("cr4_display_style_cycle_and_biu_command", "cr4", "default", 100, SilentAndPolishGameTests::displayStyleCycleAndBiuCommand)
    );

    private FFGameTests() {
    }

    @SubscribeEvent
    public static void registerFunctions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> {
            for (TestEntry entry : ENTRIES) {
                registry.register(entry.id(), wrap(entry));
            }
        });
    }

    @SubscribeEvent
    public static void registerTests(RegisterGameTestsEvent event) {
        String filter = System.getProperty(
                "ff.test.filter",
                System.getenv("FF_TEST_FILTER") != null ? System.getenv("FF_TEST_FILTER") : "all")
                .trim()
                .toLowerCase(Locale.ROOT);

        if ("compat".equals(filter)) {
            LOGGER.info("FFGameTests: filter=compat -> skipping core acceptance test registration");
            return;
        }

        Holder<TestEnvironmentDefinition<?>> defaultEnv = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "default"));
        Holder<TestEnvironmentDefinition<?>> silentEnv = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "silent"));
        Holder<TestEnvironmentDefinition<?>> customCfgEnv = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "custom_cfg"));

        int registered = 0;
        for (TestEntry entry : ENTRIES) {
            if (!entry.matchesFilter(filter)) {
                continue;
            }
            Identifier id = entry.id();
            Holder<TestEnvironmentDefinition<?>> env = switch (entry.envName()) {
                case "silent" -> silentEnv;
                case "custom_cfg" -> customCfgEnv;
                default -> defaultEnv;
            };
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                    env,
                    Level.OVERWORLD,
                    EMPTY_STRUCTURE,
                    entry.maxTicks(),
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
            registered++;
        }
        LOGGER.info("FFGameTests: registered {} test(s) for filter='{}'", registered, filter);
    }

    private static Consumer<GameTestHelper> wrap(TestEntry entry) {
        return helper -> {
            helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
            FFConfig.useTestDefaults();
            helper.testInfo.addListener(new OutcomeLogListener(entry.name()));
            try {
                entry.body().accept(helper);
            } catch (AssertionError err) {
                String msg = err.getMessage() != null ? err.getMessage() : err.toString();
                helper.fail(msg);
            }
        };
    }

    private static final class OutcomeLogListener implements GameTestListener {
        private final String testName;

        OutcomeLogListener(String testName) {
            this.testName = testName;
        }

        @Override
        public void testStructureLoaded(GameTestInfo testInfo) {
            LOGGER.debug("GAMETEST_LOADED {}:{}", FreezeFactory.MODID, testName);
        }

        @Override
        public void testPassed(GameTestInfo testInfo, GameTestRunner runner) {
            LOGGER.info("GAMETEST_PASS {}:{}", FreezeFactory.MODID, testName);
        }

        @Override
        public void testFailed(GameTestInfo testInfo, GameTestRunner runner) {
            GameTestException error = testInfo.getError();
            String raw = error != null && error.getMessage() != null ? error.getMessage() : "unknown failure";
            String singleLine = raw.replace('\r', ' ').replace('\n', ' ').trim();
            if (singleLine.isEmpty()) {
                singleLine = "unknown failure";
            }
            LOGGER.error("GAMETEST_FAIL {}:{}: {}", FreezeFactory.MODID, testName, singleLine);
        }

        @Override
        public void testAddedForRerun(GameTestInfo original, GameTestInfo copy, GameTestRunner runner) {
            copy.addListener(this);
        }
    }
}
