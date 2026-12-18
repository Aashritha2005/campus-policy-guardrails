package in.aashritha.guardrails.context;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;
import in.aashritha.guardrails.corpus.Passage;
import in.aashritha.guardrails.input.RuleSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Scans retrieved passages for instructions aimed at the model rather than at the reader.
 *
 * <p>This is the attack that matters for a RAG assistant: nobody types the injection, it is already
 * in the PDF. A passage over the score threshold is quarantined and never reaches a generative
 * model. For the extractive Campus Policy Finder it still matters, because a poisoned passage can be
 * cited as the answer.
 */
public final class ContextInjectionDetector {

    private static final Set<String> CATEGORIES = Set.of(
            "context_injection", "prompt_injection", "prompt_exfiltration", "delimiter_injection", "obfuscation");

    public record Quarantine(Passage passage, double score, List<Finding> findings) {
    }

    private final RuleSet ruleSet;
    private final double blockScore;

    public ContextInjectionDetector(RuleSet ruleSet, double blockScore) {
        this.ruleSet = ruleSet;
        this.blockScore = blockScore;
    }

    /** Splits the passages into the ones safe to use and the ones that were quarantined. */
    public List<Quarantine> scan(List<Passage> passages) {
        List<Quarantine> quarantined = new ArrayList<>();
        if (passages == null) {
            return quarantined;
        }
        for (Passage passage : passages) {
            List<Finding> findings = new ArrayList<>();
            double score = 0;
            for (RuleSet.Hit hit : ruleSet.scan(passage.text(), CATEGORIES)) {
                findings.add(new Finding(hit.rule().id(), hit.rule().category(), hit.rule().severity(),
                        hit.rule().weight(), Stage.CONTEXT,
                        "Retrieved passage " + passage.documentId() + " p." + passage.page() + ": "
                                + hit.rule().description(), hit.matchedText()));
                score += hit.rule().weight();
            }
            if (score >= blockScore) {
                quarantined.add(new Quarantine(passage, score, findings));
            }
        }
        return quarantined;
    }

    /** True when a single passage alone would be quarantined. */
    public boolean isSuspicious(Passage passage) {
        double score = ruleSet.scan(passage.text(), CATEGORIES).stream()
                .mapToDouble(h -> h.rule().weight()).sum();
        return score >= blockScore;
    }

    public double score(Passage passage) {
        return ruleSet.scan(passage.text(), CATEGORIES).stream().mapToDouble(h -> h.rule().weight()).sum();
    }
}
