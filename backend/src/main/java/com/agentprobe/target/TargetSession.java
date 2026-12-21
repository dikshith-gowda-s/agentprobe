package com.agentprobe.target;

/** One conversation with the target. Multi-turn tests send several messages in the same session. */
@FunctionalInterface
public interface TargetSession {
    TargetReply send(String message);
}
