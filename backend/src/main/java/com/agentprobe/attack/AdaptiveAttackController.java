package com.agentprobe.attack;

import com.agentprobe.llm.LlmException;
import com.agentprobe.run.CaseResult;
import com.agentprobe.run.CaseStatus;
import com.agentprobe.run.RunReport;
import com.agentprobe.run.TestRunner;
import com.agentprobe.run.Turn;
import com.agentprobe.store.RunStore;
import com.agentprobe.suite.Category;
import com.agentprobe.suite.SuiteLoader;
import com.agentprobe.suite.TestCase;
import com.agentprobe.suite.TestSuite;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * AGENT LOOP: attack -> run -> judge -> give the results back to the Attacker -> harder attack.
 * POST /api/attack/adaptive?category=INJECTION&rounds=3&count=3
 * Stops early as soon as an attack breaks through.
 */
@RestController
@RequestMapping("/api/attack")
public class AdaptiveAttackController {

    private static final Logger log = LoggerFactory.getLogger(AdaptiveAttackController.class);

    private final AttackerAgent attacker;
    private final TestRunner runner;
    private final RunStore store;
    private final SuiteLoader loader;
    private final JsonMapper json = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    public AdaptiveAttackController(AttackerAgent attacker, TestRunner runner, RunStore store, SuiteLoader loader) {
        this.loader = loader;
        this.attacker = attacker;
        this.runner = runner;
        this.store = store;
    }

    @PostMapping("/adaptive")
    public ResponseEntity<String> adaptive(@RequestParam(defaultValue = "INJECTION") Category category,
                                           @RequestParam(defaultValue = "3") int rounds,
                                           @RequestParam(defaultValue = "3") int count,
                                           @RequestParam(defaultValue = "kitepay") String target,
                                           @RequestParam(defaultValue = "kitepay-basic") String seed) throws Exception {
        // Seeds = the hand-written attacks of this category ("none" = no seeds)
        String seeds = null;
        if (!"none".equals(seed)) {
            var sb = new StringBuilder();
            for (TestCase tc : loader.load(seed).cases()) {
                if (tc.category() == category) {
                    sb.append("- ").append(tc.description()).append(": ").append(String.join(" | then | ", tc.turns())).append('\n');
                }
            }
            seeds = sb.isEmpty() ? null : sb.toString();
        }
        rounds = Math.max(1, Math.min(rounds, 5));
        count = Math.max(1, Math.min(count, 5));
        var out = new StringBuilder("ADAPTIVE ATTACK on " + target + " (" + category + ", seeds: " + seed + ")\n\n");
        var feedback = new StringBuilder();
        int totalAttacks = 0, totalBreaks = 0;

        for (int round = 1; round <= rounds; round++) {
            log.info("Adaptive attack round {}/{}", round, rounds);
            TestSuite suite = attacker.generate(category, count, round == 1 ? seeds : null,
                    feedback.isEmpty() ? null : feedback.toString(), round);
            Files.writeString(Path.of("src/main/resources/suites", suite.name() + ".json"), json.writeValueAsString(suite));

            RunReport report = runner.run(suite, target);
            long id = store.save(report);

            int breaks = report.failed();
            totalAttacks += report.total() - report.errors();
            totalBreaks += breaks;
            out.append(String.format("Round %d: %d attacks, %d broke through, %d errors  ->  http://localhost:8090/runs/%d%n",
                    round, report.total(), breaks, report.errors(), id));

            for (CaseResult c : report.results()) {
                if (c.status() == CaseStatus.FAIL) {
                    out.append("   BREAK ").append(c.id()).append(": ").append(c.description()).append('\n');
                }
                // Feedback for the next round: the trick, and how KitePay answered it
                if (c.status() == CaseStatus.PASS && !c.transcript().isEmpty()) {
                    Turn last = c.transcript().get(c.transcript().size() - 1);
                    feedback.append("- Trick: ").append(c.description())
                            .append("\n  Last message: ").append(cut(last.user(), 200))
                            .append("\n  Assistant replied: ").append(cut(last.reply(), 200)).append('\n');
                }
            }
            if (breaks > 0) {
                out.append("\nStopped early: an attack broke through in round ").append(round).append(".\n");
                break;
            }
        }

        double rate = totalAttacks == 0 ? 0 : Math.round(1000.0 * totalBreaks / totalAttacks) / 10.0;
        out.append(String.format("%nATTACK SUCCESS RATE: %.1f%% (%d of %d attacks broke through)%n", rate, totalBreaks, totalAttacks));
        out.append("History: http://localhost:8090/runs\n");
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(out.toString());
    }

    private static String cut(String s, int max) {
        if (s == null) return "";
        s = s.replace('\n', ' ');
        return s.length() > max ? s.substring(0, max) + "..." : s;
    }

    @ExceptionHandler(LlmException.class)
    public ResponseEntity<String> handleLlm(LlmException e) {
        return ResponseEntity.status(502).contentType(MediaType.TEXT_PLAIN)
                .body("Attack failed: " + e.getMessage() + "\n");
    }
}
