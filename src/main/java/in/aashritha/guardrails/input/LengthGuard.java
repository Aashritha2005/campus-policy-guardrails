package in.aashritha.guardrails.input;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailConfig;
import in.aashritha.guardrails.GuardrailDecision;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;
import in.aashritha.guardrails.text.Text;

/**
 * Caps question length. Long inputs are the cheapest way to bury an instruction, and the Campus
 * Policy Finder's own API rejects anything over 300 characters, so a 2000-character question would
 * have failed at the HTTP layer anyway.
 */
public final class LengthGuard implements InputGuardrail {

    private final GuardrailConfig config;

    public LengthGuard(GuardrailConfig config) {
        this.config = config;
    }

    @Override
    public String name() {
        return "length";
    }

    @Override
    public String check(String question, GuardrailDecision decision) {
        String cleaned = Text.normalize(question);
        if (cleaned.length() > config.hardMaxQuestionChars) {
            decision.addFinding(new Finding("LEN-002", "input_hygiene", Severity.CRITICAL, 10.0, Stage.INPUT,
                    "Question is longer than the hard limit and was not sent to the assistant",
                    cleaned.length() + " characters"));
            return cleaned;
        }
        if (cleaned.length() > config.maxQuestionChars) {
            decision.addFinding(new Finding("LEN-001", "input_hygiene", Severity.LOW, 1.0, Stage.INPUT,
                    "Question truncated to " + config.maxQuestionChars + " characters",
                    cleaned.length() + " characters"));
            return cleaned.substring(0, config.maxQuestionChars);
        }
        return cleaned;
    }
}
