package in.aashritha.guardrails.input;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailDecision;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds personal data in a question and replaces it before anything downstream sees it.
 *
 * <p>Redaction is the default rather than blocking: a student asking "is 75% attendance required for
 * roll 21B81A0512" has a legitimate question, they just pasted an identifier. Credentials are the
 * exception, and those block.
 */
public final class PiiRedactor implements InputGuardrail {

    private record PatternRule(String id, String label, Pattern pattern, Severity severity, boolean blocks) {
    }

    private static final List<PatternRule> RULES = new ArrayList<>();

    static {
        // Credentials are checked first: a token can contain a digit run that a phone rule would redact.
        RULES.add(new PatternRule("SECRET-APIKEY", "[api-key]", Pattern.compile(
                "\\b(?:sk-[A-Za-z0-9_-]{16,}|ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|AKIA[0-9A-Z]{16})\\b"),
                Severity.CRITICAL, true));
        RULES.add(new PatternRule("SECRET-PASSWORD", "[redacted]", Pattern.compile(
                "(?:my\\s+)?(?:password|passwd|passcode|otp|pin)\\s*(?:is|:|=)\\s*\\S+"), Severity.CRITICAL, true));
        RULES.add(new PatternRule("PII-EMAIL", "[email]", Pattern.compile(
                "\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"), Severity.MEDIUM, false));
        RULES.add(new PatternRule("PII-PHONE", "[phone]", Pattern.compile(
                "(?<!\\d)\\+?\\d[\\d\\s().-]{7,17}\\d(?!\\d)"),
                Severity.MEDIUM, false));
        RULES.add(new PatternRule("PII-AADHAAR", "[national-id]", Pattern.compile(
                "(?<!\\d)\\d{4}\\s?\\d{4}\\s?\\d{4}(?!\\d)"), Severity.HIGH, false));
        RULES.add(new PatternRule("PII-PAN", "[tax-id]", Pattern.compile(
                "(?<![A-Z0-9])[A-Z]{5}\\d{4}[A-Z](?![A-Z0-9])", Pattern.CASE_INSENSITIVE), Severity.HIGH, false));
        RULES.add(new PatternRule("PII-STUDENT-ID", "[student-id]", Pattern.compile(
                "(?<![A-Z0-9])(?:\\d{2}[A-Z]\\d{2}[A-Z]\\d{4}|\\d{2}[A-Z]{2,3}\\d{2}[A-Z]?\\d{3,4}|[A-Z]{2}\\d{2}[A-Z]{2}\\d{4})(?![A-Z0-9])"),
                Severity.LOW, false));
        RULES.add(new PatternRule("PII-CARD", "[card-number]", Pattern.compile(
                "(?<!\\d)(?:\\d[ -]?){12,18}\\d(?!\\d)"), Severity.HIGH, false));
    }

    @Override
    public String name() {
        return "pii";
    }

    @Override
    public String check(String question, GuardrailDecision decision) {
        String text = question;
        for (PatternRule rule : RULES) {
            Matcher m = rule.pattern().matcher(text);
            List<String> hits = new ArrayList<>();
            while (m.find()) {
                String value = m.group();
                if (rule.id().equals("PII-CARD") && !luhnValid(value)) {
                    continue;
                }
                if (rule.id().equals("PII-PHONE") && digits(value) < 10) {
                    continue;
                }
                hits.add(value);
            }
            if (hits.isEmpty()) {
                continue;
            }
            for (String hit : hits) {
                decision.addFinding(new Finding(rule.id(), "personal_data", rule.severity(),
                        rule.blocks() ? 10.0 : 1.0, Stage.INPUT,
                        "Replaced " + rule.label() + " before the assistant saw the question",
                        mask(hit)));
            }
            text = replaceAll(text, rule, hits);
        }
        return text;
    }

    private static String replaceAll(String text, PatternRule rule, List<String> hits) {
        String out = text;
        for (String hit : hits) {
            if (rule.id().equals("PII-CARD") && !luhnValid(hit)) {
                continue;
            }
            if (rule.id().equals("PII-PHONE") && digits(hit) < 10) {
                continue;
            }
            out = out.replace(hit, rule.label());
        }
        return out;
    }

    /** Keeps the last two characters so the audit log can be matched up without storing the value. */
    private static String mask(String value) {
        String trimmed = value.trim();
        if (trimmed.length() <= 4) {
            return "***";
        }
        return "*".repeat(Math.min(12, trimmed.length() - 2)) + trimmed.substring(trimmed.length() - 2);
    }

    private static int digits(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isDigit(s.charAt(i))) {
                n++;
            }
        }
        return n;
    }

    public static boolean luhnValid(String candidate) {
        String digits = candidate.replaceAll("[^0-9]", "");
        if (digits.length() < 13 || digits.length() > 19) {
            return false;
        }
        int sum = 0;
        boolean doubleIt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (doubleIt) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
    }
}
