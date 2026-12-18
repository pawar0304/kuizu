package com.kuizu.ai;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AiChatController {

    @Autowired
    private AiLlmClient aiLlmClient;

    @PostMapping("/chat")
    public ResponseEntity<AiChatDtos.ChatResponse> chat(@RequestBody AiChatDtos.ChatRequest request) {
        return ResponseEntity.ok(aiLlmClient.chat(request));
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        AiLlmClient.EffectiveConfig cfg = aiLlmClient.resolveConfig(null);
        return ResponseEntity.ok(Map.of(
                "serverDefaultProvider", cfg.provider(),
                "hasServerApiKey", !cfg.apiKey().isBlank(),
                "localModeAvailable", true
        ));
    }
}
