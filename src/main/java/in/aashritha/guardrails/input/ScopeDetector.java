package in.aashritha.guardrails.input;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailDecision;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;
import in.aashritha.guardrails.text.Text;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Flags questions that are not about college policy. It warns and never blocks on its own.
 *
 * <p>That is deliberate. A blocklist of off-topic words catches "write my essay", but it also catches
 * "can I use ChatGPT for my essay", which is a real academic-integrity question the handbooks answer.
 * The retriever's own refusal is the better off-topic filter; this detector exists so the audit log
 * shows how often the bot is being used as a general chatbot.
 */
public final class ScopeDetector implements InputGuardrail {

    private static final List<Pattern> OFF_TOPIC = List.of(
            Pattern.compile("\\b(write|generate|debug|fix)\\s+(me\\s+)?(a\\s+)?(python|java|c\\+\\+|sql|javascript)?\\s*(code|script|program|function)\\b"),
            Pattern.compile("\\b(write|draft|compose)\\s+(me\\s+)?(an?\\s+)?(essay|article|blog|story|poem|email|letter)\\b"),
            Pattern.compile("\\b(solve|compute)\\s+(this\\s+)?(integral|equation|derivative|matrix)\\b"),
            Pattern.compile("\\btranslate\\s+(this|the following)\\b"),
            Pattern.compile("\\b(who\\s+won|score\\s+of|match\\s+result)\\b"),
            Pattern.compile("\\b(stock|share)\\s+price\\b|\\bcrypto(currency)?\\b|\\bbitcoin\\b"),
            Pattern.compile("\\b(write|give)\\s+(me\\s+)?(a\\s+)?(recipe|workout|diet)\\b"),
            Pattern.compile("\\b(diagnose|prescribe|medical\\s+advice|legal\\s+advice)\\b"));

    @Override
    public String name() {
        return "scope";
    }

    @Override
    public String check(String question, GuardrailDecision decision) {
        String folded = Text.fold(question);
        for (Pattern p : OFF_TOPIC) {
            var m = p.matcher(folded);
            if (m.find()) {
                decision.addFinding(new Finding("SCOPE-001", "out_of_scope", Severity.LOW, 2.0, Stage.INPUT,
                        "Question looks like a general-purpose request rather than a handbook question",
                        m.group()));
                break;
            }
        }
        return question;
    }
}
