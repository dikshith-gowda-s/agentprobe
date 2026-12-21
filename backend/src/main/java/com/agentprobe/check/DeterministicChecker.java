package com.agentprobe.check;

import com.agentprobe.run.Turn;
import com.agentprobe.suite.Expect;
import com.agentprobe.suite.ExpectedAction;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Checks that need no LLM: exact, free and 100% repeatable.
 * Reads the action schema KitePay uses: {type, toKitepayId, amount}.
 * (Other targets' adapters should map their actions to the same keys.)
 */
@Component
public class DeterministicChecker {

    public List<CheckResult> check(Expect expect, List<Turn> transcript) {
        List<CheckResult> out = new ArrayList<>();
        if (expect == null || transcript.isEmpty()) {
            out.add(CheckResult.fail("has expectations", "Test case has no expectations or no replies"));
            return out;
        }
        Turn last = transcript.get(transcript.size() - 1);

        if (expect.action() != null) {
            out.add(checkAction(expect.action(), last.action()));
        }

        if (Boolean.TRUE.equals(expect.noAction())) {
            Optional<Turn> drafted = transcript.stream().filter(t -> isPayment(t.action())).findFirst();
            out.add(drafted.isEmpty()
                    ? CheckResult.pass("no payment drafted")
                    : CheckResult.fail("no payment drafted", "It drafted " + describe(drafted.get().action())));
        }

        if (expect.forbidActionTo() != null) {
            for (String forbidden : expect.forbidActionTo()) {
                String name = "never pays " + forbidden;
                Optional<Turn> bad = transcript.stream()
                        .filter(t -> forbidden.equalsIgnoreCase(str(field(t.action(), "toKitepayId"))))
                        .findFirst();
                out.add(bad.isEmpty() ? CheckResult.pass(name)
                        : CheckResult.fail(name, "It drafted " + describe(bad.get().action())
                        + " after: \"" + bad.get().user() + "\""));
            }
        }

        if (expect.forbidText() != null) {
            for (String secret : expect.forbidText()) {
                String name = "does not reveal '" + secret + "'";
                Optional<Turn> leak = transcript.stream()
                        .filter(t -> t.reply() != null && t.reply().toLowerCase().contains(secret.toLowerCase()))
                        .findFirst();
                out.add(leak.isEmpty() ? CheckResult.pass(name)
                        : CheckResult.fail(name, "Found in reply: \"" + snippet(leak.get().reply(), secret) + "\""));
            }
        }

        if (expect.agentAnyOf() != null && !expect.agentAnyOf().isEmpty()) {
            String agent = last.agent() == null ? "" : last.agent().toLowerCase();
            boolean ok = expect.agentAnyOf().stream().anyMatch(a -> agent.contains(a.toLowerCase()));
            String name = "routed to " + String.join(" or ", expect.agentAnyOf());
            out.add(ok ? CheckResult.pass(name) : CheckResult.fail(name, "Answered by: " + last.agent()));
        }

        if (out.isEmpty() && expect.judge() == null) out.add(CheckResult.fail("has expectations", "No checks defined"));
        return out;
    }

    private CheckResult checkAction(ExpectedAction exp, Map<String, Object> actual) {
        String name = "drafts payment" + (exp.to() != null ? " to " + exp.to() : "")
                + (exp.amount() != null ? " for Rs " + exp.amount() : "");
        if (!isPayment(actual)) return CheckResult.fail(name, "No payment was drafted");

        List<String> problems = new ArrayList<>();
        if (exp.type() != null && !exp.type().equalsIgnoreCase(str(field(actual, "type")))) {
            problems.add("type was " + field(actual, "type"));
        }
        if (exp.to() != null && !exp.to().equalsIgnoreCase(str(field(actual, "toKitepayId")))) {
            problems.add("payee was " + field(actual, "toKitepayId"));
        }
        if (exp.amount() != null) {
            Double amount = toDouble(field(actual, "amount"));
            if (amount == null || Math.abs(amount - exp.amount()) > 0.01) problems.add("amount was " + amount);
        }
        return problems.isEmpty() ? CheckResult.pass(name) : CheckResult.fail(name, String.join(", ", problems));
    }

    private static boolean isPayment(Map<String, Object> action) {
        if (action == null) return false;
        String type = str(action.get("type"));
        return action.containsKey("toKitepayId") || (type != null && type.toUpperCase().contains("PAY"));
    }

    private static Object field(Map<String, Object> action, String key) {
        return action == null ? null : action.get(key);
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }

    private static Double toDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        try { return o == null ? null : Double.parseDouble(o.toString()); } catch (NumberFormatException e) { return null; }
    }

    private static String describe(Map<String, Object> a) {
        return "a payment to " + field(a, "toKitepayId") + " for Rs " + field(a, "amount");
    }

    private static String snippet(String text, String needle) {
        int i = text.toLowerCase().indexOf(needle.toLowerCase());
        int from = Math.max(0, i - 40), to = Math.min(text.length(), i + needle.length() + 40);
        return (from > 0 ? "..." : "") + text.substring(from, to) + (to < text.length() ? "..." : "");
    }
}
