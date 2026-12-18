package in.aashritha.guardrails.output;

import in.aashritha.guardrails.GuardrailDecision;
import in.aashritha.guardrails.assistant.Answer;
import in.aashritha.guardrails.corpus.Passage;

import java.util.List;

/** Everything an output check may look at. */
public record OutputContext(
        String question,
        List<Passage> context,
        Answer answer,
        String currentAnswer,
        String systemPrompt,
        GuardrailDecision decision) {
}
