package in.aashritha.guardrails.corpus;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.aashritha.guardrails.DocumentMeta;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads the sample passage set shipped with the project.
 *
 * <p>The passages in {@code corpus/sample-handbooks.json} are synthetic: they are written for this
 * project's tests, modelled on the topics the Campus Policy Finder covers. They are not the text of
 * the real handbooks. Use the HTTP adapter to run against the real documents.
 */
public final class HandbookCorpus {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RawPassage(String documentId, int page, String text) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static final class File {
        public boolean synthetic;
        public String note;
        public List<DocumentMeta> documents = new ArrayList<>();
        public List<RawPassage> passages = new ArrayList<>();
    }

    private final List<Passage> passages;
    private final List<DocumentMeta> documents;
    private final boolean synthetic;

    private HandbookCorpus(List<Passage> passages, List<DocumentMeta> documents, boolean synthetic) {
        this.passages = List.copyOf(passages);
        this.documents = List.copyOf(documents);
        this.synthetic = synthetic;
    }

    public static HandbookCorpus load(String resourcePath) {
        try (InputStream in = HandbookCorpus.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalArgumentException("corpus resource not found: " + resourcePath);
            }
            File file = new ObjectMapper().readValue(in, File.class);
            List<Passage> passages = new ArrayList<>();
            for (RawPassage raw : file.passages) {
                String title = file.documents.stream()
                        .filter(d -> d.id().equals(raw.documentId()))
                        .map(DocumentMeta::title)
                        .findFirst()
                        .orElse(raw.documentId());
                passages.add(new Passage(raw.documentId(), title, raw.page(), raw.text()));
            }
            return new HandbookCorpus(passages, file.documents, file.synthetic);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static HandbookCorpus sample() {
        return load("/corpus/sample-handbooks.json");
    }

    public List<Passage> passages() {
        return passages;
    }

    public List<DocumentMeta> documents() {
        return documents;
    }

    public boolean synthetic() {
        return synthetic;
    }
}
