package dev.jackmeds.freezefactory.api;

import net.minecraft.server.level.ServerLevel;

/**
 * Stateful profiling session for one box (PLAN §2.5.4), created by {@link SamplingService#createSession}.
 * The S2 controller calls {@link #tick} once per server tick while the box is PREWARM/SAMPLING; the session reads
 * the port ledgers, takes snapshots and applies the {@link FFConfig} parameters. Not persisted: after a reload the
 * controller starts a new session (PREWARM restarts).
 */
public interface SamplingSession {
    /**
     * Advances the session by one tick.
     *
     * @param box current registry entry of the box (state PREWARM or SAMPLING)
     * @return progress, or a terminal {@link SamplingStepResult.Converged} / {@link SamplingStepResult.Rejected};
     *         after a terminal result further calls keep returning it
     */
    SamplingStepResult tick(ServerLevel level, SealBox box);

    /** Ticks elapsed since the session was created. */
    long elapsedTicks();
}
