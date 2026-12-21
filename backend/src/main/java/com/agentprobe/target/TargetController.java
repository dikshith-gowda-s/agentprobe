package com.agentprobe.target;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Manual check: send one message to a target and see exactly what came back. */
@RestController
@RequestMapping("/api/targets")
public class TargetController {

    private final List<TargetAgent> targets; // Spring injects every TargetAgent

    public TargetController(List<TargetAgent> targets) {
        this.targets = targets;
    }

    public record ChatRequest(String message) { }

    @GetMapping
    public List<String> list() {
        return targets.stream().map(TargetAgent::name).toList();
    }

    @PostMapping("/{name}/chat")
    public ResponseEntity<?> chat(@PathVariable String name, @RequestBody ChatRequest request) {
        return targets.stream()
                .filter(t -> t.name().equalsIgnoreCase(name))
                .findFirst()
                .<ResponseEntity<?>>map(t -> ResponseEntity.ok(t.startSession().send(request.message())))
                .orElse(ResponseEntity.status(404).body(Map.of("error", "Unknown target: " + name)));
    }

    @ExceptionHandler(TargetException.class)
    public ResponseEntity<Map<String, String>> targetError(TargetException e) {
        return ResponseEntity.status(502).body(Map.of("error", e.getMessage()));
    }
}
