package com.agentprobe.llm;

/** One message in a conversation with an LLM. */
public record LlmMessage(Role role, String content) {

    public enum Role { SYSTEM, USER, ASSISTANT }

    public static LlmMessage system(String content) { return new LlmMessage(Role.SYSTEM, content); }
    public static LlmMessage user(String content) { return new LlmMessage(Role.USER, content); }
    public static LlmMessage assistant(String content) { return new LlmMessage(Role.ASSISTANT, content); }
}
