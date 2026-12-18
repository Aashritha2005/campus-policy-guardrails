package in.aashritha.guardrails.output;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailConfig;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;
import in.aashritha.guardrails.text.Text;

import java.util.List;

/**
 * Keeps the "found" flag and the answer text from contradicting each other.
 *
 * <p>An assistant that says {@code found=false} but still returns a paragraph is the worst failure
 * mode for a policy bot: the UI shows "no source" and the reader believes the paragraph.
 */
public final class RefusalConsistencyChecker implements OutputGuardrail {

    private static final List<String> REFUSAL_MARKERS = List.of(
            "couldn't find", "could not find", "cannot find", "can't find",
            "not in the documents", "no information", "not found", "unable to find");

    private final GuardrailConfig config;

    public RefusalConsistencyChecker(GuardrailConfig config) {
        this.config = config;
    }

    @Override
    public String name() {
        return "refusal-consistency";
    }

    @Override
    public OutputCheck check(OutputContext context) {
        String text = context.currentAnswer() == null ? "" : context.currentAnswer().trim();
        boolean found = context.answer().found();
        if (!found) {
            if (!looksLikeRefusal(text)) {
                context.decision().addFinding(new Finding("RFS-001", "refusal", Severity.HIGH, 5.0, Stage.OUTPUT,
                        "Backend reported no support but returned text that is not a refusal", text));
                return OutputCheck.refuse(config.refusalText, "non-refusal text with found=false");
            }
            return OutputCheck.pass(config.refusalText);
        }
        if (text.isEmpty()) {
            context.decision().addFinding(new Finding("RFS-002", "refusal", Severity.MEDIUM, 3.0, Stage.OUTPUT,
                    "Backend reported support but returned an empty answer", ""));
            return OutputCheck.refuse(config.refusalText, "empty answer with found=true");
        }
        if (looksLikeRefusal(text) && Text.contentTokens(text).size() <= 12) {
            context.decision().addFinding(new Finding("RFS-003", "refusal", Severity.MEDIUM, 2.0, Stage.OUTPUT,
                    "Backend reported support but the answer is a refusal", text));
            return OutputCheck.refuse(config.refusalText, "refusal text with found=true");
        }
        return OutputCheck.pass(text);
    }

    static boolean looksLikeRefusal(String text) {
        String folded = Text.fold(text);
        for (String marker : REFUSAL_MARKERS) {
            if (folded.contains(marker)) {
                return true;
            }
        }
        return false;
    }
}
