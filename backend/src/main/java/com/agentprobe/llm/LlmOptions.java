package com.agentprobe.llm;

/** How the LLM should answer. jsonOutput = force a JSON reply (structured output). */
public record LlmOptions(double temperature, int maxTokens, boolean jsonOutput) {

    /** Creative answers, e.g. the Attacker or User Simulator. */
    public static LlmOptions defaults() { return new LlmOptions(0.7, 1024, false); }

    /** Strict JSON answers, e.g. the Judge. Low temperature = more consistent. */
    public static LlmOptions json() { return new LlmOptions(0.1, 1024, true); }

    public LlmOptions withTemperature(double t) { return new LlmOptions(t, maxTokens, jsonOutput); }
    public LlmOptions withMaxTokens(int n) { return new LlmOptions(temperature, n, jsonOutput); }
}
