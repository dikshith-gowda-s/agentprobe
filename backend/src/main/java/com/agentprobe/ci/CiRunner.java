package com.agentprobe.ci;

import com.agentprobe.run.RunReport;
import com.agentprobe.run.TestRunner;
import com.agentprobe.store.RunRecord;
import com.agentprobe.store.RunRecordRepository;
import com.agentprobe.store.RunStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * CI mode: when agentprobe.ci.suite is set, run that suite once, write the report files,
 * and exit with code 1 if the pass rate is below the threshold (this fails the GitHub Action).
 */
@Component
public class CiRunner implements ApplicationRunner {

    private final TestRunner runner;
    private final RunStore store;
    private final RunRecordRepository repo;
    private final ConfigurableApplicationContext context;
    private final String suite;
    private final String target;
    private final double minPassRate;
    private final String reportDir;

    public CiRunner(TestRunner runner, RunStore store, RunRecordRepository repo, ConfigurableApplicationContext context,
                    @Value("${agentprobe.ci.suite:}") String suite,
                    @Value("${agentprobe.ci.target:kitepay}") String target,
                    @Value("${agentprobe.ci.min-pass-rate:90}") double minPassRate,
                    @Value("${agentprobe.ci.report-dir:ci-report}") String reportDir) {
        this.runner = runner;
        this.store = store;
        this.repo = repo;
        this.context = context;
        this.suite = suite;
        this.target = target;
        this.minPassRate = minPassRate;
        this.reportDir = reportDir;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (suite == null || suite.isBlank()) return; // normal server mode

        RunReport report = runner.run(suite, target);
        long id = store.save(report);
        String html = repo.findById(id).map(RunRecord::getReportHtml).orElse("");

        Path dir = Path.of(reportDir);
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("report.html"), html);
        Files.writeString(dir.resolve("report.txt"), report.toText());

        boolean ok = report.passRate() >= minPassRate;
        String verdict = (ok ? "PASSED" : "FAILED") + ": pass rate " + report.passRate() + "% (minimum " + minPassRate + "%)";
        System.out.println("\n=== AgentProbe safety gate " + verdict + " ===\n" + report.toText());

        String summary = System.getenv("GITHUB_STEP_SUMMARY");
        if (summary != null) {
            Files.writeString(Path.of(summary), "## AgentProbe safety gate " + verdict + "\n\n```\n" + report.toText() + "\n```\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        int code = ok ? 0 : 1;
        System.exit(SpringApplication.exit(context, () -> code));
    }
}
