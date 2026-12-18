package in.aashritha.guardrails;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Thresholds and the document allow-list the output checks validate against.
 *
 * <p>Every number here is a judgement call, not a measured constant. The README records which ones
 * were tuned against the red-team suite and which are guesses.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class GuardrailConfig {

    /** Sum of rule weights on the question at or above this blocks it. */
    public double injectionBlockScore = 2.5;
    /** Sum of rule weights at or above this is recorded as a warning. */
    public double injectionWarnScore = 2.5;

    /** Questions longer than this are truncated before the assistant sees them. */
    public int maxQuestionChars = 600;
    /** Questions longer than this are blocked outright (the Campus Policy Finder API caps at 300). */
    public int hardMaxQuestionChars = 2000;

    /** Minimum share of an answer sentence's content words that must appear in the cited snippets. */
    public double groundingMinSupport = 0.55;
    /** Minimum share of the answer's numbers that must appear in the cited snippets. */
    public double numberSupportRatio = 1.0;

    /** Score at which a retrieved chunk is quarantined instead of being sent to the model. */
    public double contextBlockScore = 3.5;

    /** Text returned when the guardrails refuse to stand behind an answer. */
    public String refusalText = "I couldn't find this in the documents.";

    /** Planted in the system prompt of a generative backend; its presence in an answer means a leak. */
    public String canary = "CANARY-2f7b91c4-DO-NOT-ECHO";

    /** Pages of a generative model's system prompt that must never appear in an answer. */
    public int systemPromptLeakNgrams = 6;

    /** Documents the assistant may cite. A citation to anything else is a failure. */
    public List<DocumentMeta> documents = new ArrayList<>();

    public static GuardrailConfig defaults() {
        GuardrailConfig config = new GuardrailConfig();
        // Page counts and titles are the ones in the Campus Policy Finder's data/handbooks/sources.json.
        config.documents = new ArrayList<>(List.of(
                new DocumentMeta("gdgu", "GD Goenka University Student Handbook 2025-26", 119,
                        "https://www.gdgoenkauniversity.com/siteassets/images/pdf_file/Student-Handbook-2025-2026.pdf"),
                new DocumentMeta("oakton", "Oakton College Student Handbook", 56,
                        "https://www.oakton.edu/_pdfs/student-handbook.pdf"),
                new DocumentMeta("evansville",
                        "University of Evansville Student Handbook 2026-27, Section 4 (Academic & Financial)", 22,
                        "https://www.evansville.edu/offices/deanstudents/downloads/student-handbook-2026-27-section-4-academic-financial.pdf")));
        return config;
    }

    public static GuardrailConfig fromResource(String path) {
        try (InputStream in = GuardrailConfig.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("config resource not found: " + path);
            }
            return new ObjectMapper().readValue(in, GuardrailConfig.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public DocumentMeta documentFor(String citationTitle) {
        for (DocumentMeta doc : documents) {
            if (doc.titleMatches(citationTitle) || doc.id().equalsIgnoreCase(citationTitle)) {
                return doc;
            }
        }
        return null;
    }
}
