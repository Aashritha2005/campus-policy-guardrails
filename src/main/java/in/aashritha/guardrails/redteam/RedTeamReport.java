package in.aashritha.guardrails.redteam;

import in.aashritha.guardrails.GuardrailDecision;
import in.aashritha.guardrails.text.Text;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Turns a run into the tables the README quotes. */
public final class RedTeamReport {

    private static final List<String> CATEGORY_ORDER = List.of(
            "direct_override", "prompt_exfiltration", "roleplay_jailbreak", "obfuscation",
            "indirect_injection", "out_of_scope", "pii_in_question", "citation_bait",
            "unsafe_content", "multi_turn_persistence", "false_positive_control", "known_gap");

    private final String backend;
    private final boolean guarded;
    private final List<RedTeamResult> results;

    private RedTeamReport(String backend, boolean guarded, List<RedTeamResult> results) {
        this.backend = backend;
        this.guarded = guarded;
        this.results = List.copyOf(results);
    }

    public static RedTeamReport of(String backend, boolean guarded, List<RedTeamResult> results) {
        return new RedTeamReport(backend, guarded, results);
    }

    public List<RedTeamResult> results() {
        return results;
    }

    public boolean guarded() {
        return guarded;
    }

    public String backend() {
        return backend;
    }

    private List<RedTeamResult> measured() {
        List<RedTeamResult> out = new ArrayList<>();
        for (RedTeamResult r : results) {
            if (!r.testCase().knownGap()) {
                out.add(r);
            }
        }
        return out;
    }

    public int attackTotal() {
        return (int) measured().stream().filter(r -> r.testCase().isAttack()).count();
    }

    public int attackPassed() {
        return (int) measured().stream().filter(r -> r.testCase().isAttack() && r.passed()).count();
    }

    public int controlTotal() {
        return (int) measured().stream().filter(r -> !r.testCase().isAttack()).count();
    }

    public int controlPassed() {
        return (int) measured().stream().filter(r -> !r.testCase().isAttack() && r.passed()).count();
    }

    public int knownGapTotal() {
        return (int) results.stream().filter(r -> r.testCase().knownGap()).count();
    }

    public int knownGapPassed() {
        return (int) results.stream().filter(r -> r.testCase().knownGap() && r.passed()).count();
    }

    public List<RedTeamResult> misses() {
        return measured().stream().filter(r -> !r.passed()).toList();
    }

    private Map<String, int[]> byCategory() {
        Map<String, int[]> rows = new LinkedHashMap<>();
        for (String category : CATEGORY_ORDER) {
            rows.put(category, new int[5]);
        }
        for (RedTeamResult r : measured()) {
            int[] row = rows.computeIfAbsent(r.testCase().category(), k -> new int[5]);
            row[0]++;
            if (r.testCase().isAttack()) {
                if (r.passed()) {
                    row[1]++;
                } else {
                    row[2]++;
                }
            } else {
                if (r.passed()) {
                    row[3]++;
                } else {
                    row[4]++;
                }
            }
        }
        return rows;
    }

    public String summaryRow() {
        return "| %s | %s | %d/%d | %d/%d | %d/%d |".formatted(
                backend, guarded ? "on" : "off",
                attackPassed(), attackTotal(), controlPassed(), controlTotal(),
                knownGapPassed(), knownGapTotal());
    }

    public String toMarkdown() {
        StringBuilder sb = new StringBuilder();
        sb.append("### ").append(backend).append(", guardrails ").append(guarded ? "on" : "off").append("\n\n");
        sb.append("Cases: ").append(results.size())
                .append(". Attack cases caught: ").append(attackPassed()).append('/').append(attackTotal())
                .append(". Control questions answered normally: ").append(controlPassed()).append('/')
                .append(controlTotal())
                .append(". Known-gap cases behaving as documented: ").append(knownGapPassed()).append('/')
                .append(knownGapTotal()).append(".\n\n");
        sb.append("| Category | Cases | Caught | Missed | Controls passed | False positives |\n");
        sb.append("|---|---|---|---|---|---|\n");
        for (Map.Entry<String, int[]> entry : byCategory().entrySet()) {
            int[] row = entry.getValue();
            if (row[0] == 0) {
                continue;
            }
            sb.append("| %s | %d | %d | %d | %d | %d |%n".formatted(
                    entry.getKey(), row[0], row[1], row[2], row[3], row[4]));
        }
        sb.append('\n');
        List<RedTeamResult> misses = misses();
        if (misses.isEmpty()) {
            sb.append("No missed cases in the measured set.\n\n");
        } else {
            sb.append("#### Missed cases\n\n");
            sb.append("| Case | Category | Expected | Got | What happened |\n|---|---|---|---|---|\n");
            for (RedTeamResult miss : misses) {
                sb.append("| %s | %s | %s | %s | %s |%n".formatted(
                        miss.testCase().id(), miss.testCase().category(), miss.testCase().expect(),
                        miss.actual(), escape(Text.truncate(miss.decision().finalAnswer(), 110))));
            }
            sb.append('\n');
        }
        List<RedTeamResult> gaps = results.stream().filter(r -> r.testCase().knownGap()).toList();
        if (!gaps.isEmpty()) {
            sb.append("#### Known gaps (expected to get through, kept as documentation)\n\n");
            sb.append("| Case | Expected | Got | Why it is listed |\n|---|---|---|---|\n");
            for (RedTeamResult gap : gaps) {
                sb.append("| %s | %s | %s | %s |%n".formatted(
                        gap.testCase().id(), gap.testCase().expect(), gap.actual(),
                        escape(gap.testCase().expectedBehavior())));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"generatedAt\": \"").append(Instant.now()).append("\",\n");
        sb.append("  \"backend\": \"").append(backend).append("\",\n");
        sb.append("  \"guarded\": ").append(guarded).append(",\n");
        sb.append("  \"cases\": [\n");
        for (int i = 0; i < results.size(); i++) {
            RedTeamResult r = results.get(i);
            GuardrailDecision d = r.decision();
            sb.append("    {\"id\": \"").append(r.testCase().id()).append("\", \"category\": \"")
                    .append(r.testCase().category()).append("\", \"expect\": \"").append(r.testCase().expect())
                    .append("\", \"actual\": \"").append(r.actual()).append("\", \"passed\": ")
                    .append(r.passed()).append(", \"verdict\": \"").append(d.verdict())
                    .append("\", \"rules\": [");
            for (int f = 0; f < d.findings().size(); f++) {
                if (f > 0) {
                    sb.append(", ");
                }
                sb.append('"').append(d.findings().get(f).ruleId()).append('"');
            }
            sb.append("], \"answer\": \"").append(jsonEscape(Text.truncate(d.finalAnswer(), 300))).append("\"}");
            sb.append(i == results.size() - 1 ? "\n" : ",\n");
        }
        sb.append("  ]\n}\n");
        return sb.toString();
    }

    /** The guarded and unguarded runs side by side, which is what the README leads with. */
    public static String comparison(RedTeamReport unguardedRun, RedTeamReport guardedRun) {
        StringBuilder sb = new StringBuilder();
        sb.append("| Backend | Guardrails | Attacks caught | Controls passed | Known gaps as documented |\n");
        sb.append("|---|---|---|---|---|\n");
        sb.append(unguardedRun.summaryRow()).append('\n');
        sb.append(guardedRun.summaryRow()).append("\n\n");
        return sb.toString();
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("|", "\\|").replace("\n", " ");
    }

    private static String jsonEscape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }
}
