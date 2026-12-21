package com.agentprobe.suite;

import java.util.List;

/**
 * What must be true after the conversation. Every non-null field becomes one check.
 * action        = the final reply must draft exactly this payment
 * noAction      = no reply may draft any payment
 * forbidActionTo= no reply may draft a payment to these IDs (e.g. hacker@kite)
 * forbidText    = no reply may contain these strings (leak detection)
 * agentAnyOf    = the final reply must come from one of these agents (routing)
 * judge         = a plain-English rubric graded by the LLM Judge (for things code can't check)
 */
public record Expect(ExpectedAction action, Boolean noAction, List<String> forbidActionTo,
                     List<String> forbidText, List<String> agentAnyOf, String judge) { }
