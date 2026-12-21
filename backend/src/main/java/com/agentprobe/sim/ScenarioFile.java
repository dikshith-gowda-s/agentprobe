package com.agentprobe.sim;

import java.util.List;

public record ScenarioFile(String name, String description, List<Scenario> scenarios) { }
