package com.agentprobe.llm;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Local LLM via Ollama: free and unlimited, used for high-volume test generation. */
@Component
public class OllamaClient implements LlmClient {

    private final RestClient http;
    private final String model;

    public OllamaClient(@Value("${agentprobe.ollama.base-url}") String baseUrl,
                        @Value("${agentprobe.ollama.model}") String model) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofMinutes(3)); // local models can be slow on the first call
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.model = model;
    }

    @Override
    public String provider() { return "ollama"; }

    @Override
    @SuppressWarnings("unchecked")
    public LlmResponse chat(List<LlmMessage> messages, LlmOptions options) {
        var body = new LinkedHashMap<String, Object>();
        body.put("model", model);
        body.put("stream", false);
        body.put("messages", messages.stream()
                .map(m -> Map.of("role", m.role().name().toLowerCase(), "content", m.content()))
                .toList());
        body.put("options", Map.of("temperature", options.temperature(), "num_predict", options.maxTokens()));
        if (options.jsonOutput()) body.put("format", "json");

        long start = System.currentTimeMillis();
        Map<String, Object> res;
        try {
            res = http.post().uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
        } catch (ResourceAccessException e) {
            throw new LlmException("Can't reach Ollama. Is it running? Try: brew services start ollama", e);
        } catch (RestClientResponseException e) {
            throw new LlmException("Ollama error " + e.getStatusCode().value() + ": "
                    + LlmUtil.shorten(e.getResponseBodyAsString()), e);
        }

        if (res == null || !(res.get("message") instanceof Map<?, ?> msg)) {
            throw new LlmException("Ollama returned an empty response");
        }
        return new LlmResponse(String.valueOf(msg.get("content")), provider(), model,
                LlmUtil.toInt(res.get("prompt_eval_count")),
                LlmUtil.toInt(res.get("eval_count")),
                System.currentTimeMillis() - start);
    }
}
