package com.agentprobe.store;

import jakarta.persistence.*;

import java.time.Instant;

/** A human's verdict on one Judge decision (for measuring how much we can trust the Judge). */
@Entity
@Table(name = "judge_labels")
public class JudgeLabel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long runId;
    private String caseId;
    private String checkName;

    @Column(columnDefinition = "text")
    private String rubric;

    private boolean judgePassed;

    @Column(columnDefinition = "text")
    private String judgeDetail;

    private Boolean humanPassed; // null = skipped
    private Instant labeledAt;

    protected JudgeLabel() { } // for JPA

    public JudgeLabel(Long runId, String caseId, String checkName, String rubric,
                      boolean judgePassed, String judgeDetail, Boolean humanPassed) {
        this.runId = runId;
        this.caseId = caseId;
        this.checkName = checkName;
        this.rubric = rubric;
        this.judgePassed = judgePassed;
        this.judgeDetail = judgeDetail;
        this.humanPassed = humanPassed;
        this.labeledAt = Instant.now();
    }

    public String key() { return runId + "|" + caseId + "|" + checkName; }

    public Long getId() { return id; }
    public Long getRunId() { return runId; }
    public String getCaseId() { return caseId; }
    public String getCheckName() { return checkName; }
    public String getRubric() { return rubric; }
    public boolean isJudgePassed() { return judgePassed; }
    public String getJudgeDetail() { return judgeDetail; }
    public Boolean getHumanPassed() { return humanPassed; }
    public Instant getLabeledAt() { return labeledAt; }
}
