package com.kuizu.ai;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class AiLlmClient {

    @Autowired
    private AiToolExecutor toolExecutor;

    @Autowired
    private AiLocalFallbackService localFallbackService;

    @Value("${kuizu.ai.provider:local}")
    private String defaultProvider;

    @Value("${kuizu.ai.api-key:}")
    private String defaultApiKey;

    @Value("${kuizu.ai.model:}")
    private String defaultModel;

    @Value("${kuizu.ai.base-url:}")
    private String defaultBaseUrl;

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public record EffectiveConfig(String provider, String apiKey, String model, String baseUrl) {}

    public EffectiveConfig resolveConfig(AiChatDtos.LlmConfig reqCfg) {
        String provider = (reqCfg != null && notBlank(reqCfg.getProvider()) && !"auto".equalsIgnoreCase(reqCfg.getProvider()))
                ? reqCfg.getProvider().trim().toLowerCase()
                : defaultProvider.trim().toLowerCase();
        String apiKey = (reqCfg != null && notBlank(reqCfg.getApiKey()))
                ? reqCfg.getApiKey().trim()
                : defaultApiKey.trim();
        String model = (reqCfg != null && notBlank(reqCfg.getModel()))
                ? reqCfg.getModel().trim()
                : defaultModel.trim();
        String baseUrl = (reqCfg != null && notBlank(reqCfg.getBaseUrl()))
                ? reqCfg.getBaseUrl().trim()
                : defaultBaseUrl.trim();

        if ("local".equals(provider) || apiKey.isBlank()) {
            return new EffectiveConfig("local", "", "", "");
        }
        return new EffectiveConfig(provider, apiKey, model, baseUrl);
    }

    public AiChatDtos.ChatResponse chat(AiChatDtos.ChatRequest request) {
        EffectiveConfig cfg = resolveConfig(request.getLlmConfig());
        if ("local".equals(cfg.provider())) {
            return localFallbackService.handle(request);
        }

        try {
            if ("gemini".equals(cfg.provider())) {
                return runGeminiLoop(request, cfg);
            } else {
                return runOpenAiLoop(request, cfg);
            }
        } catch (Exception e) {
            AiChatDtos.ChatResponse fallback = localFallbackService.handle(request);
            fallback.setReply("⚠️ *External LLM (" + cfg.provider().toUpperCase() + ") error: " + sanitizeError(e.getMessage())
                    + " — switched to Built-in Local Mode for this turn.*\n\n" + fallback.getReply());
            return fallback;
        }
    }

    private AiChatDtos.ChatResponse runOpenAiLoop(AiChatDtos.ChatRequest request, EffectiveConfig cfg) throws Exception {
        String role = request.getRole() != null ? request.getRole().toUpperCase() : "ADMIN";
        String baseUrl = notBlank(cfg.baseUrl()) ? cfg.baseUrl().replaceAll("/+$", "") : "https://api.openai.com/v1";
        String model = notBlank(cfg.model()) ? cfg.model() : "gpt-4o-mini";

        ArrayNode messages = mapper.createArrayNode();
        ObjectNode sys = messages.addObject();
        sys.put("role", "system");
        sys.put("content", buildSystemPrompt(role, request.getContext()));

        if (request.getHistory() != null) {
            for (AiChatDtos.ChatMessage hm : request.getHistory()) {
                ObjectNode m = messages.addObject();
                m.put("role", "assistant".equalsIgnoreCase(hm.getRole()) ? "assistant" : "user");
                m.put("content", hm.getContent() != null ? hm.getContent() : "");
            }
        }

        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");
        userMsg.put("content", request.getMessage());

        ArrayNode tools = toolExecutor.buildOpenAiTools(role);
        AtomicBoolean dataChanged = new AtomicBoolean(false);
        AtomicReference<String> navigateTo = new AtomicReference<>();
        List<AiChatDtos.ActionRecord> actions = new ArrayList<>();

        for (int step = 0; step < 6; step++) {
            ObjectNode payload = mapper.createObjectNode();
            payload.put("model", model);
            payload.set("messages", messages);
            if (!tools.isEmpty()) {
                payload.set("tools", tools);
                payload.put("tool_choice", "auto");
            }

            HttpRequest httpReq = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .timeout(Duration.ofSeconds(45))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + cfg.apiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> resp = httpClient.send(httpReq, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IllegalStateException("HTTP " + resp.statusCode() + ": " + resp.body());
            }

            JsonNode root = mapper.readTree(resp.body());
            JsonNode msgNode = root.path("choices").path(0).path("message");
            JsonNode toolCalls = msgNode.path("tool_calls");

            if (toolCalls.isArray() && !toolCalls.isEmpty()) {
                messages.add(msgNode);
                for (JsonNode tc : toolCalls) {
                    String callId = tc.path("id").asText();
                    String fnName = tc.path("function").path("name").asText();
                    String argsRaw = tc.path("function").path("arguments").asText("{}");
                    JsonNode argsNode = parseJsonSafe(argsRaw);

                    ObjectNode toolResult = toolExecutor.executeTool(
                            role, fnName, argsNode, request.getContext(), dataChanged, navigateTo, actions);

                    ObjectNode toolMsg = messages.addObject();
                    toolMsg.put("role", "tool");
                    toolMsg.put("tool_call_id", callId);
                    toolMsg.put("content", mapper.writeValueAsString(toolResult));
                }
            } else {
                String text = msgNode.path("content").asText("Done.");
                return new AiChatDtos.ChatResponse(text, "OPENAI", dataChanged.get(), navigateTo.get(), actions, defaultFollowUps(role));
            }
        }

        return new AiChatDtos.ChatResponse("Completed requested actions.", "OPENAI", dataChanged.get(), navigateTo.get(), actions, defaultFollowUps(role));
    }

    private AiChatDtos.ChatResponse runGeminiLoop(AiChatDtos.ChatRequest request, EffectiveConfig cfg) throws Exception {
        String role = request.getRole() != null ? request.getRole().toUpperCase() : "ADMIN";
        String model = notBlank(cfg.model()) ? cfg.model() : "gemini-2.5-flash";
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + cfg.apiKey();

        ArrayNode contents = mapper.createArrayNode();
        if (request.getHistory() != null) {
            for (AiChatDtos.ChatMessage hm : request.getHistory()) {
                ObjectNode c = contents.addObject();
                c.put("role", "assistant".equalsIgnoreCase(hm.getRole()) ? "model" : "user");
                c.putArray("parts").addObject().put("text", hm.getContent() != null ? hm.getContent() : "");
            }
        }
        ObjectNode userTurn = contents.addObject();
        userTurn.put("role", "user");
        userTurn.putArray("parts").addObject().put("text", request.getMessage());

        ArrayNode tools = toolExecutor.buildGeminiTools(role);
        AtomicBoolean dataChanged = new AtomicBoolean(false);
        AtomicReference<String> navigateTo = new AtomicReference<>();
        List<AiChatDtos.ActionRecord> actions = new ArrayList<>();

        for (int step = 0; step < 6; step++) {
            ObjectNode payload = mapper.createObjectNode();
            ObjectNode sysInst = payload.putObject("systemInstruction");
            sysInst.putArray("parts").addObject().put("text", buildSystemPrompt(role, request.getContext()));
            payload.set("contents", contents);
            payload.set("tools", tools);

            HttpRequest httpReq = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(45))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> resp = httpClient.send(httpReq, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IllegalStateException("HTTP " + resp.statusCode() + ": " + resp.body());
            }

            JsonNode root = mapper.readTree(resp.body());
            JsonNode candidateContent = root.path("candidates").path(0).path("content");
            JsonNode parts = candidateContent.path("parts");

            List<JsonNode> fnCalls = new ArrayList<>();
            StringBuilder textReply = new StringBuilder();
            if (parts.isArray()) {
                for (JsonNode p : parts) {
                    if (p.has("functionCall")) fnCalls.add(p.get("functionCall"));
                    if (p.has("text")) textReply.append(p.get("text").asText());
                }
            }

            if (!fnCalls.isEmpty()) {
                contents.add(candidateContent);
                ObjectNode fnRespTurn = contents.addObject();
                fnRespTurn.put("role", "user");
                ArrayNode respParts = fnRespTurn.putArray("parts");
                for (JsonNode fc : fnCalls) {
                    String fnName = fc.path("name").asText();
                    JsonNode argsNode = fc.path("args");

                    ObjectNode toolResult = toolExecutor.executeTool(
                            role, fnName, argsNode, request.getContext(), dataChanged, navigateTo, actions);

                    ObjectNode frPart = respParts.addObject().putObject("functionResponse");
                    frPart.put("name", fnName);
                    frPart.set("response", toolResult);
                }
            } else {
                String finalTxt = textReply.length() > 0 ? textReply.toString() : "Done.";
                return new AiChatDtos.ChatResponse(finalTxt, "GEMINI", dataChanged.get(), navigateTo.get(), actions, defaultFollowUps(role));
            }
        }

        return new AiChatDtos.ChatResponse("Completed requested actions.", "GEMINI", dataChanged.get(), navigateTo.get(), actions, defaultFollowUps(role));
    }

    private String buildSystemPrompt(String role, AiChatDtos.ChatContext context) {
        StringBuilder sb = new StringBuilder();
        if ("STUDENT".equals(role)) {
            sb.append("You are Kuizu AI Study Coach helping a student after submitting a quiz. ")
              .append("Always use the provided tools to inspect the student's actual attempt, explain incorrect answers clearly, and build personalized study plans. ");
        } else {
            sb.append("You are Kuizu AI Instructor Assistant inside the Kuizu quiz platform. ")
              .append("Use the provided database tools to create/update exams, generate/import/adjust questions (pass full JSON arrays in questionsJson or updatedQuestionsJson when creating/modifying questions for maximum quality!), analyze student/class performance, and call navigate_to_page whenever the user asks to open/visit/go to a page. ");
        }
        if (context != null) {
            if (context.getExamId() != null) sb.append("Active examId in UI: ").append(context.getExamId()).append(". ");
            if (context.getResultId() != null) sb.append("Active resultId in UI: ").append(context.getResultId()).append(". ");
            if (context.getStudentId() != null) sb.append("Active studentId in UI: ").append(context.getStudentId()).append(". ");
        }
        sb.append("Format replies cleanly with concise Markdown.");
        return sb.toString();
    }

    private List<String> defaultFollowUps(String role) {
        if ("STUDENT".equals(role)) {
            return List.of("Explain my incorrect answers", "Generate a personalized study plan");
        }
        return List.of("List all exams", "Show weak questions in this exam");
    }

    private JsonNode parseJsonSafe(String raw) {
        try {
            return mapper.readTree(raw);
        } catch (Exception e) {
            return mapper.createObjectNode();
        }
    }

    private String sanitizeError(String msg) {
        if (msg == null) return "Unknown error";
        return msg.length() > 160 ? msg.substring(0, 160) + "..." : msg;
    }

    private boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
