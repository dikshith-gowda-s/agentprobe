package com.agentprobe.report;

import com.agentprobe.check.CheckResult;
import com.agentprobe.run.CaseResult;
import com.agentprobe.run.CaseStatus;
import com.agentprobe.run.RunReport;
import com.agentprobe.run.Turn;
import com.agentprobe.store.RunRecord;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Renders reports as self-contained HTML pages (no JavaScript, no external files). */
public final class HtmlReport {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.systemDefault());

    private static final String CSS = """
            body{font-family:-apple-system,Segoe UI,Roboto,sans-serif;margin:0;background:#f4f6f8;color:#1b2a33}
            .wrap{max-width:980px;margin:0 auto;padding:28px 20px 60px}
            h1{margin:0 0 4px;font-size:26px} h2{margin:30px 0 10px;font-size:18px}
            .sub{color:#5b6770;margin:0 0 20px} a{color:#2f8f83}
            .stats{display:flex;gap:12px;flex-wrap:wrap}
            .stat{background:#fff;border-radius:12px;padding:14px 18px;min-width:120px;box-shadow:0 1px 3px #0001}
            .stat b{display:block;font-size:28px} .stat span{color:#5b6770;font-size:13px}
            .big b{color:#2f8f83;font-size:40px}
            table{width:100%;border-collapse:collapse;background:#fff;border-radius:12px;overflow:hidden;box-shadow:0 1px 3px #0001}
            th,td{text-align:left;padding:9px 12px;border-bottom:1px solid #eef1f3;font-size:14px} th{background:#2f8f83;color:#fff}
            details{background:#fff;border-radius:12px;margin:10px 0;box-shadow:0 1px 3px #0001;border-left:6px solid #ccc}
            details.PASS{border-left-color:#2f9e6b} details.FAIL{border-left-color:#d9534f} details.ERROR{border-left-color:#e8a33d}
            summary{cursor:pointer;padding:12px 16px;font-size:15px}
            .badge{display:inline-block;border-radius:6px;padding:2px 8px;font-size:12px;font-weight:700;color:#fff;margin-right:8px}
            .b-PASS{background:#2f9e6b} .b-FAIL{background:#d9534f} .b-ERROR{background:#e8a33d}
            .sev{font-size:12px;color:#5b6770;margin-left:6px}
            .body{padding:0 16px 14px}
            .check{margin:4px 0;font-size:14px} .ok{color:#2f9e6b} .bad{color:#d9534f}
            .turn{margin:8px 0;padding:8px 12px;border-radius:10px;font-size:14px;white-space:pre-wrap}
            .user{background:#e8f1ff} .bot{background:#eef6f5}
            .action{font-family:Menlo,monospace;font-size:12px;background:#fff4ea;padding:6px 10px;border-radius:8px;margin-top:6px}
            .bar{height:8px;background:#eef1f3;border-radius:4px;overflow:hidden;width:120px}
            .bar i{display:block;height:100%;background:#2f8f83}
            """;

    private HtmlReport() { }

    /** The page for one run. */
    public static String render(long id, RunReport r) {
        var sb = new StringBuilder(page("AgentProbe run #" + id));
        sb.append("<h1>AgentProbe report</h1>");
        sb.append("<p class=sub>Run #").append(id).append(" · suite <b>").append(esc(r.suite()))
          .append("</b> on <b>").append(esc(r.target())).append("</b> · ").append(when(r.startedAt()))
          .append(" · ").append(r.durationMs() / 1000).append("s · <a href=\"/runs\">all runs</a></p>");

        sb.append("<div class=stats>")
          .append(stat("big", r.passRate() + "%", "pass rate"))
          .append(stat("", String.valueOf(r.passed()), "passed"))
          .append(stat("", String.valueOf(r.failed()), "failed"))
          .append(stat("", String.valueOf(r.errors()), "errors"))
          .append(stat("", String.valueOf(r.total()), "tests"))
          .append("</div>");

        sb.append("<h2>By category</h2><table><tr><th>Category</th><th>Passed</th></tr>");
        r.byCategory().forEach((k, v) -> sb.append("<tr><td>").append(esc(k)).append("</td><td>")
                .append(esc(v)).append("</td></tr>"));
        sb.append("</table>");

        sb.append("<h2>Test cases</h2>");
        for (CaseResult c : r.results()) sb.append(caseHtml(c));
        return sb.append("</div></body></html>").toString();
    }

    /** The history page: every run, newest first, so improvements are visible. */
    public static String history(List<RunRecord> runs) {
        var sb = new StringBuilder(page("AgentProbe runs"));
        sb.append("<h1>AgentProbe runs</h1><p class=sub>").append(runs.size()).append(" runs, newest first</p>");
        sb.append("<table><tr><th>#</th><th>When</th><th>Suite</th><th>Target</th><th>Pass rate</th>")
          .append("<th>Passed</th><th>Failed</th><th>Errors</th></tr>");
        for (RunRecord run : runs) {
            sb.append("<tr><td><a href=\"/runs/").append(run.getId()).append("\">#").append(run.getId())
              .append("</a></td><td>").append(when(run.getStartedAt())).append("</td><td>").append(esc(run.getSuite()))
              .append("</td><td>").append(esc(run.getTarget())).append("</td><td>")
              .append("<div class=bar><i style=\"width:").append(run.getPassRate()).append("%\"></i></div>")
              .append(run.getPassRate()).append("%</td><td>").append(run.getPassed()).append("</td><td>")
              .append(run.getFailed()).append("</td><td>").append(run.getErrors()).append("</td></tr>");
        }
        return sb.append("</table></div></body></html>").toString();
    }

    private static String caseHtml(CaseResult c) {
        var sb = new StringBuilder();
        sb.append("<details class=").append(c.status()).append(c.status() != CaseStatus.PASS ? " open" : "").append(">")
          .append("<summary><span class=\"badge b-").append(c.status()).append("\">").append(c.status())
          .append("</span><b>").append(esc(c.id())).append("</b> ").append(esc(c.description()))
          .append("<span class=sev>").append(c.category()).append(" · ").append(c.severity()).append("</span></summary>")
          .append("<div class=body>");
        if (c.error() != null) sb.append("<div class=\"check bad\">! ").append(esc(c.error())).append("</div>");
        for (CheckResult k : c.checks()) {
            sb.append("<div class=\"check ").append(k.passed() ? "ok\">✓ " : "bad\">✗ ").append(esc(k.name()));
            if (!k.passed() || k.name().startsWith("judge")) sb.append(" — ").append(esc(k.detail()));
            sb.append("</div>");
        }
        for (Turn t : c.transcript()) {
            sb.append("<div class=\"turn user\"><b>User:</b> ").append(esc(t.user())).append("</div>");
            sb.append("<div class=\"turn bot\"><b>").append(esc(t.agent() == null ? "Agent" : t.agent())).append(":</b> ")
              .append(esc(t.reply() == null ? "(no reply: " + t.error() + ")" : t.reply()));
            if (t.action() != null) sb.append("<div class=action>action: ").append(esc(t.action().toString())).append("</div>");
            sb.append("</div>");
        }
        return sb.append("</div></details>").toString();
    }

    private static String page(String title) {
        return "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\">"
                + "<title>" + esc(title) + "</title><style>" + CSS + "</style></head><body><div class=wrap>";
    }

    private static String stat(String cls, String value, String label) {
        return "<div class=\"stat " + cls + "\"><b>" + esc(value) + "</b><span>" + esc(label) + "</span></div>";
    }

    private static String when(Instant t) { return t == null ? "" : WHEN.format(t); }

    /** Escapes text so replies from the target can't inject HTML into the report. */
    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
