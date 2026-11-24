package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.SealBox;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * Duck interface mixed into {@code LevelChunk} (PLAN §2.4.1).
 * <ul>
 *   <li>Physically frozen boxes of this chunk: a plain field read used by the ticker creation point, random ticks and
 *       the scheduled-tick guard, so none of them touch the attachment per tick. {@code null} = not yet derived from
 *       the attachment (fresh chunk), see {@link FreezeEngine#frozenBoxes}.</li>
 *   <li>Access to vanilla's ticker wrapper map and its ticker rebuild method.</li>
 * </ul>
 */
public interface FFFrozenChunk {
    @Nullable List<SealBox> ff$getFrozenBoxes();

    void ff$setFrozenBoxes(List<SealBox> boxes);

    Map<BlockPos, ? extends TickingBlockEntity> ff$tickersInLevel();

    void ff$rebuildTicker(BlockEntity blockEntity);

    Set<BlockPos> ff$getSilentFrozen();
}
