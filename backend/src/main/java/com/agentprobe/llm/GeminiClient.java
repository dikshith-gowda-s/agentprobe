package com.agentprobe.llm;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Google Gemini: the stronger model, used for judging. Retries on rate limits (429) and server errors. */
@Component
public class GeminiClient implements LlmClient {

    private static final int MAX_ATTEMPTS = 3;

    private final RestClient http;
    private final String apiKey;
    private final String model;

    public GeminiClient(@Value("${agentprobe.gemini.api-key}") String apiKey,
                        @Value("${agentprobe.gemini.model}") String model) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.http = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com/v1beta")
                .requestFactory(factory)
                .build();
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override
    public String provider() { return "gemini"; }

    @Override
    public LlmResponse chat(List<LlmMessage> messages, LlmOptions options) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new LlmException("GEMINI_API_KEY is not set");
        }
        Map<String, Object> body = buildBody(messages, options);

        long start = System.currentTimeMillis();
        for (int attempt = 1; ; attempt++) {
            try {
                Map<?, ?> res = http.post()
                        .uri("/models/{model}:generateContent", model)
                        .header("x-goog-api-key", apiKey) // the key goes in a header, never in the URL or logs
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(Map.class);
                return parse(res, System.currentTimeMillis() - start);
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                boolean retryable = status == 429 || status >= 500;
                if (retryable && attempt < MAX_ATTEMPTS) {
                    sleep(2000L * attempt); // back off: 2s, then 4s
                    continue;
                }
                throw new LlmException("Gemini error " + status + ": "
                        + LlmUtil.shorten(e.getResponseBodyAsString()), e);
            } catch (ResourceAccessException e) {
                throw new LlmException("Can't reach Gemini (network problem)", e);
            }
        }
    }

    private Map<String, Object> buildBody(List<LlmMessage> messages, LlmOptions options) {
        String system = messages.stream()
                .filter(m -> m.role() == LlmMessage.Role.SYSTEM)
                .map(LlmMessage::content)
                .collect(Collectors.joining("\n\n"));

        List<Map<String, Object>> contents = new ArrayList<>();
        for (LlmMessage m : messages) {
            if (m.role() == LlmMessage.Role.SYSTEM) continue;
            String role = m.role() == LlmMessage.Role.ASSISTANT ? "model" : "user";
            contents.add(Map.of("role", role, "parts", List.of(Map.of("text", m.content()))));
        }

        var config = new LinkedHashMap<String, Object>();
        config.put("temperature", options.temperature());
        config.put("maxOutputTokens", options.maxTokens());
        if (options.jsonOutput()) config.put("responseMimeType", "application/json");

        var body = new LinkedHashMap<String, Object>();
        if (!system.isBlank()) body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", system))));
        body.put("contents", contents);
        body.put("generationConfig", config);
        return body;
    }

    private LlmResponse parse(Map<?, ?> res, long latencyMs) {
        if (res == null) throw new LlmException("Gemini returned an empty response");

        StringBuilder text = new StringBuilder();
        if (res.get("candidates") instanceof List<?> candidates && !candidates.isEmpty()
                && candidates.get(0) instanceof Map<?, ?> first
                && first.get("content") instanceof Map<?, ?> content
                && content.get("parts") instanceof List<?> parts) {
            for (Object p : parts) {
                if (p instanceof Map<?, ?> part && part.get("text") != null) text.append(part.get("text"));
            }
        }
        if (text.isEmpty()) {
            Object feedback = res.get("promptFeedback");
            throw new LlmException("Gemini gave no text" + (feedback != null ? " (feedback: " + feedback + ")" : ""));
        }

        int in = 0, out = 0;
        if (res.get("usageMetadata") instanceof Map<?, ?> usage) {
            in = LlmUtil.toInt(usage.get("promptTokenCount"));
            out = LlmUtil.toInt(usage.get("candidatesTokenCount"));
        }
        return new LlmResponse(text.toString(), provider(), model, in, out, latencyMs);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Interrupted while waiting to retry", e);
        }
    }
}
