package com.paytm.kavach.agent;

import com.paytm.kavach.model.KavachModels.AgentStep;
import com.paytm.kavach.model.KavachModels.MockTransaction;
import com.paytm.kavach.service.HeuristicScamEngine.PatternScan;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Facts gathered by tools during one investigation. Tools write here; the deterministic
 * policies read from here. The LLM never writes evidence directly, it can only cause
 * tools to run.
 */
public class Evidence {

    public enum VpaStatus { REPORTED_FRAUD, VERIFIED_MERCHANT, IMPERSONATION_PATTERN, UNKNOWN }

    public enum UrlVerdict { OFFICIAL, LOOKALIKE_IMPERSONATION, SHORTENED_LINK, RISKY_DOMAIN, IP_ADDRESS, UNVERIFIED }

    public record VpaCheck(String vpa, VpaStatus status, int reports, String detail) {}

    public record UrlCheck(String url, String host, UrlVerdict verdict, String detail) {}

    public record IncidentSignal(String category, List<String> matched) {}

    public final Set<String> vpas = new LinkedHashSet<>();
    public final Set<String> urls = new LinkedHashSet<>();
    public final Set<String> utrs = new LinkedHashSet<>();
    public final Set<String> amounts = new LinkedHashSet<>();
    public final Map<String, String> upiPayment = new LinkedHashMap<>();
    public final List<PatternScan> scans = new ArrayList<>();
    public final Map<String, VpaCheck> vpaChecks = new LinkedHashMap<>();
    public final Map<String, UrlCheck> urlChecks = new LinkedHashMap<>();
    public final Map<String, MockTransaction> transactions = new LinkedHashMap<>();
    public final Set<String> unknownUtrs = new LinkedHashSet<>();
    public IncidentSignal incident;
    private final List<AgentStep> trace = new ArrayList<>();

    public synchronized void addStep(String source, String tool, String input, String output) {
        trace.add(new AgentStep(trace.size() + 1, source, tool, input, output));
    }

    public synchronized List<AgentStep> trace() {
        return List.copyOf(trace);
    }

    /** The highest-scoring pattern scan, or null if no text was scanned. */
    public PatternScan strongestScan() {
        return scans.stream().max((a, b) -> Integer.compare(a.score(), b.score())).orElse(null);
    }

    public void addEntities(EntityExtractor.Entities e) {
        vpas.addAll(e.vpas());
        urls.addAll(e.webUrls());
        utrs.addAll(e.utrs());
        amounts.addAll(e.amounts());
        e.upiPayment().forEach(upiPayment::putIfAbsent);
    }
}
