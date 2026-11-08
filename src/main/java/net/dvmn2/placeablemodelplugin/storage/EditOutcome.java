package net.dvmn2.placeablemodelplugin.storage;

import java.util.List;

/**
 * Result of an edit together with the validation problems that explain {@link EditResult#INVALID_VALUE}.
 *
 * @param result   the outcome
 * @param problems English descriptions of rejected values; empty unless {@code result} is {@code INVALID_VALUE}
 */
public record EditOutcome(EditResult result, List<String> problems) {

    public EditOutcome {
        problems = List.copyOf(problems);
    }

    /** Outcome without problem details. */
    public static EditOutcome of(EditResult result) {
        return new EditOutcome(result, List.of());
    }

    /** Rejection caused by the given validation problems. */
    public static EditOutcome invalid(List<String> problems) {
        return new EditOutcome(EditResult.INVALID_VALUE, problems);
    }
}
