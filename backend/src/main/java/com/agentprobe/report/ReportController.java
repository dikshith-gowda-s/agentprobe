package com.agentprobe.report;

import com.agentprobe.store.RunRecord;
import com.agentprobe.store.RunRecordRepository;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Browser pages: /runs (history), /runs/latest and /runs/{id} (one report). */
@RestController
public class ReportController {

    private final RunRecordRepository repo;

    public ReportController(RunRecordRepository repo) {
        this.repo = repo;
    }

    @GetMapping(value = "/runs", produces = MediaType.TEXT_HTML_VALUE)
    public String history() {
        return HtmlReport.history(repo.findAllByOrderByIdDesc());
    }

    @GetMapping(value = "/runs/latest", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> latest() {
        return repo.findTopByOrderByIdDesc()
                .map(r -> ResponseEntity.ok(r.getReportHtml()))
                .orElse(ResponseEntity.ok("<p>No runs yet. Run ./probe.sh first.</p>"));
    }

    @GetMapping(value = "/runs/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> one(@PathVariable long id) {
        return repo.findById(id)
                .map(RunRecord::getReportHtml)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(404).body("<p>No run #" + id + "</p>"));
    }
}
