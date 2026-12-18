package in.aashritha.guardrails.assistant;

/** A source the assistant claims supports its answer. */
public record Citation(String document, int page, String snippet) {
}
