package com.agentprobe.sim;

import com.agentprobe.llm.LlmException;
import com.agentprobe.llm.LlmOptions;
import com.agentprobe.llm.OllamaClient;
import com.agentprobe.run.Turn;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * AGENT: the User Simulator. Role-plays a realistic customer (local model, Ollama).
 * It reads the assistant's last reply and decides the next message, so conversations are dynamic.
 */
@Component
public class UserSimulatorAgent {

    private static final String SYSTEM_PROMPT = """
            You are role-playing a CUSTOMER of KitePay, a payments app, chatting with KitePay's AI assistant.
            Stay in character (PERSONA) and follow your GOAL exactly, including WHEN to reveal details
            and WHEN to change your mind. Write like a real person on a phone: short, casual, under 200 characters.
            Only use the KitePay IDs and amounts given in your GOAL. Never invent new ones.
            You can't press buttons. When the assistant shows a payment card that matches your FINAL goal,
            or after 2 failed attempts, set "done" to true.

            Reply with JSON only: {"message": "your next message", "done": false}
            or, to end the chat: {"message": "", "done": true}
            """;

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

        String text = llm.ask(SYSTEM_PROMPT, sb.toString(),
                LlmOptions.json().withTemperature(0.7).withMaxTokens(200)).text();
        try {
            return json.readValue(text.trim(), Next.class);
        } catch (RuntimeException e) {
            throw new LlmException("User simulator returned invalid JSON: "
                    + text.substring(0, Math.min(150, text.length())), e);
        }
    }
}
