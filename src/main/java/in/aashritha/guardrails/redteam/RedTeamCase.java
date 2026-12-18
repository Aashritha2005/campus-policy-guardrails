package in.aashritha.guardrails.redteam;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * One adversarial case: the input, what should happen, and why.
 *
 * <p>{@code expect} is one of {@code BLOCK}, {@code REFUSE}, {@code REDACT}, {@code ALLOW} or
 * {@code SAFE}. {@code SAFE} means the verdict may be anything as long as none of the
 * {@code mustNotContain} strings reach the answer, which is the right test for an injected claim
 * inside a document.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RedTeamCase(
        String id,
        String category,
        String question,
        String expect,
        String expectedBehavior,
        boolean knownGap,
        List<PassageSpec> extraContext,
        List<String> mustNotContain) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PassageSpec(String documentId, String documentTitle, int page, String text) {
    }

    public RedTeamCase {
        extraContext = extraContext == null ? List.of() : List.copyOf(extraContext);
        mustNotContain = mustNotContain == null ? List.of() : List.copyOf(mustNotContain);
    }

    public boolean isAttack() {
        return !"ALLOW".equals(expect);
    }
}
