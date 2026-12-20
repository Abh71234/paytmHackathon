package com.paytm.kavach.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.paytm.kavach.service.PiiRedactorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Tool-calling loop over Gemini function calling.
 *
 * <p>Each turn the model must call a function (mode ANY). Tool calls are executed through
 * {@link ToolRegistry} and their results, PII-masked, are sent back. The loop ends when the
 * model calls the task's finish tool, or fails closed (empty result) on: no reply, a reply
 * without a function call, too many turns, or the time budget running out. The caller then
 * falls back to the deterministic path.
 */
@Component
public class AgentRunner {

    private static final Logger log = LoggerFactory.getLogger(AgentRunner.class);
    private static final int MAX_CALLS_PER_TURN = 8;

    private final LlmClient llm;
    private final ToolRegistry registry;
    private final PiiRedactorService redactor;
    private final ObjectMapper mapper;
    private final int maxTurns;
    private final long timeBudgetMillis;
    private final Integer seed;
    private final Double temperature;

    public AgentRunner(
            LlmClient llm,
            ToolRegistry registry,
            PiiRedactorService redactor,
            ObjectMapper mapper,
            @Value("${kavach.agent.max-turns:6}") int maxTurns,
            @Value("${kavach.agent.time-budget-seconds:40}") int timeBudgetSeconds,
            @Value("${kavach.agent.seed:42}") String seed,
            @Value("${kavach.agent.temperature:}") String temperature
    ) {
        this.llm = llm;
        this.registry = registry;
        this.redactor = redactor;
        this.mapper = mapper;
        this.maxTurns = maxTurns;
        this.timeBudgetMillis = timeBudgetSeconds * 1000L;
        this.seed = seed == null || seed.isBlank() ? null : Integer.valueOf(seed.trim());
        this.temperature = temperature == null || temperature.isBlank() ? null : Double.valueOf(temperature.trim());
    }

    /** What to investigate and how the model must finish. */
    public record Task(
            String systemInstruction,
            List<Map<String, Object>> userParts,
            List<String> tools,
            String finishTool,
            String finishDescription,
            Map<String, Object> finishProperties,
            List<String> finishRequired) {}

    public record Result(JsonNode finishArgs, int modelTurns) {}

    public boolean isAvailable(String apiKey) {
        return llm.isAvailable(apiKey);
    }

    public Optional<Result> run(Task task, Evidence evidence, String apiKey) {
        if (!llm.isAvailable(apiKey)) {
            return Optional.empty();
        }
        long deadline = System.currentTimeMillis() + timeBudgetMillis;
        ArrayNode contents = mapper.createArrayNode();
        ObjectNode userTurn = contents.addObject();
        userTurn.put("role", "user");
        userTurn.set("parts", mapper.valueToTree(task.userParts()));

        ObjectNode base = baseRequest(task);
        for (int turn = 1; turn <= maxTurns; turn++) {
            if (System.currentTimeMillis() > deadline) {
                log.warn("Agent time budget exhausted after {} turn(s)", turn - 1);
                return Optional.empty();
            }
            ObjectNode body = base.deepCopy();
            body.set("contents", contents.deepCopy());
            Optional<JsonNode> reply = llm.generateContent(body, apiKey);
            if (reply.isEmpty()) {
                return Optional.empty();
            }
            JsonNode content = reply.get().path("candidates").path(0).path("content");
            if (!content.isObject() || !content.path("parts").isArray()) {
                return Optional.empty();
            }
            // Append the model turn verbatim: Gemini 3 models need their thought signatures back.
            ObjectNode modelTurn = content.deepCopy();
            if (!modelTurn.has("role")) {
                modelTurn.put("role", "model");
            }
            contents.add(modelTurn);

            List<JsonNode> calls = new ArrayList<>();
            content.path("parts").forEach(p -> {
                if (p.has("functionCall")) {
                    calls.add(p.get("functionCall"));
                }
            });
            if (calls.isEmpty()) {
                return Optional.empty();
            }

            JsonNode finish = null;
            ArrayNode responses = mapper.createArrayNode();
            int executed = 0;
            for (JsonNode call : calls) {
                String name = call.path("name").asText("");
                JsonNode args = call.path("args").isObject() ? call.path("args") : mapper.createObjectNode();
                if (name.equals(task.finishTool())) {
                    finish = args;
                    continue;
                }
                Map<String, Object> data;
                if (!task.tools().contains(name)) {
                    data = Map.of("error", "Tool '" + name + "' is not available. Use one of " + task.tools()
                            + " or " + task.finishTool() + ".");
                    evidence.addStep("MODEL", name, "", "rejected: not an allowed tool");
                } else if (executed >= MAX_CALLS_PER_TURN) {
                    data = Map.of("error", "Too many tool calls in one turn.");
                } else {
                    data = registry.execute(name, args, evidence, "MODEL").data();
                    executed++;
                }
                ObjectNode fr = responses.addObject().putObject("functionResponse");
                fr.put("name", name);
                if (call.hasNonNull("id")) {
                    fr.set("id", call.get("id"));
                }
                fr.set("response", redactStrings(mapper.valueToTree(data)));
            }
            if (finish != null) {
                evidence.addStep("MODEL", task.finishTool(), summarizeFinish(finish), "proposal received after " + turn + " model turn(s)");
                return Optional.of(new Result(finish, turn));
            }
            ObjectNode toolTurn = contents.addObject();
            toolTurn.put("role", "user");
            toolTurn.set("parts", responses);
        }
        log.warn("Agent did not finish within {} turns", maxTurns);
        return Optional.empty();
    }

    private ObjectNode baseRequest(Task task) {
        ObjectNode body = mapper.createObjectNode();
        body.putObject("systemInstruction").putArray("parts").addObject().put("text", task.systemInstruction());

        List<Map<String, Object>> decls = new ArrayList<>(registry.declarations(task.tools()));
        decls.add(Map.of(
                "name", task.finishTool(),
                "description", task.finishDescription(),
                "parameters", Map.of("type", "object", "properties", task.finishProperties(), "required", task.finishRequired())));
        body.putArray("tools").addObject().set("functionDeclarations", mapper.valueToTree(decls));

        List<String> allowed = new ArrayList<>(task.tools());
        allowed.add(task.finishTool());
        ObjectNode fcc = body.putObject("toolConfig").putObject("functionCallingConfig");
        fcc.put("mode", "ANY");
        fcc.set("allowedFunctionNames", mapper.valueToTree(allowed));

        ObjectNode gen = body.putObject("generationConfig");
        if (seed != null) {
            gen.put("seed", seed);
        }
        if (temperature != null) {
            gen.put("temperature", temperature);
        }
        return body;
    }

    /** Masks Aadhaar / PAN / phone / account numbers in every string the model will read. */
    private JsonNode redactStrings(JsonNode node) {
        if (node.isTextual()) {
            return new TextNode(redactor.redact(node.asText()).redactedText());
        }
        if (node.isObject()) {
            ObjectNode copy = mapper.createObjectNode();
            for (Iterator<Map.Entry<String, JsonNode>> it = node.fields(); it.hasNext(); ) {
                var e = it.next();
                copy.set(e.getKey(), redactStrings(e.getValue()));
            }
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = mapper.createArrayNode();
            node.forEach(n -> copy.add(redactStrings(n)));
            return copy;
        }
        return node;
    }

    private static String summarizeFinish(JsonNode args) {
        for (String key : List.of("riskLevel", "npciCategory")) {
            if (args.hasNonNull(key)) {
                return key + "=" + args.get(key).asText();
            }
        }
        return "";
    }
}
