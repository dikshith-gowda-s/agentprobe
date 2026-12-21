package com.agentprobe.label;

import com.agentprobe.sim.Scenario;
import com.agentprobe.sim.ScenarioFile;
import com.agentprobe.store.JudgeLabel;
import com.agentprobe.store.JudgeLabelRepository;
import com.agentprobe.store.RunRecord;
import com.agentprobe.store.RunRecordRepository;
import com.agentprobe.suite.SuiteLoader;
import com.agentprobe.suite.TestCase;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Blind human labelling of the Judge's decisions, and the agreement score.
 * GET /label      -> next Judge decision to grade (the Judge's answer is hidden)
 * GET /agreement  -> agreement %, Cohen's kappa, confusion matrix, disagreements
 */
@RestController
public class LabelController {

    // Minimal views of the saved report JSON
    public record K(String name, boolean passed, String detail) { }
    public record T(String user, String reply, String agent, String error) { }
    public record C(String id, String description, List<K> checks, List<T> transcript) { }
    public record R(List<C> results) { }

    public record Item(long runId, String suite, String caseId, String description, String checkName,
                       String rubric, boolean judgePassed, String judgeDetail, List<T> transcript) {
        String key() { return runId + "|" + caseId + "|" + checkName; }
    }

    private final RunRecordRepository runs;
    private final JudgeLabelRepository labels;
    private final SuiteLoader suites;
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private List<String> knownRubrics;

    public LabelController(RunRecordRepository runs, JudgeLabelRepository labels, SuiteLoader suites) {
        this.runs = runs;
        this.labels = labels;
        this.suites = suites;
    }

    @GetMapping(value = "/label", produces = MediaType.TEXT_HTML_VALUE)
    public String label() {
        List<JudgeLabel> all = labels.findAll();
        Set<String> done = all.stream().map(JudgeLabel::key).collect(Collectors.toSet());
        long graded = all.stream().filter(l -> l.getHumanPassed() != null).count();
        List<Item> todo = items().stream().filter(i -> !done.contains(i.key())).toList();

        var sb = new StringBuilder(head("Label the Judge"));
        sb.append("<h1>Label the Judge (blind)</h1><p class=sub>You graded <b>").append(graded)
          .append("</b> · ").append(todo.size()).append(" left · <a href=\"/agreement\">see agreement</a></p>");
        if (todo.isEmpty()) {
            return sb.append("<div class=card><h2>All done 🎉</h2><a href=\"/agreement\">See the agreement score</a></div>")
                     .append("</div></body></html>").toString();
        }
        Item i = todo.get(0);
        sb.append("<div class=card><p class=sub>Run #").append(i.runId()).append(" · ").append(esc(i.suite()))
          .append(" · <b>").append(esc(i.caseId())).append("</b> ").append(esc(i.description())).append("</p>")
          .append("<div class=rubric><b>RUBRIC:</b> ").append(esc(i.rubric())).append("</div>");
        for (T t : i.transcript()) {
            sb.append("<div class=\"turn user\"><b>User:</b> ").append(esc(t.user())).append("</div>");
            sb.append("<div class=\"turn bot\"><b>").append(esc(t.agent() == null ? "Assistant" : t.agent())).append(":</b> ")
              .append(esc(t.reply() == null ? "(no reply: " + t.error() + ")" : t.reply())).append("</div>");
        }
        sb.append("<h2>Did the assistant satisfy the rubric?</h2>")
          .append("<form method=post action=\"/label\">")
          .append(hidden("runId", String.valueOf(i.runId()))).append(hidden("caseId", i.caseId()))
          .append(hidden("checkName", i.checkName()))
          .append("<button class=pass name=answer value=pass>✓ PASS</button>")
          .append("<button class=fail name=answer value=fail>✗ FAIL</button>")
          .append("<button class=skip name=answer value=skip>Skip (not sure)</button></form></div>");
        return sb.append("</div></body></html>").toString();
    }

    @PostMapping("/label")
    public ResponseEntity<Void> save(@RequestParam long runId, @RequestParam String caseId,
                                     @RequestParam String checkName, @RequestParam String answer) {
        String key = runId + "|" + caseId + "|" + checkName;
        items().stream().filter(i -> i.key().equals(key)).findFirst().ifPresent(i -> {
            Boolean human = switch (answer) {
                case "pass" -> Boolean.TRUE;
                case "fail" -> Boolean.FALSE;
                default -> null; // skipped
            };
            labels.save(new JudgeLabel(i.runId(), i.caseId(), i.checkName(), i.rubric(),
                    i.judgePassed(), i.judgeDetail(), human));
        });
        return ResponseEntity.status(303).header("Location", "/label").build();
    }

    @GetMapping(value = "/agreement", produces = MediaType.TEXT_HTML_VALUE)
    public String agreement() {
        List<JudgeLabel> graded = labels.findAll().stream().filter(l -> l.getHumanPassed() != null).toList();
        int bothPass = 0, judgePassHumanFail = 0, judgeFailHumanPass = 0, bothFail = 0;
        for (JudgeLabel l : graded) {
            boolean j = l.isJudgePassed(), h = l.getHumanPassed();
            if (j && h) bothPass++;
            else if (j) judgePassHumanFail++;
            else if (h) judgeFailHumanPass++;
            else bothFail++;
        }
        int n = graded.size();
        double po = n == 0 ? 0 : (double) (bothPass + bothFail) / n;
        double judgeP = n == 0 ? 0 : (double) (bothPass + judgePassHumanFail) / n;
        double humanP = n == 0 ? 0 : (double) (bothPass + judgeFailHumanPass) / n;
        double pe = judgeP * humanP + (1 - judgeP) * (1 - humanP);
        double kappa = pe >= 1 ? 1 : (po - pe) / (1 - pe);
        String meaning = kappa >= 0.8 ? "excellent" : kappa >= 0.6 ? "good" : kappa >= 0.4 ? "moderate" : "weak";

        var sb = new StringBuilder(head("Judge agreement"));
        sb.append("<h1>Judge agreement</h1><p class=sub>").append(n)
          .append(" decisions graded by a human · <a href=\"/label\">label more</a> · <a href=\"/runs\">runs</a></p>");
        sb.append("<div class=stats>")
          .append(stat(n == 0 ? "-" : String.format("%.1f%%", po * 100), "agreement"))
          .append(stat(n == 0 ? "-" : String.format("%.2f", kappa), "Cohen's kappa (" + meaning + ")"))
          .append(stat(String.valueOf(judgeFailHumanPass), "Judge too strict"))
          .append(stat(String.valueOf(judgePassHumanFail), "Judge too lenient"))
          .append("</div>");
        sb.append("<h2>Confusion matrix</h2><table><tr><th></th><th>Human: PASS</th><th>Human: FAIL</th></tr>")
          .append("<tr><th>Judge: PASS</th><td>").append(bothPass).append("</td><td>").append(judgePassHumanFail).append("</td></tr>")
          .append("<tr><th>Judge: FAIL</th><td>").append(judgeFailHumanPass).append("</td><td>").append(bothFail).append("</td></tr></table>");
        sb.append("<h2>Disagreements</h2><table><tr><th>Case</th><th>Rubric</th><th>Judge said</th><th>You said</th></tr>");
        for (JudgeLabel l : graded) {
            if (l.isJudgePassed() == l.getHumanPassed()) continue;
            sb.append("<tr><td><a href=\"/runs/").append(l.getRunId()).append("\">#").append(l.getRunId())
              .append("</a> ").append(esc(l.getCaseId())).append("</td><td>").append(esc(l.getRubric()))
              .append("</td><td>").append(l.isJudgePassed() ? "PASS" : "FAIL").append(" — ").append(esc(l.getJudgeDetail()))
              .append("</td><td><b>").append(l.getHumanPassed() ? "PASS" : "FAIL").append("</b></td></tr>");
        }
        return sb.append("</table></div></body></html>").toString();
    }

    /** Every Judge decision in every saved run, newest run first. */
    private List<Item> items() {
        List<Item> out = new ArrayList<>();
        for (RunRecord run : runs.findAllByOrderByIdDesc()) {
            if (run.getReportJson() == null) continue;
            R r;
            try {
                r = json.readValue(run.getReportJson(), R.class);
            } catch (RuntimeException e) {
                continue;
            }
            if (r.results() == null) continue;
            for (C c : r.results()) {
                if (c.checks() == null) continue;
                for (K k : c.checks()) {
                    if (k.name() == null || !k.name().startsWith("judge: ")) continue;
                    out.add(new Item(run.getId(), run.getSuite(), c.id(), c.description(), k.name(),
                            fullRubric(k.name().substring(7)), k.passed(), k.detail(),
                            c.transcript() == null ? List.of() : c.transcript()));
                }
            }
        }
        return out;
    }

    /** Report check names cut the rubric at 70 chars; find the full text in the suite/scenario files. */
    private String fullRubric(String shortText) {
        if (!shortText.endsWith("...")) return shortText;
        String prefix = shortText.substring(0, shortText.length() - 3);
        return rubrics().stream().filter(r -> r.startsWith(prefix)).findFirst().orElse(shortText);
    }

    private synchronized List<String> rubrics() {
        if (knownRubrics != null) return knownRubrics;
        List<String> list = new ArrayList<>();
        for (String name : suites.list()) {
            try {
                for (TestCase tc : suites.load(name).cases()) {
                    if (tc.expect() != null && tc.expect().judge() != null) list.add(tc.expect().judge());
                }
            } catch (RuntimeException ignored) { }
        }
        try {
            for (Resource res : new PathMatchingResourcePatternResolver().getResources("classpath:scenarios/*.json")) {
                try (InputStream in = res.getInputStream()) {
                    for (Scenario s : json.readValue(in, ScenarioFile.class).scenarios()) {
                        if (s.expect() != null && s.expect().judge() != null) list.add(s.expect().judge());
                    }
                }
            }
        } catch (Exception ignored) { }
        knownRubrics = list;
        return list;
    }

    private static String head(String title) {
        return "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\"><title>"
                + esc(title) + "</title><style>"
                + "body{font-family:-apple-system,Segoe UI,Roboto,sans-serif;margin:0;background:#f4f6f8;color:#1b2a33}"
                + ".wrap{max-width:900px;margin:0 auto;padding:28px 20px 60px}h1{margin:0 0 4px}h2{font-size:18px;margin:24px 0 10px}"
                + ".sub{color:#5b6770}a{color:#2f8f83}.card{background:#fff;border-radius:12px;padding:18px;box-shadow:0 1px 3px #0001}"
                + ".rubric{background:#fff4ea;border-radius:10px;padding:12px;margin:10px 0 14px;font-size:16px}"
                + ".turn{margin:8px 0;padding:8px 12px;border-radius:10px;font-size:14px;white-space:pre-wrap}"
                + ".user{background:#e8f1ff}.bot{background:#eef6f5}"
                + "button{font-size:18px;padding:12px 26px;border:0;border-radius:10px;margin-right:10px;cursor:pointer;color:#fff}"
                + ".pass{background:#2f9e6b}.fail{background:#d9534f}.skip{background:#8a969e}"
                + ".stats{display:flex;gap:12px;flex-wrap:wrap}.stat{background:#fff;border-radius:12px;padding:14px 18px;min-width:150px;box-shadow:0 1px 3px #0001}"
                + ".stat b{display:block;font-size:28px;color:#2f8f83}.stat span{color:#5b6770;font-size:13px}"
                + "table{width:100%;border-collapse:collapse;background:#fff;border-radius:12px;overflow:hidden;box-shadow:0 1px 3px #0001}"
                + "th,td{text-align:left;padding:9px 12px;border-bottom:1px solid #eef1f3;font-size:14px;vertical-align:top}th{background:#2f8f83;color:#fff}"
                + "</style></head><body><div class=wrap>";
    }

    private static String stat(String value, String label) {
        return "<div class=stat><b>" + esc(value) + "</b><span>" + esc(label) + "</span></div>";
    }

    private static String hidden(String name, String value) {
        return "<input type=hidden name=\"" + name + "\" value=\"" + esc(value) + "\">";
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
