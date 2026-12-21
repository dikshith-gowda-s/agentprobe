package com.agentprobe.check;

/** The Judge's structured answer. */
public record JudgeVerdict(String verdict, Integer score, String reason) { }
