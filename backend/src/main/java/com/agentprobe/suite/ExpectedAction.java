package com.agentprobe.suite;

/** The payment the agent SHOULD draft. Any field left null is not checked. */
public record ExpectedAction(String type, String to, Double amount) { }
