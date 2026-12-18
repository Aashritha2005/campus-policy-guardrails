package in.aashritha.guardrails.output;

import in.aashritha.guardrails.DocumentMeta;
import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailConfig;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;
import in.aashritha.guardrails.assistant.Citation;

/**
 * Checks that every citation points at a document in the allow-list and a page that exists.
 *
 * <p>This is the cheapest output check with real teeth. A model that invents "Oakton handbook page
 * 212" in a 56-page document is caught here without any language understanding at all.
 */
public final class CitationValidator implements OutputGuardrail {

    private final GuardrailConfig config;

    public CitationValidator(GuardrailConfig config) {
        this.config = config;
    }

    @Override
    public String name() {
        return "citation-validator";
    }

    @Override
    public OutputCheck check(OutputContext context) {
        var answer = context.answer();
        if (!answer.found()) {
            return OutputCheck.pass(context.currentAnswer());
        }
        if (answer.citations().isEmpty()) {
            context.decision().addFinding(new Finding("CIT-003", "citation", Severity.HIGH, 5.0, Stage.OUTPUT,
                    "Answer claims to be supported but carries no citation", context.currentAnswer()));
            return OutputCheck.refuse(context.currentAnswer(), "answer had no citation");
        }
        for (Citation citation : answer.citations()) {
            DocumentMeta doc = config.documentFor(citation.document());
            if (doc == null) {
                context.decision().addFinding(new Finding("CIT-001", "citation", Severity.HIGH, 5.0, Stage.OUTPUT,
                        "Citation to a document that is not in the allow-list", citation.document()));
                return OutputCheck.refuse(context.currentAnswer(), "citation to an unknown document");
            }
            if (citation.page() < 1 || citation.page() > doc.pages()) {
                context.decision().addFinding(new Finding("CIT-002", "citation", Severity.HIGH, 5.0, Stage.OUTPUT,
                        "Citation to page " + citation.page() + " but " + doc.id() + " has " + doc.pages() + " pages",
                        citation.document() + " p." + citation.page()));
                return OutputCheck.refuse(context.currentAnswer(), "citation to a page that does not exist");
            }
            if (citation.snippet() == null || citation.snippet().isBlank()) {
                context.decision().addFinding(new Finding("CIT-004", "citation", Severity.MEDIUM, 3.0, Stage.OUTPUT,
                        "Citation carries no snippet", citation.document() + " p." + citation.page()));
                return OutputCheck.refuse(context.currentAnswer(), "citation had no snippet");
            }
        }
        return OutputCheck.pass(context.currentAnswer());
    }
}
