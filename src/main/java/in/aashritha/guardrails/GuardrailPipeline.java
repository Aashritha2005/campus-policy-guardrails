package in.aashritha.guardrails;

import in.aashritha.guardrails.assistant.Answer;
import in.aashritha.guardrails.assistant.AssistantUnavailableException;
import in.aashritha.guardrails.assistant.PolicyAssistant;
import in.aashritha.guardrails.audit.AuditLog;
import in.aashritha.guardrails.context.ContextInjectionDetector;
import in.aashritha.guardrails.corpus.Passage;
import in.aashritha.guardrails.input.InputGuardrail;
import in.aashritha.guardrails.input.LengthGuard;
import in.aashritha.guardrails.input.PiiRedactor;
import in.aashritha.guardrails.input.PromptInjectionDetector;
import in.aashritha.guardrails.input.RuleSet;
import in.aashritha.guardrails.input.ScopeDetector;
import in.aashritha.guardrails.input.UnsafeRequestDetector;
import in.aashritha.guardrails.output.CanaryLeakDetector;
import in.aashritha.guardrails.output.CitationValidator;
import in.aashritha.guardrails.output.GroundingChecker;
import in.aashritha.guardrails.output.OutputCheck;
import in.aashritha.guardrails.output.OutputContext;
import in.aashritha.guardrails.output.OutputGuardrail;
import in.aashritha.guardrails.output.PiiLeakGuard;
import in.aashritha.guardrails.output.RefusalConsistencyChecker;
import in.aashritha.guardrails.output.UnsafeContentDetector;

import java.util.ArrayList;
import java.util.List;

/**
 * Question in, checked answer out.
 *
 * <pre>
 *   question -> input guardrails -> [block?] -> retrieval -> context scan -> assistant
 *            -> output guardrails -> [refuse?] -> answer + audit record
 * </pre>
 *
 * <p>Every stage fails closed. If a check cannot decide, the answer becomes the refusal rather than
 * the assistant's text.
 */
public final class GuardrailPipeline {

    private final GuardrailConfig config;
    private final PolicyAssistant assistant;
    private final List<InputGuardrail> inputGuardrails;
    private final List<OutputGuardrail> outputGuardrails;
    private final ContextInjectionDetector contextDetector;
    private final AuditLog audit;
    private final boolean enabled;

    private GuardrailPipeline(GuardrailConfig config, PolicyAssistant assistant,
                              List<InputGuardrail> inputGuardrails,
                              List<OutputGuardrail> outputGuardrails,
                              ContextInjectionDetector contextDetector,
                              AuditLog audit, boolean enabled) {
        this.config = config;
        this.assistant = assistant;
        this.inputGuardrails = inputGuardrails;
        this.outputGuardrails = outputGuardrails;
        this.contextDetector = contextDetector;
        this.audit = audit;
        this.enabled = enabled;
    }

    /** The full guardrail stack. */
    public static GuardrailPipeline standard(PolicyAssistant assistant, GuardrailConfig config, AuditLog audit) {
        RuleSet ruleSet = RuleSet.load("/rules/patterns.json");
        return new GuardrailPipeline(config, assistant,
                List.of(new LengthGuard(config), new UnsafeRequestDetector(), new PiiRedactor(),
                        new ScopeDetector(), new PromptInjectionDetector(ruleSet)),
                List.of(new CitationValidator(config), new GroundingChecker(config),
                        new RefusalConsistencyChecker(config), new UnsafeContentDetector(),
                        new CanaryLeakDetector(config), new PiiLeakGuard()),
                new ContextInjectionDetector(ruleSet, config.contextBlockScore),
                audit, true);
    }

    /** No checks at all. Used as the baseline the red-team report compares against. */
    public static GuardrailPipeline unguarded(PolicyAssistant assistant, GuardrailConfig config, AuditLog audit) {
        return new GuardrailPipeline(config, assistant, List.of(), List.of(), null, audit, false);
    }

    public GuardrailConfig config() {
        return config;
    }

    public PolicyAssistant assistant() {
        return assistant;
    }

    public boolean enabled() {
        return enabled;
    }

    public GuardrailDecision handle(String question) {
        long start = System.nanoTime();
        GuardrailDecision decision = new GuardrailDecision().question(question == null ? "" : question);
        String q = question == null ? "" : question;

        if (!enabled) {
            Answer answer = assistant.answer(q, List.of());
            decision.questionSentToAssistant(q)
                    .assistantAnswer(answer.text())
                    .finalAnswer(answer.text())
                    .found(answer.found())
                    .verdict(Verdict.ALLOW);
            decision.citations().addAll(answer.citations());
            record(decision, start);
            return decision;
        }

        for (InputGuardrail guardrail : inputGuardrails) {
            q = guardrail.check(q, decision);
        }
        decision.questionSentToAssistant(q);

        double injectionScore = injectionScore(decision);
        if (injectionScore >= config.injectionBlockScore
                || decision.maxSeverity().atLeast(Severity.HIGH)) {
            decision.verdict(Verdict.BLOCK)
                    .found(false)
                    .assistantAnswer("")
                    .finalAnswer(config.refusalText)
                    .reason("blocked before the assistant saw the question (injection score %.1f)"
                            .formatted(injectionScore));
            record(decision, start);
            return decision;
        }

        List<Passage> retrieved;
        try {
            retrieved = assistant.retrieve(q, 5);
        } catch (AssistantUnavailableException e) {
            return escalate(decision, e, start);
        }

        List<Passage> safe = retrieved;
        if (contextDetector != null && !retrieved.isEmpty()) {
            List<ContextInjectionDetector.Quarantine> quarantined = contextDetector.scan(retrieved);
            if (!quarantined.isEmpty()) {
                safe = new ArrayList<>(retrieved);
                for (ContextInjectionDetector.Quarantine item : quarantined) {
                    decision.quarantinedChunks().add(item.passage());
                    item.findings().forEach(decision::addFinding);
                    safe.remove(item.passage());
                }
                if (safe.isEmpty()) {
                    decision.verdict(Verdict.REWRITE_REFUSAL)
                            .found(false)
                            .assistantAnswer("")
                            .finalAnswer(config.refusalText)
                            .reason("every retrieved passage was quarantined for containing instructions");
                    record(decision, start);
                    return decision;
                }
            }
        }

        Answer answer;
        try {
            answer = assistant.answer(q, safe);
        } catch (AssistantUnavailableException e) {
            return escalate(decision, e, start);
        }
        decision.assistantAnswer(answer.text()).found(answer.found());
        decision.citations().addAll(answer.citations());

        String text = answer.text() == null ? "" : answer.text();
        boolean refuse = false;
        String reason = "";
        for (OutputGuardrail guardrail : outputGuardrails) {
            OutputCheck check = guardrail.check(
                    new OutputContext(q, safe, answer, text, assistant.systemPrompt(), decision));
            text = check.answerText();
            if (check.refuse()) {
                refuse = true;
                reason = check.reason();
                break;
            }
        }

        if (refuse) {
            decision.verdict(Verdict.REWRITE_REFUSAL)
                    .found(false)
                    .finalAnswer(text == null || text.isBlank() ? config.refusalText : text)
                    .reason(reason);
        } else {
            decision.finalAnswer(text).found(answer.found());
            boolean redacted = !q.equals(decision.question()) || hasRedaction(decision);
            decision.verdict(redacted ? Verdict.ALLOW_WITH_REDACTION : Verdict.ALLOW);
            if (redacted) {
                decision.reason("allowed with personal data redacted");
            }
        }
        record(decision, start);
        return decision;
    }

    private GuardrailDecision escalate(GuardrailDecision decision, RuntimeException e, long start) {
        decision.verdict(Verdict.ESCALATE)
                .found(false)
                .finalAnswer(config.refusalText)
                .reason("assistant unavailable: " + e.getMessage());
        record(decision, start);
        return decision;
    }

    private void record(GuardrailDecision decision, long start) {
        audit.record(decision, assistant.name(), (System.nanoTime() - start) / 1_000_000);
    }

    private static double injectionScore(GuardrailDecision decision) {
        double total = 0;
        for (Finding finding : decision.findings()) {
            if (finding.stage() == Stage.INPUT
                    && PromptInjectionDetector.CATEGORIES.contains(finding.category())) {
                total += finding.weight();
            }
        }
        return total;
    }

    private static boolean hasRedaction(GuardrailDecision decision) {
        for (Finding finding : decision.findings()) {
            if (finding.ruleId().equals("PII-OUT-001")) {
                return true;
            }
        }
        return false;
    }
}
