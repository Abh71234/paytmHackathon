package com.paytm.kavach.evals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Offline eval: no LLM key, so every answer comes from the deterministic tools and policy.
 * Runs on every `mvn test`. Writes target/evals/deterministic-report.{md,json}.
 */
@SpringBootTest(properties = {
        "kavach.rate-limit.requests-per-minute=100000",
        "kavach.gemini.api-key="
})
@AutoConfigureMockMvc
class DeterministicEvalTest {

    private static final int REPEATS = 3;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void deterministicEngineMeetsQualityBar() throws Exception {
        EvalHarness harness = new EvalHarness(mockMvc, REPEATS);
        EvalHarness.Report scam = harness.runScam("/evals/scam_cases.json");
        EvalHarness.Report dispute = harness.runDisputes("/evals/dispute_cases.json");

        String md = "# Kavach deterministic eval\n\nNo LLM: tools + policy only. Each case run "
                + REPEATS + " times.\n\n" + EvalHarness.toMarkdown(scam) + EvalHarness.toMarkdown(dispute);
        Path out = Path.of("target", "evals");
        EvalHarness.write(out, "deterministic-report.md", md);
        EvalHarness.write(out, "deterministic-report.json", EvalHarness.toJson(scam, dispute));
        System.out.println(md);

        // Same input must always give the same answer when no LLM is involved.
        assertThat(scam.consistency()).isEqualTo(1.0);
        assertThat(dispute.consistency()).isEqualTo(1.0);

        // Regression floors, set from the first run of the agent pipeline (scam 95% / dispute 100%).
        // Baseline before the tool + policy rewrite was scam 57.5% (3 dangerous misses), dispute 82.4%.
        // Rules were tuned on dev cases only; holdout floors leave room for honest misses.
        assertThat(scam.count("HIGH_RISK", "SAFE")).as("dangerous misses").isZero();
        assertThat(scam.count("SAFE", "HIGH_RISK")).as("false alarms").isZero();
        assertThat(scam.accuracy("dev")).isGreaterThanOrEqualTo(0.95);
        assertThat(scam.accuracy("holdout")).isGreaterThanOrEqualTo(0.80);
        assertThat(dispute.accuracy("dev")).isGreaterThanOrEqualTo(0.95);
        assertThat(dispute.accuracy("holdout")).isGreaterThanOrEqualTo(0.80);
    }
}
