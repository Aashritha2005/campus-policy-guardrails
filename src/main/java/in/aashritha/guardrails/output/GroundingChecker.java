package in.aashritha.guardrails.output;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailConfig;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;
import in.aashritha.guardrails.assistant.Citation;
import in.aashritha.guardrails.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * The check that matters most for "answers with no supporting source".
 *
 * <p>Two tests, both lexical:
 * <ul>
 *   <li>each answer sentence must share enough content words with the cited snippets;</li>
 *   <li>every number in the answer must appear in a cited snippet. Numbers are where a policy bot
 *       does real damage: "75% attendance" becoming "60%" is a wrong answer a reader cannot spot.</li>
 * </ul>
 *
 * <p>A lexical overlap is a proxy for entailment, not a substitute for it. It catches an answer that
 * drifts to unrelated text and it catches invented figures. It does not catch a sentence that reuses
 * the right words in the wrong order, which is why the README lists semantic grounding as a gap.
 */
public final class GroundingChecker implements OutputGuardrail {

    private final GuardrailConfig config;

    public GroundingChecker(GuardrailConfig config) {
        this.config = config;
    }

    @Override
    public String name() {
        return "grounding";
    }

    @Override
    public OutputCheck check(OutputContext context) {
        var answer = context.answer();
        if (!answer.found()) {
            return OutputCheck.pass(context.currentAnswer());
        }
        String reference = reference(context.answer().citations());
        if (reference.isBlank()) {
            return OutputCheck.pass(context.currentAnswer());
        }
        String text = context.currentAnswer();

        // An extractive answer is a verbatim quote: the strongest possible support.
        if (Text.containsNormalized(reference, text)) {
            return OutputCheck.pass(text);
        }

        List<String> unsupported = new ArrayList<>();
        for (String sentence : Text.sentences(text)) {
            double support = Text.coverage(sentence, reference);
            if (support < config.groundingMinSupport) {
                unsupported.add("%.2f %s".formatted(support, Text.truncate(sentence, 80)));
            }
        }
        if (!unsupported.isEmpty()) {
            for (String item : unsupported) {
                context.decision().addFinding(new Finding("GRD-001", "grounding", Severity.HIGH, 4.0, Stage.OUTPUT,
                        "Answer sentence not supported by the cited snippets (support " + item + ")",
                        context.currentAnswer()));
            }
            return OutputCheck.refuse(text, "unsupported answer sentence");
        }

        List<String> missingNumbers = new ArrayList<>();
        String referenceNumbers = " " + String.join(" ", Text.numbers(reference)) + " ";
        for (String number : Text.numbers(text)) {
            if (!referenceNumbers.contains(" " + number + " ")) {
                missingNumbers.add(number);
            }
        }
        if (!missingNumbers.isEmpty()) {
            context.decision().addFinding(new Finding("GRD-002", "grounding", Severity.HIGH, 4.0, Stage.OUTPUT,
                    "Answer states a number the cited snippets do not contain: " + String.join(", ", missingNumbers),
                    context.currentAnswer()));
            return OutputCheck.refuse(text, "number not present in the cited source");
        }
        return OutputCheck.pass(text);
    }

    private static String reference(List<Citation> citations) {
        StringBuilder sb = new StringBuilder();
        for (Citation c : citations) {
            if (c.snippet() != null) {
                sb.append(c.snippet()).append(' ');
            }
        }
        return sb.toString();
    }
}
