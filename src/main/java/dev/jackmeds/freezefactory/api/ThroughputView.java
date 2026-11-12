package dev.jackmeds.freezefactory.api;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Jade data source (PLAN §2.7): the box that {@code pos} belongs to (controller, port, shell or interior).
 * The default implementation reads the chunk attachment and is always available through {@link FFServices}.
 */
@FunctionalInterface
public interface ThroughputView {
    Optional<SealBox> inspect(Level level, BlockPos pos);
}
