package com.kuizu.ai;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

public class AiChatDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatRequest {
        private String role; // "ADMIN" or "STUDENT"
        private String message;
        private List<ChatMessage> history = new ArrayList<>();
        private ChatContext context = new ChatContext();
        private LlmConfig llmConfig = new LlmConfig();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatMessage {
        private String role; // "user" or "assistant"
        private String content;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatContext {
        private Long examId;
        private Long resultId;
        private Long studentId;
        private String uniqueLink;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LlmConfig {
        private String provider; // "auto", "local", "gemini", "openai"
        private String apiKey;
        private String model;
        private String baseUrl;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActionRecord {
        private String tool;
        private String summary;
        private boolean success;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatResponse {
        private String reply;
        private String mode; // "LOCAL", "GEMINI", "OPENAI"
        private boolean dataChanged;
        private String navigateTo;
        private List<ActionRecord> actionsExecuted = new ArrayList<>();
        private List<String> suggestedFollowUps = new ArrayList<>();

        public ChatResponse(String reply, String mode, boolean dataChanged, List<ActionRecord> actionsExecuted, List<String> suggestedFollowUps) {
            this.reply = reply;
            this.mode = mode;
            this.dataChanged = dataChanged;
            this.actionsExecuted = actionsExecuted;
            this.suggestedFollowUps = suggestedFollowUps;
        }
    }
}
