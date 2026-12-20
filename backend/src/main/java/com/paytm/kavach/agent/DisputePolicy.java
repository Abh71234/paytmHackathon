package com.paytm.kavach.agent;

import com.paytm.kavach.model.KavachModels.MockTransaction;

/**
 * Picks the complaint category from evidence, in a fixed order of trust:
 *   1. keyword classifier on the user's own words (specific match),
 *   2. passbook status of a transaction the tools found,
 *   3. the model's category (only used when 1 and 2 have no signal, e.g. Hindi/Kannada text),
 *   4. technical decline as the safe default.
 */
public final class DisputePolicy {

    private DisputePolicy() {}

    public record Decision(String category, String basis) {}

    public static Decision decide(Evidence e, String modelCategory) {
        if (e.incident != null && !ResolutionCatalog.NO_SIGNAL.equals(e.incident.category())) {
            return new Decision(e.incident.category(), "classifier matched " + e.incident.matched());
        }
        for (MockTransaction t : e.transactions.values()) {
            String c = ResolutionCatalog.categoryForTransactionStatus(t.status());
            if (!ResolutionCatalog.NO_SIGNAL.equals(c)) {
                return new Decision(c, "passbook status " + t.status() + " for UTR " + t.utr());
            }
        }
        if (ResolutionCatalog.isCategory(modelCategory)) {
            return new Decision(modelCategory, "model judgement (no keyword or passbook signal)");
        }
        return new Decision(ResolutionCatalog.TECH, "default: no fraud signal found");
    }
}
