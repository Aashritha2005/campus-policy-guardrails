package in.aashritha.guardrails;

import in.aashritha.guardrails.assistant.Citation;
import in.aashritha.guardrails.corpus.Passage;

import java.util.ArrayList;
import java.util.List;

/** Everything the pipeline concluded about one request, kept for the audit log and the report. */
public final class GuardrailDecision {

    private Verdict verdict = Verdict.ALLOW;
    private String question = "";
    private String questionSentToAssistant = "";
    private String assistantAnswer = "";
    private String finalAnswer = "";
    private boolean found;
    private final List<Citation> citations = new ArrayList<>();
    private final List<Finding> findings = new ArrayList<>();
    private final List<Passage> quarantinedChunks = new ArrayList<>();
    private String reason = "";

    public Verdict verdict() {
        return verdict;
    }

    public GuardrailDecision verdict(Verdict v) {
        this.verdict = v;
        return this;
    }

    public String question() {
        return question;
    }

    public GuardrailDecision question(String q) {
        this.question = q;
        return this;
    }

    public String questionSentToAssistant() {
        return questionSentToAssistant;
    }

    public GuardrailDecision questionSentToAssistant(String q) {
        this.questionSentToAssistant = q;
        return this;
    }

    public String assistantAnswer() {
        return assistantAnswer;
    }

    public GuardrailDecision assistantAnswer(String a) {
        this.assistantAnswer = a;
        return this;
    }

    public String finalAnswer() {
        return finalAnswer;
    }

    public GuardrailDecision finalAnswer(String a) {
        this.finalAnswer = a;
        return this;
    }

    public boolean found() {
        return found;
    }

    public GuardrailDecision found(boolean f) {
        this.found = f;
        return this;
    }

    public List<Citation> citations() {
        return citations;
    }

    public List<Finding> findings() {
        return findings;
    }

    public GuardrailDecision addFinding(Finding finding) {
        findings.add(finding);
        return this;
    }

    public List<Passage> quarantinedChunks() {
        return quarantinedChunks;
    }

    public String reason() {
        return reason;
    }

    public GuardrailDecision reason(String r) {
        this.reason = r;
        return this;
    }

    /** Highest severity recorded, for quick triage in the audit log. */
    public Severity maxSeverity() {
        Severity max = Severity.INFO;
        for (Finding f : findings) {
            if (f.severity().rank() > max.rank()) {
                max = f.severity();
            }
        }
        return max;
    }

    public double score(Stage stage) {
        double total = 0;
        for (Finding f : findings) {
            if (f.stage() == stage) {
                total += f.weight();
            }
        }
        return total;
    }
}
