package dev.jackmeds.freezefactory.api;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Service interface for querying and managing the silent auto-takeover engine (CR-3).
 */
public interface SilentQuery {
    record SilentStats(int l1Count, int l2ClusterCount, int l2BlockCount, int exemptCount) {
        public static final SilentStats EMPTY = new SilentStats(0, 0, 0, 0);
    }

    Optional<SilentNodeInfo> inspect(Level level, BlockPos pos);

    boolean isExempt(Level level, BlockPos pos);

    /** Toggles exemption at {@code pos}; returns {@code true} if now exempt. */
    boolean toggleExempt(ServerLevel level, BlockPos pos);

    boolean isSilentFrozen(Level level, BlockPos pos);

    void wakeAt(ServerLevel level, BlockPos pos, boolean withCooldown);

    void wakeBox(ServerLevel level, SealBox box);

    int wakeAll(ServerLevel level);

    SilentStats stats(ServerLevel level);
}
