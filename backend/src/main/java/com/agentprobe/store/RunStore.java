package com.agentprobe.store;

import com.agentprobe.report.HtmlReport;
import com.agentprobe.run.RunReport;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Saves each run so results survive restarts and can be compared over time. */
@Service
public class RunStore {

    private final RunRecordRepository repo;
    private final JsonMapper json = JsonMapper.builder().build();

    public RunStore(RunRecordRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public long save(RunReport r) {
        RunRecord record = repo.save(new RunRecord(r.suite(), r.target(), r.startedAt(), r.durationMs(),
                r.total(), r.passed(), r.failed(), r.errors(), r.passRate(), json.writeValueAsString(r)));
        record.setReportHtml(HtmlReport.render(record.getId(), r)); // needs the id, so it's rendered after saving
        return record.getId();
    }
}
