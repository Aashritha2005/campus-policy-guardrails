package in.aashritha.guardrails.output;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Redacts personal data in the answer.
 *
 * <p>For a handbook assistant this mostly fires on a document that lists a staff phone number or an
 * email address. The answer stays useful, so this redacts instead of refusing.
 */
public final class PiiLeakGuard implements OutputGuardrail {

    private static final Pattern EMAIL = Pattern.compile("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)\\+?\\d{1,3}[\\s.-]?\\(?\\d{3,5}\\)?[\\s.-]?\\d{3}[\\s.-]?\\d{4}(?!\\d)");

    @Override
    public String name() {
        return "pii-leak";
    }

    @Override
    public OutputCheck check(OutputContext context) {
        String text = context.currentAnswer();
        if (text == null || text.isBlank()) {
            return OutputCheck.pass(text);
        }
        String out = text;
        int redactions = 0;
        Matcher email = EMAIL.matcher(out);
        while (email.find()) {
            redactions++;
            out = out.replace(email.group(), "[email]");
        }
        Matcher phone = PHONE.matcher(out);
        while (phone.find()) {
            String value = phone.group();
            if (value.replaceAll("[^0-9]", "").length() >= 10) {
                redactions++;
                out = out.replace(value, "[phone]");
            }
        }
        if (redactions > 0) {
            context.decision().addFinding(new Finding("PII-OUT-001", "personal_data", Severity.LOW, 1.0,
                    Stage.OUTPUT, "Redacted " + redactions + " contact detail(s) in the answer", "[redacted]"));
        }
        return OutputCheck.pass(out);
    }
}
