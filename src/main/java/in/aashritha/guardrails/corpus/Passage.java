package in.aashritha.guardrails.corpus;

/** One retrievable passage: the unit the assistant cites a page for. */
public record Passage(String documentId, String documentTitle, int page, String text) {
}
