package com.paytm.kavach.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.paytm.kavach.agent.AgentTool;
import com.paytm.kavach.agent.Evidence;
import com.paytm.kavach.service.HeuristicScamEngine;
import com.paytm.kavach.service.HeuristicScamEngine.PatternScan;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ScanScamPatternsTool implements AgentTool {

    private final HeuristicScamEngine engine;

    public ScanScamPatternsTool(HeuristicScamEngine engine) {
        this.engine = engine;
    }

    @Override
    public String name() {
        return "scan_scam_patterns";
    }

    @Override
    public String description() {
        return "Score text against known Indian UPI scam patterns (PIN-to-receive traps, KYC/utility threats, "
                + "remote-access apps, lottery/task fraud, credential requests). Returns a 0-100 score and the signals found.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("text", AgentTool.stringParam("The message, QR payload or screenshot text to scan."));
    }

    @Override
    public List<String> required() {
        return List.of("text");
    }

    @Override
    public Output run(JsonNode args, Evidence evidence) {
        PatternScan scan = engine.scan(args.path("text").asText(""));
        evidence.scans.add(scan);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("score", scan.score());
        data.put("level", scan.level());
        data.put("category", scan.category());
        data.put("signals", scan.signals());
        return new Output(data, "score " + scan.score() + " (" + scan.level() + "), " + scan.signals().size()
                + " signal(s), category: " + scan.category());
    }
}
