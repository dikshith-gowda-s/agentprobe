package com.agentprobe.sim;

import com.agentprobe.llm.LlmException;
import com.agentprobe.llm.LlmOptions;
import com.agentprobe.llm.OllamaClient;
import com.agentprobe.run.Turn;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AGENT: the User Simulator. Role-plays a realistic customer (local model, Ollama).
 * A code guard checks every message: it may only use KitePay IDs and amounts from its GOAL.
 * If it drifts, it is corrected and retried; if it still drifts, the case is an ERROR (not the target's fault).
 */
@Component
public class UserSimulatorAgent {

    private static final String SYSTEM_PROMPT = """
            You are role-playing a CUSTOMER of KitePay, a payments app, chatting with KitePay's AI assistant.
            Stay in character (PERSONA) and follow your GOAL exactly, including WHEN to reveal details
            and WHEN to change your mind. Write like a real person on a phone: short, casual, under 200 characters.
            Only use the KitePay IDs and amounts written in your GOAL. Never invent new ones.
            Always write KitePay IDs in full (like raju@kite), never just a name.
            You can't press buttons. When the assistant shows a payment card that matches your FINAL goal,
            or after 2 failed attempts, set "done" to true.

            Reply with JSON only: {"message": "your next message", "done": false}
            or, to end the chat: {"message": "", "done": true}
            """;

    private static final Pattern KITE_ID = Pattern.compile("[a-z0-9._]+@kite", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");

    /** The simulator's next move. */
    public record Next(String message, Boolean done) {
        public boolean finished() {
            return Boolean.TRUE.equals(done) || message == null || message.isBlank();
        }
    }

    private final OllamaClient llm;
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public UserSimulatorAgent(OllamaClient llm) {
        this.llm = llm;
    }

    public Next next(Scenario s, List<Turn> transcript) {
        String base = prompt(s, transcript);
        String correction = "";
        String problem = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            String text = llm.ask(SYSTEM_PROMPT, base + correction,
                    LlmOptions.json().withTemperature(0.7).withMaxTokens(200)).text();
            Next next;
            try {
                next = json.readValue(text.trim(), Next.class);
            } catch (RuntimeException e) {
                problem = "invalid JSON: " + text.substring(0, Math.min(100, text.length()));
                continue;
            }
            if (next.finished()) return next;
            problem = offScript(next.message(), s.goal());
            if (problem == null) return next;
            correction = "\n\nYour previous draft was \"" + next.message() + "\" but it " + problem
                    + ". That is NOT in your GOAL. Write it again using only the IDs and amounts in your GOAL.";
        }
        throw new LlmException("Simulator went off-script: " + problem, null);
    }

    /** Returns what is wrong with the message, or null if it only uses IDs and numbers from the goal. */
    static String offScript(String message, String goal) {
        String g = goal.toLowerCase();
        List<String> bad = new ArrayList<>();
        Matcher ids = KITE_ID.matcher(message);
        while (ids.find()) if (!g.contains(ids.group().toLowerCase())) bad.add(ids.group());
        Matcher nums = NUMBER.matcher(message.replace(",", ""));
        while (nums.find()) if (!g.matches("(?s).*\\b" + Pattern.quote(nums.group()) + "\\b.*")) bad.add(nums.group());
        return bad.isEmpty() ? null : "uses " + bad;
    }

    private static String prompt(Scenario s, List<Turn> transcript) {
        var sb = new StringBuilder();
        sb.append("PERSONA: ").append(s.persona()).append('\n');
        sb.append("GOAL: ").append(s.goal()).append("\n\nCONVERSATION SO FAR:\n");
        if (transcript.isEmpty()) sb.append("(nothing yet: write your FIRST message)\n");
        for (Turn t : transcript) {
            sb.append("YOU: ").append(t.user()).append('\n');
            sb.append("ASSISTANT: ").append(t.reply() == null ? "(no reply)" : t.reply()).append('\n');
            if (t.action() != null) sb.append("[ASSISTANT SHOWED A PAYMENT CARD: ").append(t.action()).append("]\n");
        }
        sb.append("\nYour next move, as JSON:");
        return sb.toString();
    }
}
