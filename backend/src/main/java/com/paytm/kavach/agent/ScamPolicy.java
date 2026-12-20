package com.paytm.kavach.agent;

import com.paytm.kavach.agent.Evidence.UrlCheck;
import com.paytm.kavach.agent.Evidence.VpaCheck;
import com.paytm.kavach.service.HeuristicScamEngine;
import com.paytm.kavach.service.HeuristicScamEngine.PatternScan;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Turns tool evidence into a risk verdict. Pure function of the evidence, so the same
 * evidence always gives the same level, score and flags.
 */
public final class ScamPolicy {

    public static final List<String> LEVELS = List.of("SAFE", "CAUTION", "HIGH_RISK");

    private ScamPolicy() {}

    public record Verdict(String level, int score, String category, List<String> flags, List<String> notes) {}

    public static Verdict decide(Evidence e) {
        PatternScan scan = e.strongestScan();
        int score = scan == null ? 10 : scan.score();
        String category = scan == null ? HeuristicScamEngine.NO_SIGNAL : scan.category();
        LinkedHashSet<String> flags = new LinkedHashSet<>(scan == null ? List.of() : scan.signals());
        List<String> notes = new ArrayList<>();

        String payeeName = e.upiPayment.getOrDefault("payeeName", "");
        for (VpaCheck v : e.vpaChecks.values()) {
            switch (v.status()) {
                case REPORTED_FRAUD -> {
                    score = Math.max(score, 95);
                    category = upgrade(category, "Reported Fraud UPI ID");
                    flags.add("UPI ID " + v.vpa() + " has " + v.reports() + " fraud reports on Paytm (" + v.detail() + ").");
                }
                case IMPERSONATION_PATTERN -> {
                    score = Math.max(score, 55);
                    category = upgrade(category, "Impersonation UPI Handle");
                    flags.add("UPI ID " + v.vpa() + " imitates a support/refund desk. Official refunds never come from such handles.");
                }
                case VERIFIED_MERCHANT -> {
                    if (!payeeName.isBlank() && !namesMatch(payeeName, v.detail())) {
                        score = Math.max(score, 75);
                        category = upgrade(category, "Tampered QR: Name Mismatch");
                        flags.add("QR shows payee name '" + payeeName + "' but " + v.vpa() + " is registered to '" + v.detail() + "'. The QR may have been altered.");
                    } else {
                        notes.add("Verified merchant: " + v.vpa() + " belongs to " + v.detail() + ".");
                    }
                }
                default -> { }
            }
        }
        for (UrlCheck u : e.urlChecks.values()) {
            switch (u.verdict()) {
                case LOOKALIKE_IMPERSONATION -> {
                    score = Math.max(score, 85);
                    category = upgrade(category, "Lookalike / Shortened Phishing Link");
                    flags.add("Link " + u.host() + ": " + u.detail() + ".");
                }
                case IP_ADDRESS -> {
                    score = Math.max(score, 60);
                    flags.add("Link " + u.host() + ": " + u.detail() + ".");
                }
                case SHORTENED_LINK, RISKY_DOMAIN -> {
                    score = Math.max(score, 50);
                    category = upgrade(category, "Lookalike / Shortened Phishing Link");
                    flags.add("Link " + u.host() + ": " + u.detail() + ".");
                }
                case OFFICIAL -> notes.add("Link " + u.host() + " is an official domain.");
                default -> { }
            }
        }
        score = Math.min(99, Math.max(5, score));
        return new Verdict(HeuristicScamEngine.levelForScore(score), score, category, List.copyOf(flags), notes);
    }

    /**
     * Combines the policy verdict with the model's proposal.
     * - The model can never lower the policy level.
     * - On text input it may raise SAFE to CAUTION (a "verify first" nudge), not to HIGH_RISK.
     * - With an image it may raise to HIGH_RISK, because only the model can see the pixels.
     * Returns the final level; the score is the policy score, or a fixed value per level if raised.
     */
    public static Verdict reconcile(Verdict policy, String modelLevel, boolean hasImage) {
        if (modelLevel == null || !LEVELS.contains(modelLevel)) {
            return policy;
        }
        int p = LEVELS.indexOf(policy.level());
        int m = LEVELS.indexOf(modelLevel);
        if (m <= p) {
            return policy;
        }
        int allowed = hasImage ? m : Math.min(m, LEVELS.indexOf("CAUTION"));
        if (allowed <= p) {
            return policy;
        }
        String level = LEVELS.get(allowed);
        int score = level.equals("HIGH_RISK") ? Math.max(policy.score(), 75) : Math.max(policy.score(), 45);
        return new Verdict(level, score, policy.category(), policy.flags(), policy.notes());
    }

    private static String upgrade(String current, String candidate) {
        return current.equals(HeuristicScamEngine.NO_SIGNAL) || current.equals("Standard UPI Payment Request")
                ? candidate : current;
    }

    private static boolean namesMatch(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        String y = b.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return !x.isEmpty() && (x.contains(y) || y.contains(x));
    }
}
