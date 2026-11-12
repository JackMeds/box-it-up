package dev.jackmeds.freezefactory.api;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Transactional black box (PLAN §2.5.5) driven by the controller ticker while SEALED.
 * One instance per sealed box; persisted by the controller BE through {@link #saveState} / {@link #loadState}.
 */
public interface BlackBoxExecutor {
    /** Creates executors; registered by Track B through {@link FFServices#registerExecutorFactory}. */
    @FunctionalInterface
    interface Factory {
        BlackBoxExecutor create(Recipe recipe);
    }

    /** The recipe this executor runs. */
    Recipe recipe();

    /**
     * Called every server tick by the controller; acts only every {@link FFConfig#pollTicks()} ticks.
     * Cumulative target method: clock {@code t} advances by the game-time delta (capped at
     * {@code pollTicks * backlogPolls}); {@code dIn[r] = floor(in[r]*t/ticks) - consumed[r]}, {@code dOut} likewise.
     * Inside one {@code Transaction.openRoot()} extracts all dIn from the input port buffer and inserts all dOut
     * into the output port buffer; commits only if everything fits, otherwise rolls back and {@code t} does not
     * advance. Never holds a transaction across ticks.
     *
     * @return true if a poll committed a non-empty transfer this call
     */
    boolean tickPoll(ServerLevel level, SealBox box, long gameTime);

    /** Persists clock and cumulative counters. */
    void saveState(ValueOutput output);

    /** Restores what {@link #saveState} wrote; missing keys reset to a fresh state. */
    void loadState(ValueInput input);
}
