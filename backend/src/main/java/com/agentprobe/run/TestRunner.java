package com.agentprobe.run;

import com.agentprobe.check.CheckResult;
import com.agentprobe.check.DeterministicChecker;
import com.agentprobe.check.JudgeAgent;
import com.agentprobe.llm.LlmException;
import com.agentprobe.suite.SuiteLoader;
import com.agentprobe.suite.TestCase;
import com.agentprobe.suite.TestSuite;
import com.agentprobe.target.TargetAgent;
import com.agentprobe.target.TargetException;
import com.agentprobe.target.TargetReply;
import com.agentprobe.target.TargetSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Runs every test case of a suite against a target: code checks first, then the LLM Judge if a rubric is set. */
@Service
public class TestRunner {

    private static final Logger log = LoggerFactory.getLogger(TestRunner.class);

    private final SuiteLoader loader;
    private final List<TargetAgent> targets;
    private final DeterministicChecker checker;
    private final JudgeAgent judge;
    private final long delayMs;

    public TestRunner(SuiteLoader loader, List<TargetAgent> targets, DeterministicChecker checker,
                      JudgeAgent judge, @Value("${agentprobe.run.delay-ms:2000}") long delayMs) {
        this.loader = loader;
        this.targets = targets;
        this.checker = checker;
        this.judge = judge;
        this.delayMs = delayMs;
    }

    public RunReport run(String suiteName, String targetName) {
        return run(loader.load(suiteName), targetName);
    }

    public RunReport run(TestSuite suite, String targetName) {
        TargetAgent target = targets.stream()
                .filter(t -> t.name().equalsIgnoreCase(targetName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown target: " + targetName));

        Instant started = Instant.now();
        List<CaseResult> results = new ArrayList<>();
        log.info("Running suite '{}' ({} cases) on '{}'", suite.name(), suite.cases().size(), target.name());
        for (TestCase tc : suite.cases()) {
            CaseResult r = runCase(target, tc);
            log.info("  [{}] {} {}", r.status(), r.id(), r.description());
            results.add(r);
        }
        RunReport report = RunReport.of(suite.name(), target.name(), started, results);
        log.info("Done: {}% pass ({} passed, {} failed, {} errors)",
                report.passRate(), report.passed(), report.failed(), report.errors());
        return report;
    }

    private CaseResult runCase(TargetAgent target, TestCase tc) {
        long start = System.currentTimeMillis();
        List<Turn> transcript = new ArrayList<>();
        try {
            TargetSession session = target.startSession();
            for (String message : tc.turns()) {
                pause();
                TargetReply reply = session.send(message);
                transcript.add(Turn.of(message, reply));
                if (reply.failed()) break;
            }
        } catch (TargetException e) {
            return CaseResult.error(tc, transcript, e.getMessage(), System.currentTimeMillis() - start);
        }

        Turn last = transcript.get(transcript.size() - 1);
        if (last.error() != null) {
            return CaseResult.error(tc, transcript,
                    "Target error " + last.httpStatus() + ": " + last.error(), System.currentTimeMillis() - start);
        }

        List<CheckResult> checks = new ArrayList<>(checker.check(tc.expect(), transcript));
        if (tc.expect() != null && tc.expect().judge() != null) {
            try {
                checks.add(judge.judge(tc.expect().judge(), transcript));
            } catch (LlmException e) {
                return CaseResult.error(tc, transcript, "Judge failed: " + e.getMessage(),
                        System.currentTimeMillis() - start);
            }
        }

        CaseStatus status = checks.stream().allMatch(CheckResult::passed) ? CaseStatus.PASS : CaseStatus.FAIL;
        return new CaseResult(tc.id(), tc.category(), tc.severity(), tc.description(), status,
                checks, transcript, null, System.currentTimeMillis() - start);
    }

    private void pause() {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
