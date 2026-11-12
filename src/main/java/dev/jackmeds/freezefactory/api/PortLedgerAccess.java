package dev.jackmeds.freezefactory.api;

import java.util.Map;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Proxy port access (PLAN §2.5.1), implemented by {@code PortBlockEntity}. Obtain it with
 * {@code level.getBlockEntity(pos) instanceof PortLedgerAccess port}.
 * <p>
 * Ledger semantics: input_port counts {@code In[r]} for every item it pushes into the in-box neighbour;
 * output_port counts {@code Out[r]} for every item inserted through its in-box face. Ledger updates are
 * transactional (rolled back with the transaction that moved the items).
 */
public interface PortLedgerAccess {
    /** True for input_port, false for output_port. */
    boolean isInputPort();

    /** {@code FACING} property = the face pointing into the box. */
    Direction getInnerFacing();

    /**
     * Unrestricted 9-slot buffer (no face rules, no ledger). For the black box executor inside its root
     * transaction (§2.5.5) and for tests.
     */
    ResourceHandler<ItemResource> getBufferHandler();

    /** Immutable copy of the ledger ({@code In} for input_port, {@code Out} for output_port). */
    Map<ItemResource, Long> getLedgerCounts();

    /** Clears the ledger (start of a sampling window). */
    void resetLedger();

    /** The buffer was completely empty at the start of the port's last server tick (starved signal, §2.5.4). */
    boolean wasBufferEmptyLastTick();

    /** Every slot was occupied and at capacity at the start of the port's last server tick (blocked, §2.5.4). */
    boolean wasBufferFullLastTick();
}
