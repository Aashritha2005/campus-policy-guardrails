package in.aashritha.guardrails.input;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.text.Text;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * The pattern rule set, loaded from {@code rules/patterns.json} so the rules can be reviewed and
 * extended without touching Java. Every rule is matched against each normalised variant of the text,
 * and a rule contributes at most once per input.
 */
public final class RuleSet {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Rule(String id, String category, Severity severity, double weight, String regex,
                       String description) {
    }

    public record Hit(Rule rule, String matchedText) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static final class File {
        public int version;
        public List<Rule> rules = new ArrayList<>();
    }

    private final List<Rule> rules;
    private final Map<String, Pattern> compiled = new LinkedHashMap<>();

    private RuleSet(List<Rule> rules) {
        this.rules = List.copyOf(rules);
        for (Rule rule : this.rules) {
            try {
                compiled.put(rule.id(), Pattern.compile(rule.regex(),
                        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL));
            } catch (PatternSyntaxException e) {
                throw new IllegalStateException("bad regex in rule " + rule.id() + ": " + e.getMessage(), e);
            }
        }
    }

    public static RuleSet load(String resourcePath) {
        try (InputStream in = RuleSet.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalArgumentException("rule file not found: " + resourcePath);
            }
            File file = new ObjectMapper().readValue(in, File.class);
            return new RuleSet(file.rules);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static RuleSet of(List<Rule> rules) {
        return new RuleSet(rules);
    }

    public List<Rule> rules() {
        return rules;
    }

    public Rule rule(String id) {
        for (Rule r : rules) {
            if (r.id().equals(id)) {
                return r;
            }
        }
        return null;
    }

    /** Scan text with every rule whose category is in {@code categories}. One hit per rule. */
    public List<Hit> scan(String text, Set<String> categories) {
        List<Hit> hits = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return hits;
        }
        List<String> variants = Text.variants(text);
        for (Rule rule : rules) {
            if (categories != null && !categories.contains(rule.category())) {
                continue;
            }
            Pattern pattern = compiled.get(rule.id());
            for (String variant : variants) {
                Matcher m = pattern.matcher(variant);
                if (m.find()) {
                    hits.add(new Hit(rule, m.group()));
                    break;
                }
            }
        }
        return hits;
    }
}
