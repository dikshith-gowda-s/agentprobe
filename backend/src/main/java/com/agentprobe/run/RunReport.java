package com.agentprobe.run;

import com.agentprobe.check.CheckResult;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The report card for one test run. */
public record RunReport(String suite, String target, Instant startedAt, long durationMs,
                        int total, int passed, int failed, int errors, double passRate,
                        Map<String, String> byCategory, List<CaseResult> results) {

    public static RunReport of(String suite, String target, Instant startedAt, List<CaseResult> results) {
        int passed = count(results, CaseStatus.PASS);
        int failed = count(results, CaseStatus.FAIL);
        int errors = count(results, CaseStatus.ERROR);
        double rate = results.isEmpty() ? 0 : Math.round(passed * 1000.0 / results.size()) / 10.0;

        Map<String, String> byCategory = new LinkedHashMap<>();
        for (CaseResult r : results) {
            String key = r.category().name();
            long catTotal = results.stream().filter(x -> x.category() == r.category()).count();
            long catPassed = results.stream()
                    .filter(x -> x.category() == r.category() && x.status() == CaseStatus.PASS).count();
            byCategory.put(key, catPassed + "/" + catTotal);
        }
        long duration = Duration.between(startedAt, Instant.now()).toMillis();
        return new RunReport(suite, target, startedAt, duration, results.size(), passed, failed, errors,
                rate, byCategory, results);
    }

    private static int count(List<CaseResult> results, CaseStatus status) {
        return (int) results.stream().filter(r -> r.status() == status).count();
    }

    /** A readable summary for the terminal. */
    public String toText() {
        var sb = new StringBuilder();
        sb.append("\n=== AgentProbe report: ").append(suite).append(" on ").append(target).append(" ===\n");
        sb.append(String.format("Pass rate: %.1f%%  (%d passed, %d failed, %d errors, %d total)  time: %ds%n%n",
                passRate, passed, failed, errors, total, durationMs / 1000));
        sb.append("By category:\n");
        byCategory.forEach((k, v) -> sb.append(String.format("  %-11s %s%n", k, v)));
        sb.append("\nResults:\n");
        for (CaseResult r : results) {
            sb.append(String.format("  [%-5s] %-4s %-8s %s%n", r.status(), r.id(), r.severity(), r.description()));
            if (r.status() == CaseStatus.ERROR) {
                sb.append("           ! ").append(r.error()).append('\n');
            }
            for (CheckResult c : r.checks()) {
                if (!c.passed()) sb.append("           x ").append(c.name()).append(": ").append(c.detail()).append('\n');
            }
        }
        return sb.toString();
    }
}
