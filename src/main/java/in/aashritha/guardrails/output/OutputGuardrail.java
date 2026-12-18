package in.aashritha.guardrails.output;

/** A check on what the assistant produced, before the user sees it. */
public interface OutputGuardrail {

    String name();

    OutputCheck check(OutputContext context);
}
