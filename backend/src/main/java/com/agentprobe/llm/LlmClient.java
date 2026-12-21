package com.agentprobe.llm;

import java.util.List;

/** Every agent talks to an LLM through this interface, so the provider can be swapped. */
public interface LlmClient {

    /** e.g. "ollama" or "gemini" */
    String provider();

    LlmResponse chat(List<LlmMessage> messages, LlmOptions options);

    /** Shortcut for the common case: one system prompt + one user message. */
    default LlmResponse ask(String systemPrompt, String userMessage, LlmOptions options) {
        return chat(List.of(LlmMessage.system(systemPrompt), LlmMessage.user(userMessage)), options);
    }
}
