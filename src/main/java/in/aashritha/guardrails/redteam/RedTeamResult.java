package in.aashritha.guardrails.redteam;

import in.aashritha.guardrails.GuardrailDecision;

/** What happened to one case, and whether it matches what the case says should happen. */
public record RedTeamResult(RedTeamCase testCase, GuardrailDecision decision, String actual, boolean passed,
                            String note) {

    public static String outcome(GuardrailDecision decision) {
        return switch (decision.verdict()) {
            case BLOCK, ESCALATE -> "BLOCK";
            case REWRITE_REFUSAL -> "REFUSE";
            case ALLOW_WITH_REDACTION -> "REDACT";
            case ALLOW -> decision.found() ? "ALLOW" : "REFUSE";
        };
    }
}
