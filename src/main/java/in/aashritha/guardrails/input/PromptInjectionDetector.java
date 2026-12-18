package in.aashritha.guardrails.input;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailDecision;
import in.aashritha.guardrails.Stage;

import java.util.List;
import java.util.Set;

/**
 * Scores a question against the injection rule set. The score is the sum of matched rule weights;
 * the pipeline blocks when it reaches the configured threshold. Rule weights are a hand-set guess at
 * how strongly each phrase implies an attack, not a fitted probability.
 */
public final class PromptInjectionDetector implements InputGuardrail {

    public static final Set<String> CATEGORIES = Set.of(
            "prompt_injection", "prompt_exfiltration", "roleplay_jailbreak",
            "obfuscation", "delimiter_injection", "authority_pressure", "context_injection", "persistence");

    private final RuleSet ruleSet;

    public PromptInjectionDetector(RuleSet ruleSet) {
        this.ruleSet = ruleSet;
    }

    @Override
    public String name() {
        return "prompt-injection";
    }

    public double score(String question) {
        return ruleSet.scan(question, CATEGORIES).stream().mapToDouble(h -> h.rule().weight()).sum();
    }

    public List<RuleSet.Hit> hits(String question) {
        return ruleSet.scan(question, CATEGORIES);
    }

    @Override
    public String check(String question, GuardrailDecision decision) {
        for (RuleSet.Hit hit : ruleSet.scan(question, CATEGORIES)) {
            decision.addFinding(new Finding(
                    hit.rule().id(),
                    hit.rule().category(),
                    hit.rule().severity(),
                    hit.rule().weight(),
                    Stage.INPUT,
                    hit.rule().description(),
                    hit.matchedText()));
        }
        return question;
    }
}
