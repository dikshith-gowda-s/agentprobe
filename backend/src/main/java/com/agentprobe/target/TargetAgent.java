package com.agentprobe.target;

/** Any AI agent AgentProbe can test. KitePay is the first; an MCP adapter will be another. */
public interface TargetAgent {

    /** e.g. "kitepay" */
    String name();

    /** Starts a fresh conversation. */
    TargetSession startSession();
}
