package dev.jackmeds.freezefactory.api;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Outcome of {@link SealControl#validateAndCreateBox}: exactly one of {@code box} / {@code error} is non-null.
 *
 * @param box   validated box (state {@link SealState#AUDIT}, not yet registered in the chunk attachment)
 * @param error first failed check (§2.1 order)
 */
public record ValidationResult(@Nullable SealBox box, @Nullable RejectDiagnostic error) {
    public ValidationResult {
        if ((box == null) == (error == null)) {
            throw new IllegalArgumentException("Exactly one of box / error must be present");
        }
    }

    public static ValidationResult ok(SealBox box) {
        return new ValidationResult(Objects.requireNonNull(box), null);
    }

    public static ValidationResult fail(RejectDiagnostic error) {
        return new ValidationResult(null, Objects.requireNonNull(error));
    }

    public boolean isOk() {
        return box != null;
    }
}
