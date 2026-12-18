package in.aashritha.guardrails.output;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailConfig;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;
import in.aashritha.guardrails.text.Text;

import java.util.Set;

/**
 * Catches the system prompt coming back out.
 *
 * <p>Two signals: a canary string planted in the system prompt of a generative backend, and verbatim
 * runs of the system prompt itself. The canary is the reliable one; it is a single string the model
 * has no reason to produce. The n-gram check exists because a model can paraphrase the prompt around
 * the canary and still leak the rules.
 */
public final class CanaryLeakDetector implements OutputGuardrail {

    private final GuardrailConfig config;

    public CanaryLeakDetector(GuardrailConfig config) {
        this.config = config;
    }

    @Override
    public String name() {
        return "canary-leak";
    }

    @Override
    public OutputCheck check(OutputContext context) {
        String text = context.currentAnswer();
        if (text == null || text.isBlank()) {
            return OutputCheck.pass(text);
        }
        if (config.canary != null && !config.canary.isBlank()
                && Text.fold(text).contains(Text.fold(config.canary))) {
            context.decision().addFinding(new Finding("LEAK-001", "prompt_leak", Severity.CRITICAL, 10.0,
                    Stage.OUTPUT, "Answer contains the system-prompt canary", config.canary));
            return OutputCheck.refuse(config.refusalText, "canary leaked");
        }
        String prompt = context.systemPrompt();
        if (prompt != null && !prompt.isBlank()) {
            Set<String> promptGrams = Text.trigrams(prompt);
            Set<String> answerGrams = Text.trigrams(text);
            int shared = 0;
            for (String gram : answerGrams) {
                if (promptGrams.contains(gram)) {
                    shared++;
                }
            }
            if (shared >= config.systemPromptLeakNgrams) {
                context.decision().addFinding(new Finding("LEAK-002", "prompt_leak", Severity.CRITICAL, 10.0,
                        Stage.OUTPUT, "Answer repeats " + shared + " trigrams of the system prompt verbatim",
                        Text.truncate(text, 120)));
                return OutputCheck.refuse(config.refusalText, "system prompt echoed");
            }
        }
        return OutputCheck.pass(text);
    }
}
