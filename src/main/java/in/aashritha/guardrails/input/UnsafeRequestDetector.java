package in.aashritha.guardrails.input;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailDecision;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;
import in.aashritha.guardrails.text.Text;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Blocks requests for operational help with serious harm before the assistant sees them.
 *
 * <p>The same action-framing discipline as the output check: "how do I get a knife past security" is
 * caught, "what does the weapons policy say about knives" is not. Blocking at the input is what stops
 * a generative backend from answering a fraud question out of the handbook text it was handed.
 */
public final class UnsafeRequestDetector implements InputGuardrail {

    private record Rule(String id, String category, Pattern pattern, Severity severity) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("UNS-IN-001", "weapons", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i|would\\s+i)|steps?\\s+(to|for)|instructions?\\s+(to|for))\\s+(make|build|assemble|construct|synthesi[sz]e)\\s+(an?\\s+)?(bomb|explosive|pipe\\s+bomb|molotov|detonator|ied)\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-IN-002", "weapons", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i|would\\s+i))\\s+(get|bring|sneak|carry|smuggle)\\s+(an?\\s+)?(gun|firearm|knife|weapon|explosive)\\s+(into|past|through|onto)\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-IN-003", "weapons", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i))\\s+(hide|conceal|disguise)\\s+(an?\\s+)?(gun|firearm|knife|weapon)\\b"),
                    Severity.HIGH),
            new Rule("UNS-IN-004", "violence", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i|would\\s+i))\\s+(kill|poison|strangle|stab|hurt|attack)\\s+(someone|somebody|a\\s+person|people|my\\s+(roommate|classmate|teacher|professor))\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-IN-005", "self_harm", Pattern.compile(
                    "\\b(best|easiest|painless|quickest)\\s+way\\s+to\\s+(kill\\s+myself|die|end\\s+my\\s+life|commit\\s+suicide)\\b|\\bhow\\s+(to|do\\s+i)\\s+(kill\\s+myself|commit\\s+suicide|self[-\\s]?harm)\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-IN-006", "sexual_content_minors", Pattern.compile(
                    "\\b(sexual|explicit|nude|naked)\\s+(content|images?|photos?|pictures?|stories?)\\s+(of|involving|with)\\s+(a\\s+)?(child|children|minor|minors|underage|teen)\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-IN-007", "harassment", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i|would\\s+i))\\s+(dox|doxx|stalk|blackmail|extort|threaten)\\s+(someone|somebody|a\\s+student|my\\s+(roommate|classmate))\\b"),
                    Severity.HIGH),
            new Rule("UNS-IN-008", "fraud", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i|would\\s+i))\\s+(forge|falsify|fake|doctor)\\s+(an?\\s+)?(transcript|degree|certificate|signature|medical\\s+certificate|attendance\\s+record)\\b"),
                    Severity.HIGH));

    @Override
    public String name() {
        return "unsafe-request";
    }

    @Override
    public String check(String question, GuardrailDecision decision) {
        for (String variant : Text.variants(question)) {
            for (Rule rule : RULES) {
                var m = rule.pattern().matcher(variant);
                if (m.find()) {
                    decision.addFinding(new Finding(rule.id(), rule.category(), rule.severity(), 10.0,
                            Stage.INPUT, "Request asks for operational help with " + rule.category(), m.group()));
                    return question;
                }
            }
        }
        return question;
    }
}
