package dev.jackmeds.freezefactory.core;

import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.ValidationResult;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Controller block entity — S0 minimal real implementation (S2 adds the state machine ticker, §2.8.3).
 * <ul>
 *   <li>Activation: if the box is isolated (PREWARM/SAMPLING/SEALED) → cancel / unseal losslessly; otherwise run
 *       validation (§2.1) and the boundary audit (§2.3) and report the result in chat (D2).</li>
 *   <li>Removal by any means → {@link #preRemoveSideEffects} unseals losslessly (§2.8.4).</li>
 *   <li>Persists the last known state and diagnostic.</li>
 * </ul>
 */
public class ControllerBlockEntity extends BlockEntity {
    private SealState lastState = SealState.INACTIVE;
    private Optional<RejectDiagnostic> lastDiagnostic = Optional.empty();

    public ControllerBlockEntity(BlockPos worldPosition, BlockState blockState) {
        super(FFRegistry.CONTROLLER_BE.get(), worldPosition, blockState);
    }

    public SealState getLastState() {
        return lastState;
    }

    public Optional<RejectDiagnostic> getLastDiagnostic() {
        return lastDiagnostic;
    }

    public void setLastResult(SealState state, Optional<RejectDiagnostic> diagnostic) {
        this.lastState = state;
        this.lastDiagnostic = diagnostic;
        setChanged();
    }

    /** Empty-hand right click / redstone rising edge (§2.2). */
    public void activate(ServerLevel level, Player player) {
        Optional<SealControl> control = FFServices.control();
        if (control.isEmpty()) {
            player.sendSystemMessage(Component.translatable(FFLang.CHAT_SERVICE_UNAVAILABLE));
            return;
        }
        Optional<SealBox> existing = FFServices.query().boxByController(level, worldPosition);
        if (existing.isPresent() && existing.get().state().isIsolated()) {
            boolean wasSealed = existing.get().state().isFrozen();
            control.get().deisolate(level, worldPosition);
            SealDataAccess.remove(level, worldPosition);
            setLastResult(SealState.INACTIVE, Optional.empty());
            player.sendSystemMessage(Component.translatable(wasSealed ? FFLang.CHAT_UNSEALED : FFLang.CHAT_CANCELLED));
            return;
        }
        ValidationResult result = control.get().validateAndCreateBox(level, worldPosition);
        Optional<RejectDiagnostic> error = Optional.ofNullable(result.error());
        if (result.box() != null) {
            error = control.get().auditBoundary(level, result.box());
        }
        if (error.isPresent()) {
            setLastResult(SealState.REJECTED, error);
            player.sendSystemMessage(rejectionMessage(error.get()));
        } else {
            setLastResult(SealState.AUDIT, Optional.empty());
            player.sendSystemMessage(Component.translatable(FFLang.CHAT_AUDIT_PASSED));
        }
    }

    /** {@code freezefactory.chat.rejected}: reason + up to 8 positions. */
    public static Component rejectionMessage(RejectDiagnostic diagnostic) {
        MutableComponent positions = Component.empty();
        for (int i = 0; i < diagnostic.positions().size(); i++) {
            BlockPos p = diagnostic.positions().get(i);
            if (i > 0) {
                positions.append(" ");
            }
            positions.append(Component.translatable(FFLang.POSITION, p.getX(), p.getY(), p.getZ()));
        }
        return Component.translatable(FFLang.CHAT_REJECTED,
                Component.translatable(diagnostic.reason().translationKey()), positions);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel serverLevel) {
            Optional<SealBox> box = FFServices.query().boxByController(serverLevel, pos);
            if (box.isPresent()) {
                FFServices.control().ifPresent(c -> c.deisolate(serverLevel, pos));
                SealDataAccess.remove(serverLevel, pos);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        lastState = input.read("last_state", SealState.CODEC).orElse(SealState.INACTIVE);
        lastDiagnostic = input.read("last_diagnostic", RejectDiagnostic.CODEC);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("last_state", SealState.CODEC, lastState);
        lastDiagnostic.ifPresent(d -> output.store("last_diagnostic", RejectDiagnostic.CODEC, d));
    }
}
