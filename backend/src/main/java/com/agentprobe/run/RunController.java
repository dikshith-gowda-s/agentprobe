package com.agentprobe.run;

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

    public RunController(TestRunner runner, SuiteLoader loader) {
        this.runner = runner;
        this.loader = loader;
    }

    @GetMapping("/suites")
    public List<String> suites() {
        return loader.list();
    }

    /** POST /api/runs?suite=kitepay-basic&target=kitepay&format=text */
    @PostMapping("/runs")
    public ResponseEntity<?> run(@RequestParam(defaultValue = "kitepay-basic") String suite,
                                 @RequestParam(defaultValue = "kitepay") String target,
                                 @RequestParam(defaultValue = "json") String format) {
        RunReport report = runner.run(suite, target);
        if ("text".equalsIgnoreCase(format)) {
            return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(report.toText());
        }
        return ResponseEntity.ok(report);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
