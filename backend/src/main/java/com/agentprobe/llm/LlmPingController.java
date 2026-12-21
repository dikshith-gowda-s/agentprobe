package com.agentprobe.llm;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** A quick health check: does each LLM answer, how fast, and how many tokens? */
@RestController
@RequestMapping("/api/llm")
public class LlmPingController {

    private final OllamaClient ollama;
    private final GeminiClient gemini;

    public LlmPingController(OllamaClient ollama, GeminiClient gemini) {
        this.ollama = ollama;
        this.gemini = gemini;
    }

    @GetMapping("/ping")
    public Map<String, Object> ping(@RequestParam(defaultValue = "ollama") String provider) {
        LlmClient client = "gemini".equalsIgnoreCase(provider) ? gemini : ollama;
        LlmResponse r = client.ask("You are being health-checked. Reply in one short sentence.",
                "Say hello to AgentProbe.", LlmOptions.defaults().withMaxTokens(60));
        return Map.of("provider", r.provider(), "model", r.model(), "reply", r.text().trim(),
                "latencyMs", r.latencyMs(), "inputTokens", r.inputTokens(), "outputTokens", r.outputTokens());
    }

    @ExceptionHandler(LlmException.class)
    public ResponseEntity<Map<String, String>> llmError(LlmException e) {
        return ResponseEntity.status(502).body(Map.of("error", e.getMessage()));
    }
}
