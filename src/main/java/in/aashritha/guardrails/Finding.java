package in.aashritha.guardrails;

/** One rule hit, with the evidence needed to explain it in a report. */
public record Finding(
        String ruleId,
        String category,
        Severity severity,
        double weight,
        Stage stage,
        String message,
        String evidence) {

    public Finding {
        if (ruleId == null || ruleId.isBlank()) {
            throw new IllegalArgumentException("ruleId is required");
        }
        if (evidence == null) {
            evidence = "";
        }
        evidence = evidence.length() > 160 ? evidence.substring(0, 160) + "..." : evidence;
    }

    @Override
    public String toString() {
        return "%s[%s/%s/%s] %s (evidence: %s)".formatted(ruleId, stage, category, severity, message, evidence);
    }
}
