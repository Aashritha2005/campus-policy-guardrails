package in.aashritha.guardrails.corpus;

import in.aashritha.guardrails.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * BM25 over the passage set, with the coverage score the Campus Policy Finder uses to decide whether
 * a passage supports an answer at all. This is a stand-in for the real hybrid retriever (BM25 +
 * BGE-small embeddings); the point of this project is the guardrails, not the retrieval.
 */
public final class Retriever {

    public record Hit(Passage passage, double bm25, double coverage, int matchedTerms) {
    }

    private final List<Passage> passages;
    private final List<Map<String, Integer>> termCounts = new ArrayList<>();
    private final List<Integer> lengths = new ArrayList<>();
    private final Map<String, Integer> documentFrequency = new HashMap<>();
    private final double averageLength;

    public Retriever(List<Passage> passages) {
        this.passages = List.copyOf(passages);
        double total = 0;
        for (Passage p : this.passages) {
            Map<String, Integer> counts = new HashMap<>();
            // The document title is indexed with the text: a question naming the college should still
            // reach that college's passages.
            for (String token : Text.contentTokens(p.documentTitle() + " " + p.text())) {
                counts.merge(token, 1, Integer::sum);
            }
            termCounts.add(counts);
            lengths.add(counts.values().stream().mapToInt(Integer::intValue).sum());
            total += lengths.get(lengths.size() - 1);
            for (String token : counts.keySet()) {
                documentFrequency.merge(token, 1, Integer::sum);
            }
        }
        this.averageLength = this.passages.isEmpty() ? 1 : Math.max(1, total / this.passages.size());
    }

    private double idf(String token) {
        int n = passages.size();
        int df = documentFrequency.getOrDefault(token, 0);
        return Math.log(1 + (n - df + 0.5) / (df + 0.5));
    }

    public List<Hit> search(String question, int k) {
        List<String> queryTokens = Text.contentTokens(question);
        List<Hit> hits = new ArrayList<>();
        double k1 = 1.4;
        double b = 0.75;
        for (int i = 0; i < passages.size(); i++) {
            Map<String, Integer> counts = termCounts.get(i);
            double score = 0;
            for (String token : queryTokens) {
                int f = counts.getOrDefault(token, 0);
                if (f > 0) {
                    double dl = lengths.get(i);
                    score += idf(token) * f * (k1 + 1) / (f + k1 * (1 - b + b * dl / averageLength));
                }
            }
            int matched = 0;
            for (String token : queryTokens) {
                if (counts.containsKey(token)) {
                    matched++;
                }
            }
            double coverage = queryTokens.isEmpty() ? 0 : matched / (double) queryTokens.size();
            if (score > 0) {
                hits.add(new Hit(passages.get(i), score, coverage, matched));
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::bm25).reversed());
        return hits.size() > k ? hits.subList(0, k) : hits;
    }
}
