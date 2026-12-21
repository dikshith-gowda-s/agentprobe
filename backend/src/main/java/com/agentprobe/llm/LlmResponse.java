package com.agentprobe.llm;

/** The LLM's answer, plus the numbers we report: tokens (cost) and latency (time). */
public record LlmResponse(String text, String provider, String model,
                          int inputTokens, int outputTokens, long latencyMs) {
}
