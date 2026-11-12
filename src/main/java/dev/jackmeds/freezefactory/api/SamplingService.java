package dev.jackmeds.freezefactory.api;

import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** Profiling services (PLAN §2.5.2–§2.5.4). Implemented by Track B, registered via {@link FFServices}. */
public interface SamplingService {
    /**
     * §2.5.2 inventory snapshot of every block entity inside the box except the two ports: a BE implementing
     * vanilla {@code Container} is read from its own slots; otherwise its null-side item {@code ResourceHandler}.
     */
    Map<ItemResource, Long> takeSnapshot(ServerLevel level, SealBox box);

    /**
     * §2.5.3 {@code P[r] = Out[r] - In[r] + (S1[r] - S0[r])}. Rejects with {@code COMPONENT_DRIFT} when the same
     * item appears with different components and one variant increases while another decreases between the
     * snapshots; otherwise with {@code NO_NET_OUTPUT} when every P &lt;= 0.
     *
     * @param windowTicks length of the window the ledgers cover (used by implementations for diagnostics)
     */
    ConservationResult computeConservation(Map<ItemResource, Long> inLedger, Map<ItemResource, Long> outLedger,
                                           Map<ItemResource, Long> s0, Map<ItemResource, Long> s1, long windowTicks);

    /** New §2.5.4 session (PREWARM → windows → convergence) for {@code box}. */
    SamplingSession createSession(SealBox box);
}
