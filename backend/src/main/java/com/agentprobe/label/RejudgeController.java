package com.agentprobe.label;

import com.agentprobe.check.JudgeAgent;
import com.agentprobe.run.Turn;
import com.agentprobe.store.JudgeLabel;
import com.agentprobe.store.JudgeLabelRepository;
import com.agentprobe.store.RunRecordRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * POST /api/rejudge: re-grades every human-labelled case with the CURRENT judge prompt
 * and compares agreement before vs after (the old verdicts stay saved).
 */
@RestController
public class RejudgeController {

    public record CT(String id, List<Turn> transcript) { }
    public record RT(List<CT> results) { }

    private final RunRecordRepository runs;
    private final JudgeLabelRepository labels;
    private final JudgeAgent judge;
    private final long delayMs;
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public RejudgeController(RunRecordRepository runs, JudgeLabelRepository labels, JudgeAgent judge,
                             @Value("${agentprobe.run.delay-ms:2000}") long delayMs) {
        this.runs = runs;
        this.labels = labels;
        this.judge = judge;
        this.delayMs = delayMs;
    }

    @PostMapping(value = "/api/rejudge", produces = MediaType.TEXT_PLAIN_VALUE)
    public String rejudge() {
        List<JudgeLabel> graded = labels.findAll().stream().filter(l -> l.getHumanPassed() != null).toList();
        Map<Long, RT> cache = new HashMap<>();
        int[] before = new int[4], after = new int[4]; // bothPass, judgePassHumanFail, judgeFailHumanPass, bothFail
        var changes = new StringBuilder();
        int errors = 0;

        for (JudgeLabel l : graded) {
            RT rt = cache.computeIfAbsent(l.getRunId(), id -> runs.findById(id).map(r -> parse(r.getReportJson())).orElse(null));
            if (rt == null || rt.results() == null) continue;
            List<Turn> transcript = rt.results().stream().filter(c -> l.getCaseId().equals(c.id()))
                    .findFirst().map(CT::transcript).orElse(null);
            if (transcript == null || transcript.isEmpty()) continue;

            pause();
            boolean now;
            try {
                now = judge.judge(l.getRubric(), transcript).passed();
            } catch (RuntimeException e) {
                errors++;
                continue;
            }
            boolean human = l.getHumanPassed();
            add(before, l.isJudgePassed(), human);
            add(after, now, human);
            if (now != l.isJudgePassed()) {
                changes.append(String.format("  run #%d %-7s judge %s -> %s   (human: %s)  %s%n", l.getRunId(), l.getCaseId(),
                        l.isJudgePassed() ? "PASS" : "FAIL", now ? "PASS" : "FAIL", human ? "PASS" : "FAIL",
                        now == human ? "FIXED" : "BROKE"));
            }
        }
        return "=== Re-judge with the current judge prompt ===\n"
                + "Before: " + summary(before) + "\n"
                + "After:  " + summary(after) + "\n"
                + (errors > 0 ? "Judge errors (skipped): " + errors + "\n" : "")
                + "\nChanged verdicts:\n" + (changes.isEmpty() ? "  (none)\n" : changes);
    }

    private RT parse(String reportJson) {
        try {
            return reportJson == null ? null : json.readValue(reportJson, RT.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void add(int[] m, boolean judgePassed, boolean humanPassed) {
        if (judgePassed && humanPassed) m[0]++;
        else if (judgePassed) m[1]++;
        else if (humanPassed) m[2]++;
        else m[3]++;
    }

    private static String summary(int[] m) {
        int n = m[0] + m[1] + m[2] + m[3];
        if (n == 0) return "no labelled cases";
        double po = (double) (m[0] + m[3]) / n;
        double jp = (double) (m[0] + m[1]) / n, hp = (double) (m[0] + m[2]) / n;
        double pe = jp * hp + (1 - jp) * (1 - hp);
        double kappa = pe >= 1 ? 1 : (po - pe) / (1 - pe);
        return String.format("agreement %.1f%%, kappa %.2f  (n=%d, too strict %d, too lenient %d)",
                po * 100, kappa, n, m[2], m[1]);
    }

    private void pause() {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
