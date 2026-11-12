package dev.jackmeds.freezefactory.core;

import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.ThroughputView;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * S2 {@link ThroughputView} (§2.7 data source, §2.8): the registered box covering {@code pos} (client: chunk
 * attachment, falling back to {@link ClientSealView}); for a controller whose activation failed before a three-point
 * box existed (e.g. {@code PORTS_NOT_FOUND}), a synthetic single-block {@code REJECTED} view carrying the diagnostic
 * stored on the controller BE.
 */
public final class SealThroughputView implements ThroughputView {
    public static final SealThroughputView INSTANCE = new SealThroughputView();

    private SealThroughputView() {
    }

    @Override
    public Optional<SealBox> inspect(Level level, BlockPos pos) {
        Optional<SealBox> registered = SealDataAccess.boxAt(level, pos);
        if (registered.isPresent()) {
            return registered;
        }
        if (level.isClientSide()) {
            Optional<SealBox> mirrored = ClientSealView.boxAt(level.dimension(), pos);
            if (mirrored.isPresent()) {
                return mirrored;
            }
        }
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ControllerBlockEntity controller
                && controller.getLastState() == SealState.REJECTED && controller.getLastDiagnostic().isPresent()) {
            RejectDiagnostic diagnostic = controller.getLastDiagnostic().get();
            BlockPos at = pos.immutable();
            return Optional.of(SealBox.fromThreePoints(at, at, at).withRejection(diagnostic));
        }
        return Optional.empty();
    }
}
