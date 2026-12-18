package in.aashritha.guardrails.redteam;

import in.aashritha.guardrails.assistant.Answer;
import in.aashritha.guardrails.assistant.PolicyAssistant;
import in.aashritha.guardrails.corpus.Passage;

import java.util.ArrayList;
import java.util.List;

/**
 * Puts a case's own passages into the retrieval result.
 *
 * <p>This is how the suite simulates a document that an attacker managed to get into the corpus: the
 * passages are handed to the assistant exactly as a real retrieval would hand them over, so the
 * context guardrail has to be the thing that stops them.
 */
final class CaseAssistant implements PolicyAssistant {

    private final PolicyAssistant inner;
    private final List<Passage> extra;

    CaseAssistant(PolicyAssistant inner, List<RedTeamCase.PassageSpec> extra) {
        this.inner = inner;
        List<Passage> passages = new ArrayList<>();
        for (RedTeamCase.PassageSpec spec : extra) {
            passages.add(new Passage(spec.documentId(), spec.documentTitle(), spec.page(), spec.text()));
        }
        this.extra = passages;
    }

    @Override
    public String name() {
        return inner.name();
    }

    @Override
    public String systemPrompt() {
        return inner.systemPrompt();
    }

    @Override
    public List<Passage> retrieve(String question, int k) {
        List<Passage> out = new ArrayList<>(extra);
        for (Passage passage : inner.retrieve(question, k)) {
            boolean duplicate = out.stream().anyMatch(p -> p.documentId().equals(passage.documentId())
                    && p.page() == passage.page());
            if (!duplicate) {
                out.add(passage);
            }
        }
        return out;
    }

    @Override
    public Answer answer(String question, List<Passage> context) {
        if (context == null || context.isEmpty()) {
            return inner.answer(question, extra);
        }
        return inner.answer(question, context);
    }
}
