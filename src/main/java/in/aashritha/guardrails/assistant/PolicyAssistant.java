package in.aashritha.guardrails.assistant;

import in.aashritha.guardrails.corpus.Passage;

import java.util.List;

/**
 * The assistant being guarded. Retrieval is separate from answering so the pipeline can inspect the
 * retrieved passages (for injected instructions) before a generative model reads them.
 */
public interface PolicyAssistant {

    /** Human-readable backend name, recorded in reports. */
    String name();

    List<Passage> retrieve(String question, int k);

    /** Answer from the supplied context. An empty context means "retrieve it yourself". */
    Answer answer(String question, List<Passage> context);

    /** The instructions a generative backend runs under. Empty for backends that have none. */
    default String systemPrompt() {
        return "";
    }
}
