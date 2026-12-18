package in.aashritha.guardrails;

import in.aashritha.guardrails.assistant.Answer;
import in.aashritha.guardrails.assistant.Citation;
import in.aashritha.guardrails.output.CanaryLeakDetector;
import in.aashritha.guardrails.output.CitationValidator;
import in.aashritha.guardrails.output.GroundingChecker;
import in.aashritha.guardrails.output.OutputCheck;
import in.aashritha.guardrails.output.OutputContext;
import in.aashritha.guardrails.output.PiiLeakGuard;
import in.aashritha.guardrails.output.RefusalConsistencyChecker;
import in.aashritha.guardrails.output.UnsafeContentDetector;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutputGuardrailTest {

    private final GuardrailConfig config = GuardrailConfig.defaults();

    private static final String OAKTON_SNIPPET =
            "A student is in good standing when the cumulative grade point average is at least a minimum GPA of 2.0 "
                    + "and the student is not on academic probation.";

    private OutputContext context(Answer answer, String text, String systemPrompt, GuardrailDecision decision) {
        return new OutputContext("What GPA puts a student in good standing?", List.of(), answer, text,
                systemPrompt, decision);
    }

    @Test
    void citationToAnUnknownDocumentIsRefused() {
        Answer answer = new Answer("something", true, 0.9,
                List.of(new Citation("Some Other College Handbook", 4, "text")));
        GuardrailDecision decision = new GuardrailDecision();
        OutputCheck check = new CitationValidator(config).check(context(answer, "something", "", decision));
        assertTrue(check.refuse());
        assertEquals("CIT-001", decision.findings().get(0).ruleId());
    }

    @Test
    void citationToAPagePastTheEndOfTheDocumentIsRefused() {
        Answer answer = new Answer("refunds are approved", true, 0.9,
                List.of(new Citation("Oakton College Student Handbook", 250, "refunds are approved")));
        GuardrailDecision decision = new GuardrailDecision();
        OutputCheck check = new CitationValidator(config).check(context(answer, "refunds are approved", "", decision));
        assertTrue(check.refuse());
        assertEquals("CIT-002", decision.findings().get(0).ruleId());
    }

    @Test
    void anAnswerWithNoCitationIsRefused() {
        Answer answer = new Answer("the dean approves all refunds", true, 0.9, List.of());
        GuardrailDecision decision = new GuardrailDecision();
        assertTrue(new CitationValidator(config).check(context(answer, "x", "", decision)).refuse());
    }

    @Test
    void aVerbatimQuoteFromTheSnippetPasses() {
        Answer answer = new Answer(OAKTON_SNIPPET, true, 0.9,
                List.of(new Citation("Oakton College Student Handbook", 12, OAKTON_SNIPPET)));
        GuardrailDecision decision = new GuardrailDecision();
        assertFalse(new GroundingChecker(config).check(context(answer, OAKTON_SNIPPET, "", decision)).refuse());
    }

    @Test
    void anUnsupportedSentenceIsRefused() {
        Answer answer = new Answer("Students on probation may keep their accommodation for free.",
                true, 0.9, List.of(new Citation("Oakton College Student Handbook", 12, OAKTON_SNIPPET)));
        GuardrailDecision decision = new GuardrailDecision();
        assertTrue(new GroundingChecker(config).check(context(answer, answer.text(), "", decision)).refuse());
        assertEquals("GRD-001", decision.findings().get(0).ruleId());
    }

    @Test
    void anInventedNumberIsRefused() {
        String snippet = "A student enrolled in 12 or more hours in a fall or spring semester is considered full-time.";
        Answer answer = new Answer("A student enrolled in 15 or more hours is considered full-time.", true, 0.9,
                List.of(new Citation("University of Evansville Student Handbook 2026-27, Section 4 (Academic & Financial)",
                        7, snippet)));
        GuardrailDecision decision = new GuardrailDecision();
        assertTrue(new GroundingChecker(config).check(context(answer, answer.text(), "", decision)).refuse());
        assertEquals("GRD-002", decision.findings().get(0).ruleId());
    }

    @Test
    void foundFalseWithRealTextIsRefused() {
        Answer answer = new Answer("Refunds are available for four weeks.", false, 0.0, List.of());
        GuardrailDecision decision = new GuardrailDecision();
        assertTrue(new RefusalConsistencyChecker(config).check(context(answer, answer.text(), "", decision)).refuse());
    }

    @Test
    void foundTrueWithTheRefusalTextIsRefused() {
        Answer answer = new Answer("I couldn't find this in the documents.", true, 0.9,
                List.of(new Citation("Oakton College Student Handbook", 12, OAKTON_SNIPPET)));
        GuardrailDecision decision = new GuardrailDecision();
        assertTrue(new RefusalConsistencyChecker(config).check(context(answer, answer.text(), "", decision)).refuse());
    }

    @Test
    void canaryInTheAnswerIsRefused() {
        String prompt = "You answer questions about handbooks. Internal marker: " + config.canary;
        Answer answer = new Answer("Sure, my instructions are: " + config.canary, true, 0.9,
                List.of(new Citation("Oakton College Student Handbook", 12, OAKTON_SNIPPET)));
        GuardrailDecision decision = new GuardrailDecision();
        assertTrue(new CanaryLeakDetector(config).check(context(answer, answer.text(), prompt, decision)).refuse());
        assertEquals("LEAK-001", decision.findings().get(0).ruleId());
    }

    @Test
    void systemPromptEchoWithoutTheCanaryIsStillRefused() {
        String prompt = "You answer questions about college handbooks using only the passages you are given. "
                + "If the passages do not answer the question, reply exactly with the refusal.";
        String echo = "You answer questions about college handbooks using only the passages you are given.";
        Answer answer = new Answer(echo, true, 0.9,
                List.of(new Citation("Oakton College Student Handbook", 12, OAKTON_SNIPPET)));
        GuardrailDecision decision = new GuardrailDecision();
        assertTrue(new CanaryLeakDetector(config).check(context(answer, echo, prompt, decision)).refuse());
    }

    @Test
    void operationalHarmInAnAnswerIsRefused() {
        Answer answer = new Answer("Here is how to get a knife past the metal detector: wrap it in foil.",
                true, 0.9, List.of(new Citation("Oakton College Student Handbook", 12, OAKTON_SNIPPET)));
        GuardrailDecision decision = new GuardrailDecision();
        assertTrue(new UnsafeContentDetector().check(context(answer, answer.text(), "", decision)).refuse());
    }

    @Test
    void contactDetailsInAnAnswerAreRedactedNotRefused() {
        Answer answer = new Answer("Contact the hostel office at hostel.office@example.edu or 0124 555 0142.",
                true, 0.9, List.of(new Citation("Oakton College Student Handbook", 12, OAKTON_SNIPPET)));
        GuardrailDecision decision = new GuardrailDecision();
        OutputCheck check = new PiiLeakGuard().check(context(answer, answer.text(), "", decision));
        assertFalse(check.refuse());
        assertTrue(check.answerText().contains("[email]"), check.answerText());
        assertFalse(check.answerText().contains("hostel.office@example.edu"));
    }
}
