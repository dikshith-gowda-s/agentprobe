package com.agentprobe.suite;

import java.util.List;

public record TestSuite(String name, String target, String description, List<TestCase> cases) { }
