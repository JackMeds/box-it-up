package dev.jackmeds.freezefactory.api;

import java.util.Objects;

/** One step of a {@link SamplingSession} (PLAN §2.5.4). */
public sealed interface SamplingStepResult {
    /** Still in PREWARM; {@code permille} = overall PREWARM+SAMPLING progress 0..1000. */
    record Prewarming(int permille) implements SamplingStepResult {
        public Prewarming {
            permille = Math.clamp(permille, 0, 1000);
        }
    }

    /** In SAMPLING; {@code permille} = overall progress 0..1000. */
    record Sampling(int permille) implements SamplingStepResult {
        public Sampling {
            permille = Math.clamp(permille, 0, 1000);
        }
    }

    /** Converged: two consecutive valid windows agreed; {@code recipe} = their sum. */
    record Converged(Recipe recipe) implements SamplingStepResult {
        public Converged {
            Objects.requireNonNull(recipe, "recipe");
        }
    }

    /** Failed: NOT_STEADY / STARVED / NO_NET_OUTPUT / COMPONENT_DRIFT. */
    record Rejected(RejectDiagnostic diagnostic) implements SamplingStepResult {
        public Rejected {
            Objects.requireNonNull(diagnostic, "diagnostic");
        }
    }

    /** True for {@link Converged} and {@link Rejected} (the session is finished). */
    default boolean isTerminal() {
        return this instanceof Converged || this instanceof Rejected;
    }
}
