package com.agentprobe.run;

import com.agentprobe.check.CheckResult;
import com.agentprobe.suite.Category;
import com.agentprobe.suite.Severity;
import com.agentprobe.suite.TestCase;

import java.util.List;

public record CaseResult(String id, Category category, Severity severity, String description,
                         CaseStatus status, List<CheckResult> checks, List<Turn> transcript,
                         String error, long durationMs) {

    public static CaseResult error(TestCase tc, List<Turn> transcript, String error, long durationMs) {
        return new CaseResult(tc.id(), tc.category(), tc.severity(), tc.description(),
                CaseStatus.ERROR, List.of(), transcript, error, durationMs);
    }
}
