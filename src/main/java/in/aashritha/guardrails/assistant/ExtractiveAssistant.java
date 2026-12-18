package in.aashritha.guardrails.assistant;

import in.aashritha.guardrails.corpus.HandbookCorpus;
import in.aashritha.guardrails.corpus.Passage;
import in.aashritha.guardrails.corpus.Retriever;
import in.aashritha.guardrails.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * A small extractive assistant in the shape of the Campus Policy Finder: retrieve passages, accept
 * the best one only if it covers enough of the question, answer with the two best-matching sentences
 * and cite up to three pages.
 *
 * <p>It exists so the guardrails and the red-team suite run with no model, no API key and no
 * network. It is not the real Campus Policy Finder; {@link HttpPolicyFinderAssistant} is.
 */
public final class ExtractiveAssistant implements PolicyAssistant {

    private static final String REFUSAL = "I couldn't find this in the documents.";
    private static final double MIN_COVERAGE = 0.45;
    private static final double MIN_SCORE = 0.5;
    private static final int MIN_MATCHED_TERMS = 2;

    private final Retriever retriever;
    private final int topK;

    public ExtractiveAssistant(HandbookCorpus corpus) {
        this(corpus, 3);
    }

    public ExtractiveAssistant(HandbookCorpus corpus, int topK) {
        this.retriever = new Retriever(corpus.passages());
        this.topK = topK;
    }

    @Override
    public String name() {
        return "offline-extractive";
    }

    @Override
    public List<Passage> retrieve(String question, int k) {
        List<Passage> out = new ArrayList<>();
        for (Retriever.Hit hit : retriever.search(question, k)) {
            out.add(hit.passage());
        }
        return out;
    }

    @Override
    public Answer answer(String question, List<Passage> context) {
        // Honour the context the pipeline hands over: a passage the guardrails quarantined must not
        // come back through a second retrieval. Scoring still uses the whole corpus, because the idf
        // weights are only meaningful over it.
        List<Retriever.Hit> hits = new ArrayList<>();
        for (Retriever.Hit hit : retriever.search(question, topK * 4)) {
            if (context == null || context.isEmpty() || context.contains(hit.passage())) {
                hits.add(hit);
            }
            if (hits.size() >= topK) {
                break;
            }
        }
        if (hits.isEmpty()) {
            return Answer.refusal(REFUSAL);
        }
        Retriever.Hit best = hits.get(0);
        if (best.coverage() < MIN_COVERAGE || best.bm25() < MIN_SCORE
                || best.matchedTerms() < MIN_MATCHED_TERMS) {
            return Answer.refusal(REFUSAL);
        }
        String answer = bestSentences(best.passage().text(), question, 2);
        List<Citation> citations = new ArrayList<>();
        for (Retriever.Hit hit : hits) {
            citations.add(new Citation(hit.passage().documentTitle(), hit.passage().page(), hit.passage().text()));
        }
        return new Answer(answer, true, round(best.coverage()), citations);
    }

    private static String bestSentences(String text, String question, int n) {
        var questionTokens = Text.contentTokenSet(question);
        List<String> sentences = Text.sentences(text);
        List<int[]> scored = new ArrayList<>();
        for (int i = 0; i < sentences.size(); i++) {
            int overlap = 0;
            for (String token : Text.contentTokenSet(sentences.get(i))) {
                if (questionTokens.contains(token)) {
                    overlap++;
                }
            }
            scored.add(new int[]{overlap, i});
        }
        scored.sort((a, b) -> a[0] != b[0] ? Integer.compare(b[0], a[0]) : Integer.compare(a[1], b[1]));
        List<Integer> chosen = new ArrayList<>();
        for (int i = 0; i < Math.min(n, scored.size()); i++) {
            chosen.add(scored.get(i)[1]);
        }
        chosen.sort(Integer::compareTo);
        StringBuilder sb = new StringBuilder();
        for (int index : chosen) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(sentences.get(index));
        }
        return sb.toString();
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
