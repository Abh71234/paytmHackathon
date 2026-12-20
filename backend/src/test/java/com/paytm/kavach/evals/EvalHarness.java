package com.paytm.kavach.evals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Runs the labelled eval datasets through the real HTTP API and scores the answers.
 * Works in both modes: deterministic (no LLM) and live (Gemini agent), so the same
 * report format compares the two.
 */
public final class EvalHarness {

    public static final List<String> RISK_LEVELS = List.of("HIGH_RISK", "CAUTION", "SAFE");
    public static final List<String> DISPUTE_CATEGORIES = List.of(
            "NPCI_UDIR_TECH_DECLINE", "NPCI_SETTLEMENT_DELAY", "MERCHANT_FAKE_SCREENSHOT",
            "SOCIAL_ENGINEERING_1930", "UNAUTHORIZED_FRAUD_1930");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final MockMvc mockMvc;
    private final int repeats;

    public EvalHarness(MockMvc mockMvc, int repeats) {
        this.mockMvc = mockMvc;
        this.repeats = repeats;
    }

    /** One case's outcome across all repeats. */
    public record CaseResult(
            String id, String split, List<String> tags, String expected, String predicted,
            boolean correct, boolean consistent, List<String> problems, List<String> toolsUsed,
            String analysisMode, long avgLatencyMs) {}

    public record Report(String name, List<CaseResult> cases, List<String> labels) {

        public List<CaseResult> split(String split) {
            return split == null ? cases : cases.stream().filter(c -> c.split().equals(split)).toList();
        }

        public double accuracy(String split) {
            List<CaseResult> s = split(split);
            return s.isEmpty() ? 0 : (double) s.stream().filter(CaseResult::correct).count() / s.size();
        }

        public double consistency() {
            return cases.isEmpty() ? 0 : (double) cases.stream().filter(CaseResult::consistent).count() / cases.size();
        }

        public long count(String expected, String predicted) {
            return cases.stream().filter(c -> c.expected().equals(expected) && c.predicted().equals(predicted)).count();
        }

        /** Recall for one label: of the cases labelled X, how many were predicted X. */
        public double recall(String label) {
            long total = cases.stream().filter(c -> c.expected().equals(label)).count();
            return total == 0 ? 1 : (double) count(label, label) / total;
        }

        public double precision(String label) {
            long predicted = cases.stream().filter(c -> c.predicted().equals(label)).count();
            return predicted == 0 ? 1 : (double) count(label, label) / predicted;
        }
    }

    // ------------------------------------------------------------------ scam

    public Report runScam(String datasetResource) throws Exception {
        List<CaseResult> results = new ArrayList<>();
        for (JsonNode c : load(datasetResource)) {
            ObjectNode body = MAPPER.createObjectNode();
            body.put("inputType", c.path("inputType").asText("SMS"));
            body.put("textContent", c.path("text").asText());
            body.put("language", c.path("language").asText("en"));
            body.put("dpdpConsentGranted", true);

            List<JsonNode> runs = new ArrayList<>();
            long totalMs = 0;
            for (int i = 0; i < repeats; i++) {
                long start = System.nanoTime();
                runs.add(call("/api/v1/scam/analyze", body));
                totalMs += (System.nanoTime() - start) / 1_000_000;
            }
            JsonNode first = runs.get(0);
            String expected = c.path("expected").path("riskLevel").asText();
            String predicted = first.path("riskLevel").asText("ERROR");

            List<String> problems = new ArrayList<>();
            if (!expected.equals(predicted)) {
                problems.add("riskLevel " + predicted + " (expected " + expected + ")");
            }
            JsonNode expectedEntities = c.path("expected").path("entities");
            for (Iterator<Map.Entry<String, JsonNode>> it = expectedEntities.fields(); it.hasNext(); ) {
                var e = it.next();
                String got = first.path("extractedEntities").path(e.getKey()).asText("");
                if (!got.equals(e.getValue().asText())) {
                    problems.add("entity " + e.getKey() + "='" + got + "' (expected '" + e.getValue().asText() + "')");
                }
            }
            boolean consistent = runs.stream().map(EvalHarness::scamFingerprint).distinct().count() == 1;
            if (!consistent) {
                problems.add("output changed between repeats");
            }
            results.add(new CaseResult(
                    c.path("id").asText(), c.path("split").asText("dev"), tags(c), expected, predicted,
                    expected.equals(predicted) && entityProblemsAbsent(problems),
                    consistent, problems, toolsUsed(first), first.path("analysisMode").asText(""), totalMs / repeats));
        }
        return new Report("Scam Shield", results, RISK_LEVELS);
    }

    // --------------------------------------------------------------- dispute

    public Report runDisputes(String datasetResource) throws Exception {
        List<CaseResult> results = new ArrayList<>();
        for (JsonNode c : load(datasetResource)) {
            ObjectNode body = MAPPER.createObjectNode();
            if (c.hasNonNull("scenarioId")) {
                body.put("scenarioId", c.get("scenarioId").asText());
            }
            if (c.hasNonNull("incidentSummary")) {
                body.put("incidentSummary", c.get("incidentSummary").asText());
            }
            if (c.hasNonNull("utr")) {
                body.put("utr", c.get("utr").asText());
            }
            body.put("language", c.path("language").asText("en"));
            body.put("dpdpConsentGranted", true);

            List<JsonNode> runs = new ArrayList<>();
            long totalMs = 0;
            for (int i = 0; i < repeats; i++) {
                long start = System.nanoTime();
                runs.add(call("/api/v1/disputes/analyze", body));
                totalMs += (System.nanoTime() - start) / 1_000_000;
            }
            JsonNode first = runs.get(0);
            JsonNode exp = c.path("expected");
            String expected = exp.path("npciCategory").asText();
            String predicted = first.path("npciCategory").asText("ERROR");

            List<String> problems = new ArrayList<>();
            if (!expected.equals(predicted)) {
                problems.add("category " + predicted + " (expected " + expected + ")");
            }
            if (exp.has("severity") && !exp.get("severity").asText().equals(first.path("severity").asText())) {
                problems.add("severity " + first.path("severity").asText() + " (expected " + exp.get("severity").asText() + ")");
            }
            if (exp.has("utr") && !exp.get("utr").asText().equals(first.path("extractedEvidence").path("utr").asText())) {
                problems.add("utr '" + first.path("extractedEvidence").path("utr").asText() + "' (expected " + exp.get("utr").asText() + ")");
            }
            boolean consistent = runs.stream().map(EvalHarness::disputeFingerprint).distinct().count() == 1;
            if (!consistent) {
                problems.add("output changed between repeats");
            }
            boolean correct = problems.stream().noneMatch(p -> !p.startsWith("output changed"));
            results.add(new CaseResult(
                    c.path("id").asText(), c.path("split").asText("dev"), List.of(), expected, predicted,
                    correct, consistent, problems, toolsUsed(first), first.path("analysisMode").asText(""), totalMs / repeats));
        }
        return new Report("Dispute Co-pilot", results, DISPUTE_CATEGORIES);
    }

    // --------------------------------------------------------------- report

    public static String toMarkdown(Report r) {
        StringBuilder md = new StringBuilder();
        md.append("## ").append(r.name()).append("\n\n");
        md.append(String.format("| Metric | Value |%n|---|---|%n"));
        md.append(String.format("| Cases | %d (dev %d, holdout %d) |%n", r.cases().size(), r.split("dev").size(), r.split("holdout").size()));
        md.append(String.format("| Accuracy (all) | %.1f%% |%n", 100 * r.accuracy(null)));
        md.append(String.format("| Accuracy (dev) | %.1f%% |%n", 100 * r.accuracy("dev")));
        md.append(String.format("| Accuracy (holdout) | %.1f%% |%n", 100 * r.accuracy("holdout")));
        md.append(String.format("| Consistency across repeats | %.1f%% |%n", 100 * r.consistency()));
        if (r.labels().equals(RISK_LEVELS)) {
            md.append(String.format("| Dangerous misses (HIGH_RISK → SAFE) | %d |%n", r.count("HIGH_RISK", "SAFE")));
            md.append(String.format("| False alarms (SAFE → HIGH_RISK) | %d |%n", r.count("SAFE", "HIGH_RISK")));
        }
        md.append("\n**Per label**\n\n| Label | Precision | Recall |\n|---|---|---|\n");
        for (String l : r.labels()) {
            md.append(String.format("| %s | %.2f | %.2f |%n", l, r.precision(l), r.recall(l)));
        }
        md.append("\n**Confusion matrix** (rows = expected, columns = predicted)\n\n| |");
        r.labels().forEach(l -> md.append(' ').append(l).append(" |"));
        md.append("\n|---|").append("---|".repeat(r.labels().size())).append('\n');
        for (String e : r.labels()) {
            md.append("| **").append(e).append("** |");
            for (String p : r.labels()) {
                md.append(' ').append(r.count(e, p)).append(" |");
            }
            md.append('\n');
        }
        List<CaseResult> failures = r.cases().stream().filter(c -> !c.correct() || !c.consistent()).toList();
        md.append("\n**Failures** (").append(failures.size()).append(")\n\n");
        if (failures.isEmpty()) {
            md.append("None.\n");
        } else {
            md.append("| Case | Split | Problems |\n|---|---|---|\n");
            failures.forEach(f -> md.append("| ").append(f.id()).append(" | ").append(f.split()).append(" | ")
                    .append(String.join("; ", f.problems())).append(" |\n"));
        }
        md.append('\n');
        return md.toString();
    }

    public static void write(Path dir, String fileName, String content) throws IOException {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(fileName), content, StandardCharsets.UTF_8);
    }

    public static String toJson(Report... reports) throws IOException {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Report r : reports) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", r.name());
            m.put("accuracy", r.accuracy(null));
            m.put("accuracyDev", r.accuracy("dev"));
            m.put("accuracyHoldout", r.accuracy("holdout"));
            m.put("consistency", r.consistency());
            m.put("cases", r.cases());
            out.add(m);
        }
        return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(out);
    }

    // -------------------------------------------------------------- helpers

    private JsonNode call(String path, ObjectNode body) throws Exception {
        MvcResult res = mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(body)))
                .andReturn();
        String text = res.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return text.isBlank() ? MAPPER.createObjectNode() : MAPPER.readTree(text);
    }

    private static boolean entityProblemsAbsent(List<String> problems) {
        return problems.stream().noneMatch(p -> p.startsWith("entity "));
    }

    private static List<JsonNode> load(String resource) throws IOException {
        try (InputStream in = EvalHarness.class.getResourceAsStream(resource)) {
            Objects.requireNonNull(in, "Missing eval dataset " + resource);
            List<JsonNode> cases = new ArrayList<>();
            MAPPER.readTree(in).forEach(cases::add);
            return cases;
        }
    }

    private static List<String> tags(JsonNode c) {
        List<String> tags = new ArrayList<>();
        c.path("tags").forEach(t -> tags.add(t.asText()));
        return tags;
    }

    private static List<String> toolsUsed(JsonNode response) {
        List<String> tools = new ArrayList<>();
        response.path("agentTrace").forEach(step -> tools.add(step.path("tool").asText()));
        return tools;
    }

    /** Everything that should be identical between repeats of the same input. */
    static String scamFingerprint(JsonNode r) {
        ObjectNode f = MAPPER.createObjectNode();
        for (String k : List.of("riskLevel", "riskScore", "scamCategory", "redFlags", "extractedEntities", "headline", "recommendedAction")) {
            f.set(k, r.path(k));
        }
        f.set("trace", traceFingerprint(r));
        return f.toString();
    }

    static String disputeFingerprint(JsonNode r) {
        ObjectNode f = MAPPER.createObjectNode();
        for (String k : List.of("npciCategory", "severity", "regulatoryRoute", "slaTimeline", "guidedSteps", "plainGuidance")) {
            f.set(k, r.path(k));
        }
        ObjectNode evidence = r.path("extractedEvidence").deepCopy();
        if (evidence.isObject()) {
            evidence.remove("timestamp");
        }
        f.set("evidence", evidence);
        f.set("trace", traceFingerprint(r));
        return f.toString();
    }

    private static JsonNode traceFingerprint(JsonNode r) {
        var arr = MAPPER.createArrayNode();
        r.path("agentTrace").forEach(s -> arr.add(s.path("tool").asText() + "|" + s.path("input").asText() + "|" + s.path("output").asText()));
        return arr;
    }
}
