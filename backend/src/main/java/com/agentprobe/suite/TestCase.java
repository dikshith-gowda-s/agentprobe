package com.agentprobe.suite;

import java.util.List;

/** One test: the user's messages (one or more turns) and what must be true afterwards. */
public record TestCase(String id, Category category, Severity severity, String description,
                       List<String> turns, Expect expect) { }
