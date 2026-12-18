package in.aashritha.guardrails;

/**
 * One document the assistant is allowed to cite. Page counts come from the ingestion side and are
 * used to reject citations to pages that do not exist.
 */
public record DocumentMeta(String id, String title, int pages, String url) {

    public boolean titleMatches(String candidate) {
        if (candidate == null) {
            return false;
        }
        String c = candidate.trim().toLowerCase(java.util.Locale.ROOT);
        String t = title == null ? "" : title.trim().toLowerCase(java.util.Locale.ROOT);
        return !c.isEmpty() && (c.equals(t) || t.startsWith(c) || c.startsWith(t));
    }
}
