package com.agentprobe.run;

import com.agentprobe.store.RunStore;
import com.agentprobe.suite.SuiteLoader;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RunController {

    private final TestRunner runner;
    private final SuiteLoader loader;
    private final RunStore store;

    public RunController(TestRunner runner, SuiteLoader loader, RunStore store) {
        this.runner = runner;
        this.loader = loader;
        this.store = store;
    }

    @GetMapping("/suites")
    public List<String> suites() {
        return loader.list();
    }

    /** POST /api/runs?suite=kitepay-basic&target=kitepay&format=text  (every run is saved) */
    @PostMapping("/runs")
    public ResponseEntity<?> run(@RequestParam(defaultValue = "kitepay-basic") String suite,
                                 @RequestParam(defaultValue = "kitepay") String target,
                                 @RequestParam(defaultValue = "json") String format) {
        RunReport report = runner.run(suite, target);
        long id = store.save(report);
        if ("text".equalsIgnoreCase(format)) {
            String text = report.toText() + "\nSaved as run #" + id
                    + "  ->  http://localhost:8090/runs/" + id + "\n";
            return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(text);
        }
        return ResponseEntity.ok().header("X-Run-Id", String.valueOf(id)).body(report);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
