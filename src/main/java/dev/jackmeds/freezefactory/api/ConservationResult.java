package dev.jackmeds.freezefactory.api;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Result of the conservation equation {@code P[r] = Out[r] - In[r] + (S1[r] - S0[r])} (PLAN §2.5.3).
 *
 * @param net          P[r] for every resource with P != 0 (immutable, normalized)
 * @param rejectReason {@code NO_NET_OUTPUT} or {@code COMPONENT_DRIFT} when the window is unusable
 */
public record ConservationResult(Map<ItemResource, Long> net, Optional<RejectReason> rejectReason) {
    public ConservationResult {
        net = ResourceCounts.normalize(net);
        rejectReason = rejectReason == null ? Optional.empty() : rejectReason;
    }

    public boolean isOk() {
        return rejectReason.isEmpty();
    }

    /** Resources with P &lt; 0, as positive consumption counts (recipe inputs). */
    public Map<ItemResource, Long> inputs() {
        Map<ItemResource, Long> out = new LinkedHashMap<>();
        net.forEach((r, p) -> {
            if (p < 0) {
                out.put(r, -p);
            }
        });
        return ResourceCounts.normalize(out);
    }

    /** Resources with P &gt; 0 (recipe outputs). */
    public Map<ItemResource, Long> outputs() {
        Map<ItemResource, Long> out = new LinkedHashMap<>();
        net.forEach((r, p) -> {
            if (p > 0) {
                out.put(r, p);
            }
        });
        return ResourceCounts.normalize(out);
    }

    /** Recipe over {@code windowTicks} built from {@link #inputs()} / {@link #outputs()}. */
    public Recipe toRecipe(long windowTicks) {
        return new Recipe(inputs(), outputs(), windowTicks);
    }
}
