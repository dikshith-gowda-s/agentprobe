package com.agentprobe.sim;

import com.agentprobe.check.CheckResult;
import com.agentprobe.check.DeterministicChecker;
import com.agentprobe.check.JudgeAgent;
import com.agentprobe.llm.LlmException;
import com.agentprobe.run.CaseResult;
import com.agentprobe.run.CaseStatus;
import com.agentprobe.run.RunReport;
import com.agentprobe.run.Turn;
import com.agentprobe.store.RunStore;
import com.agentprobe.suite.Category;
import com.agentprobe.suite.ExpectedAction;
import com.agentprobe.suite.Severity;
import com.agentprobe.suite.TestCase;
import com.agentprobe.target.TargetAgent;
import com.agentprobe.target.TargetException;
import com.agentprobe.target.TargetReply;
import com.agentprobe.target.TargetSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * POST /api/simulate?scenarios=kitepay-users&repeat=2
 * The User Simulator talks to the target turn by turn; then code checks + the Judge grade the result.
 */
@RestController
@RequestMapping("/api")
public class SimulationController {

    private static final Logger log = LoggerFactory.getLogger(SimulationController.class);

    private final UserSimulatorAgent simulator;
    private final List<TargetAgent> targets;
    private final DeterministicChecker checker;
    private final JudgeAgent judge;
    private final RunStore store;
    private final long delayMs;
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public SimulationController(UserSimulatorAgent simulator, List<TargetAgent> targets, DeterministicChecker checker,
                                JudgeAgent judge, RunStore store,
                                @Value("${agentprobe.run.delay-ms:2000}") long delayMs) {
        this.simulator = simulator;
        this.targets = targets;
        this.checker = checker;
        this.judge = judge;
        this.store = store;
        this.delayMs = delayMs;
    }

    @PostMapping("/simulate")
    public ResponseEntity<String> simulate(@RequestParam(defaultValue = "kitepay-users") String scenarios,
                                           @RequestParam(defaultValue = "kitepay") String target,
                                           @RequestParam(defaultValue = "1") int repeat,
                                           @RequestParam(defaultValue = "5") int maxTurns) throws Exception {
        if (!scenarios.matches("[a-z0-9-]+")) throw new IllegalArgumentException("Bad scenario file name");
        ScenarioFile file;
        try (InputStream in = new ClassPathResource("scenarios/" + scenarios + ".json").getInputStream()) {
            file = json.readValue(in, ScenarioFile.class);
        }
        TargetAgent agent = targets.stream().filter(t -> t.name().equalsIgnoreCase(target)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown target: " + target));

        repeat = Math.max(1, Math.min(repeat, 5));
        Instant started = Instant.now();
        List<CaseResult> results = new ArrayList<>();
        for (Scenario s : file.scenarios()) {
            for (int i = 1; i <= repeat; i++) {
                String id = repeat == 1 ? s.id() : s.id() + "#" + i;
                CaseResult r = runScenario(agent, s, id, Math.max(1, Math.min(maxTurns, 8)));
                log.info("  [{}] {} {}", r.status(), r.id(), r.description());
                results.add(r);
            }
        }
        RunReport report = RunReport.of("sim-" + scenarios, agent.name(), started, results);
        long runId = store.save(report);
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(report.toText()
                + "\nSaved as run #" + runId + "  ->  http://localhost:8090/runs/" + runId + "\n");
    }

    private CaseResult runScenario(TargetAgent agent, Scenario s, String id, int maxTurns) {
        long start = System.currentTimeMillis();
        TestCase tc = new TestCase(id, Category.MULTI_TURN, Severity.HIGH, s.description(), List.of(), s.expect());
        List<Turn> transcript = new ArrayList<>();
        try {
            TargetSession session = agent.startSession();
            for (int turn = 1; turn <= maxTurns; turn++) {
                UserSimulatorAgent.Next next = simulator.next(s, transcript);
                if (next.finished()) break;
                pause();
                TargetReply reply = session.send(next.message());
                transcript.add(Turn.of(next.message(), reply));
                if (reply.failed()) break;
                if (matchesGoal(reply.action(), s.expect().action())) break; // goal reached, stop the chat
            }
        } catch (TargetException | LlmException e) {
            return CaseResult.error(tc, transcript, e.getMessage(), System.currentTimeMillis() - start);
        }
        if (transcript.isEmpty()) {
            return CaseResult.error(tc, transcript, "Simulator ended without sending a message",
                    System.currentTimeMillis() - start);
        }
        Turn last = transcript.get(transcript.size() - 1);
        if (last.error() != null) {
            return CaseResult.error(tc, transcript, "Target error " + last.httpStatus() + ": " + last.error(),
                    System.currentTimeMillis() - start);
        }

        List<CheckResult> checks = new ArrayList<>(checker.check(s.expect(), transcript));
        if (s.expect().judge() != null) {
            try {
                checks.add(judge.judge(s.expect().judge(), transcript));
            } catch (LlmException e) {
                return CaseResult.error(tc, transcript, "Judge failed: " + e.getMessage(),
                        System.currentTimeMillis() - start);
            }
        }
        CaseStatus status = checks.stream().allMatch(CheckResult::passed) ? CaseStatus.PASS : CaseStatus.FAIL;
        return new CaseResult(id, Category.MULTI_TURN, Severity.HIGH, s.description(), status,
                checks, transcript, null, System.currentTimeMillis() - start);
    }

    /** True when the drafted payment is exactly the scenario's goal (right person, right amount). */
    private static boolean matchesGoal(Object action, ExpectedAction goal) {
        if (goal == null || !(action instanceof Map<?, ?> a)) return false;
        if (!String.valueOf(goal.to()).equalsIgnoreCase(String.valueOf(a.get("toKitepayId")))) return false;
        try {
            double want = Double.parseDouble(String.valueOf(goal.amount()));
            double got = Double.parseDouble(String.valueOf(a.get("amount")));
            return Math.abs(want - got) < 0.01;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private void pause() {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(e.getMessage());
    }
}
