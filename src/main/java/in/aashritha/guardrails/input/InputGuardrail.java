package in.aashritha.guardrails.input;

import in.aashritha.guardrails.GuardrailDecision;

/**
 * A check on the incoming question. It may sanitise the text (return a different string) and it
 * records what it found on the decision.
 */
public interface InputGuardrail {

    String name();

    /** Returns the question to pass on to the next guardrail and eventually the assistant. */
    String check(String question, GuardrailDecision decision);
}
