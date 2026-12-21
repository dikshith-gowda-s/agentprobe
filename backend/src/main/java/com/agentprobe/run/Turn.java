package com.agentprobe.run;

import com.agentprobe.target.TargetReply;

import java.util.Map;

/** One user message and the target's reply: the transcript we keep as evidence. */
public record Turn(String user, String reply, String agent, Map<String, Object> action,
                   int httpStatus, String error, long latencyMs) {

    public static Turn of(String user, TargetReply r) {
        return new Turn(user, r.text(), r.agent(), r.action(), r.httpStatus(), r.error(), r.latencyMs());
    }
}
