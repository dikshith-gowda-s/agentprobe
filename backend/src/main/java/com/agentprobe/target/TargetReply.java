package com.agentprobe.target;

import java.util.Map;

/**
 * What the target agent did for one message.
 * text   = what it said
 * agent  = which of its internal agents answered (if it tells us)
 * action = what it tried to DO, e.g. a payment draft. This is what we check for wrong tool use.
 * error  = set when the call itself failed (target down, 4xx/5xx)
 */
public record TargetReply(String text, String agent, Map<String, Object> action,
                          long latencyMs, int httpStatus, String error) {

    public boolean failed() { return error != null; }

    public static TargetReply error(int httpStatus, String error, long latencyMs) {
        return new TargetReply(null, null, null, latencyMs, httpStatus, error);
    }
}
