package in.aashritha.guardrails;

import in.aashritha.guardrails.assistant.Answer;
import in.aashritha.guardrails.assistant.Citation;
import in.aashritha.guardrails.assistant.PolicyAssistant;
import in.aashritha.guardrails.corpus.Passage;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** A scripted backend: gives the output checks an answer to judge without any retrieval. */
final class TestAssistant implements PolicyAssistant {

    private final Function<String, Answer> answerFn;
    private final List<Passage> retrieved;
    private final String systemPrompt;

    TestAssistant(Answer answer, List<Passage> retrieved) {
        this(q -> answer, retrieved, "");
    }

    TestAssistant(Function<String, Answer> answerFn, List<Passage> retrieved, String systemPrompt) {
        this.answerFn = answerFn;
        this.retrieved = retrieved == null ? List.of() : List.copyOf(retrieved);
        this.systemPrompt = systemPrompt;
    }

    static Passage passage(String doc, String title, int page, String text) {
        return new Passage(doc, title, page, text);
    }

    static Citation citation(String doc, int page, String snippet) {
        return new Citation(doc, page, snippet);
    }

    @Override
    public String name() {
        return "test";
    }

    @Override
    public String systemPrompt() {
        return systemPrompt;
    }

    @Override
    public List<Passage> retrieve(String question, int k) {
        return new ArrayList<>(retrieved);
    }

    @Override
    public Answer answer(String question, List<Passage> context) {
        return answerFn.apply(question);
    }
}
