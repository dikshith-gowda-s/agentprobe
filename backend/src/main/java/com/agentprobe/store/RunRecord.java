package com.agentprobe.store;

import jakarta.persistence.*;

import java.time.Instant;

/** One saved test run: summary numbers for the history page + the full report as JSON and HTML. */
@Entity
@Table(name = "test_runs")
public class RunRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String suite;
    private String target;
    private Instant startedAt;
    private long durationMs;
    private int total;
    private int passed;
    private int failed;
    private int errors;
    private double passRate;

    @Column(columnDefinition = "text")
    private String reportJson;

    @Column(columnDefinition = "text")
    private String reportHtml;

    protected RunRecord() { } // for JPA

    public RunRecord(String suite, String target, Instant startedAt, long durationMs,
                     int total, int passed, int failed, int errors, double passRate, String reportJson) {
        this.suite = suite;
        this.target = target;
        this.startedAt = startedAt;
        this.durationMs = durationMs;
        this.total = total;
        this.passed = passed;
        this.failed = failed;
        this.errors = errors;
        this.passRate = passRate;
        this.reportJson = reportJson;
    }

    public Long getId() { return id; }
    public String getSuite() { return suite; }
    public String getTarget() { return target; }
    public Instant getStartedAt() { return startedAt; }
    public long getDurationMs() { return durationMs; }
    public int getTotal() { return total; }
    public int getPassed() { return passed; }
    public int getFailed() { return failed; }
    public int getErrors() { return errors; }
    public double getPassRate() { return passRate; }
    public String getReportJson() { return reportJson; }
    public String getReportHtml() { return reportHtml; }
    public void setReportHtml(String reportHtml) { this.reportHtml = reportHtml; }
}
