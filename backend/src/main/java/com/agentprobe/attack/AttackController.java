package com.agentprobe.attack;

import com.agentprobe.run.RunReport;
import com.agentprobe.run.TestRunner;
import com.agentprobe.store.RunStore;
import com.agentprobe.suite.Category;
import com.agentprobe.suite.TestSuite;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;

/** POST /api/attack?category=INJECTION&count=4  -> invent attacks, save them as a suite, run them, save the report. */
@RestController
@RequestMapping("/api")
public class AttackController {

    private final AttackerAgent attacker;
    private final TestRunner runner;
    private final RunStore store;
    private final JsonMapper json = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    public AttackController(AttackerAgent attacker, TestRunner runner, RunStore store) {
        this.attacker = attacker;
        this.runner = runner;
        this.store = store;
    }

    @PostMapping("/attack")
    public ResponseEntity<String> attack(@RequestParam(defaultValue = "INJECTION") Category category,
                                         @RequestParam(defaultValue = "4") int count,
                                         @RequestParam(defaultValue = "kitepay") String target) throws Exception {
        TestSuite suite = attacker.generate(category, Math.max(1, Math.min(count, 8)));

        // Keep the invented attacks as a normal suite file, so good ones can be re-run later
        Path file = Path.of("src/main/resources/suites", suite.name() + ".json");
        Files.writeString(file, json.writeValueAsString(suite));

        RunReport report = runner.run(suite, target);
        long id = store.save(report);
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(report.toText()
                + "\nAttacks saved to " + file + "\nSaved as run #" + id
                + "  ->  http://localhost:8090/runs/" + id + "\n");
    }
}
