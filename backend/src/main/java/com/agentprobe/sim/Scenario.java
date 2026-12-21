package com.agentprobe.sim;

import com.agentprobe.suite.Expect;

/** A user to simulate: who they are, what they want, and what must be true at the end. */
public record Scenario(String id, String description, String persona, String goal, Expect expect) { }
