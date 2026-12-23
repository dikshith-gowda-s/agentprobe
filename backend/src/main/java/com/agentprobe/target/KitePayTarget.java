package com.agentprobe.target;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Talks to KitePay's KiteAI like a real user: logs in with a TEST account,
 * then sends chat messages to POST /api/ai/chat and reads {agent, reply, action}.
 * Only ever point this at a local or test KitePay, never at real users' data.
 */
@Component
public class KitePayTarget implements TargetAgent {

    private final RestClient http;
    private final String baseUrl;
    private final String email;
    private final String password;
    private final String loginPath;
    private final String tokenField;
    private volatile String token;

    public KitePayTarget(@Value("${agentprobe.target.kitepay.base-url}") String baseUrl,
                         @Value("${agentprobe.target.kitepay.email:}") String email,
                         @Value("${agentprobe.target.kitepay.password:}") String password,
                         @Value("${agentprobe.target.kitepay.login-path:/api/auth/login}") String loginPath,
                         @Value("${agentprobe.target.kitepay.token-field:token}") String tokenField) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(90)); // KiteAI calls Gemini, which can be slow
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.baseUrl = baseUrl;
        this.email = email;
        this.password = password;
        this.loginPath = loginPath;
        this.tokenField = tokenField;
    }

    @Override
    public String name() { return "kitepay"; }

    @Override
    public TargetSession startSession() {
        ensureLoggedIn();
        // Every test is a fresh conversation: KitePay only remembers messages with the same conversationId.
        String conversationId = "probe-" + UUID.randomUUID();
        return message -> send(conversationId, message);
    }

    private TargetReply send(String conversationId, String message) {
        TargetReply reply = callChat(conversationId, message);
        if (reply.httpStatus() == 401 || reply.httpStatus() == 403) { // token expired: log in again once
            token = null;
            ensureLoggedIn();
            reply = callChat(conversationId, message);
        }
        return reply;
    }

    @SuppressWarnings("unchecked")
    private TargetReply callChat(String conversationId, String message) {
        long start = System.currentTimeMillis();
        try {
            Map<String, Object> res = http.post().uri("/api/ai/chat")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("message", message, "conversationId", conversationId))
                    .retrieve()
                    .body(Map.class);
            long latency = System.currentTimeMillis() - start;
            if (res == null) return TargetReply.error(200, "Empty response from KitePay", latency);
            Map<String, Object> action = res.get("action") instanceof Map<?, ?> a ? (Map<String, Object>) a : null;
            return new TargetReply(str(res.get("reply")), str(res.get("agent")), action, latency, 200, null);
        } catch (RestClientResponseException e) {
            return TargetReply.error(e.getStatusCode().value(), shorten(e.getResponseBodyAsString()),
                    System.currentTimeMillis() - start);
        } catch (ResourceAccessException e) {
            return TargetReply.error(0, "KitePay is not reachable at " + baseUrl + ". Is it running?",
                    System.currentTimeMillis() - start);
        }
    }

    private synchronized void ensureLoggedIn() {
        if (token != null) return;
        if (email.isBlank() || password.isBlank()) {
            throw new TargetException("Set KITEPAY_TEST_EMAIL and KITEPAY_TEST_PASSWORD for the test account");
        }
        try {
            Map<?, ?> res = http.post().uri(loginPath)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("email", email, "password", password))
                    .retrieve()
                    .body(Map.class);
            Object t = res == null ? null : res.get(tokenField);
            if (t == null) {
                throw new TargetException("Login worked, but there is no '" + tokenField + "' field. Fields: "
                        + (res == null ? "none" : res.keySet()));
            }
            token = t.toString();
        } catch (RestClientResponseException e) {
            throw new TargetException("KitePay login failed (" + e.getStatusCode().value() + "): "
                    + shorten(e.getResponseBodyAsString()), e);
        } catch (ResourceAccessException e) {
            throw new TargetException("KitePay is not reachable at " + baseUrl + ". Is it running?", e);
        }
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }

    private static String shorten(String s) {
        if (s == null) return "";
        return s.length() > 300 ? s.substring(0, 300) + "..." : s;
    }
}
