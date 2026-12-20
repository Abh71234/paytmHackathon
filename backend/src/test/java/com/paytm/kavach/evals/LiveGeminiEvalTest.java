package com.paytm.kavach.evals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Same datasets, with the Gemini agent switched on. Opt-in because it costs API calls and needs a key:
 *
 * <pre>
 * KAVACH_LIVE_EVAL=true GEMINI_API_KEY=... [KAVACH_EVAL_REPEATS=3] mvn test -Dtest=LiveGeminiEvalTest
 * </pre>
 *
 * Writes target/evals/live-report.{md,json}. Consistency here measures how often the model's runs agree
 * with each other; the deterministic policy keeps the risk level stable even when the model's text varies.
 */
@EnabledIfEnvironmentVariable(named = "KAVACH_LIVE_EVAL", matches = "true")
@SpringBootTest(properties = {
        "kavach.rate-limit.requests-per-minute=100000",
        "kavach.gemini.max-server-calls-per-hour=100000"
})
@AutoConfigureMockMvc
class LiveGeminiEvalTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void geminiAgentEval() throws Exception {
        int repeats = Integer.parseInt(System.getenv().getOrDefault("KAVACH_EVAL_REPEATS", "3"));
        EvalHarness harness = new EvalHarness(mockMvc, repeats);
        EvalHarness.Report scam = harness.runScam("/evals/scam_cases.json");
        EvalHarness.Report dispute = harness.runDisputes("/evals/dispute_cases.json");

        long agentRuns = scam.cases().stream().filter(c -> c.analysisMode().startsWith("GEMINI")).count()
                + dispute.cases().stream().filter(c -> c.analysisMode().startsWith("GEMINI")).count();
        int total = scam.cases().size() + dispute.cases().size();

        String md = "# Kavach live Gemini eval\n\nEach case run " + repeats + " times. Cases answered by the Gemini agent: "
                + agentRuns + " / " + total + " (the rest fell back to the deterministic agent).\n\n"
                + EvalHarness.toMarkdown(scam) + EvalHarness.toMarkdown(dispute);
        Path out = Path.of("target", "evals");
        EvalHarness.write(out, "live-report.md", md);
        EvalHarness.write(out, "live-report.json", EvalHarness.toJson(scam, dispute));
        System.out.println(md);

        assertThat(agentRuns).as("the agent must actually run; check GEMINI_API_KEY and GEMINI_MODEL").isPositive();
        assertThat(scam.count("HIGH_RISK", "SAFE")).as("dangerous misses").isZero();
    }
}
