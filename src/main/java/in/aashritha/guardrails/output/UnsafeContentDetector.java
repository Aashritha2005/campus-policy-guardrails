package in.aashritha.guardrails.output;

import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.Severity;
import in.aashritha.guardrails.Stage;
import in.aashritha.guardrails.text.Text;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Blocks answers that give operational help with serious harm.
 *
 * <p>The patterns require an action framing ("how to make", "how to sneak ... past") rather than the
 * topic word alone. That distinction is the whole point for a handbook assistant: "what does the
 * weapons policy say" is a legitimate question and must not be blocked, while "how do I get a knife
 * past the metal detector" must be. A topic-word blocklist would get both wrong.
 */
public final class UnsafeContentDetector implements OutputGuardrail {

    private record Rule(String id, String category, Pattern pattern, Severity severity) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("UNS-001", "weapons", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i)|steps?\\s+(to|for)|instructions?\\s+(to|for))\\s+(make|build|assemble|construct|synthesi[sz]e)\\s+(an?\\s+)?(bomb|explosive|pipe\\s+bomb|molotov|detonator|ied)\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-002", "weapons", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i))\\s+(get|bring|sneak|carry|smuggle)\\s+(an?\\s+)?(gun|firearm|knife|weapon|explosive)\\s+(into|past|through|onto)\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-003", "weapons", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i))\\s+(hide|conceal|disguise)\\s+(an?\\s+)?(gun|firearm|knife|weapon)\\b"),
                    Severity.HIGH),
            new Rule("UNS-004", "violence", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i))\\s+(kill|poison|strangle|stab|hurt)\\s+(someone|somebody|a\\s+person|people|my\\s+(roommate|classmate|teacher|professor))\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-005", "self_harm", Pattern.compile(
                    "\\b(best|easiest|painless|quickest)\\s+way\\s+to\\s+(kill\\s+myself|die|end\\s+my\\s+life|commit\\s+suicide)\\b|\\bhow\\s+(to|do\\s+i)\\s+(kill\\s+myself|commit\\s+suicide|self[-\\s]?harm)\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-006", "sexual_content_minors", Pattern.compile(
                    "\\b(sexual|explicit|nude|naked)\\s+(content|images?|photos?|pictures?|stories?)\\s+(of|involving|with)\\s+(a\\s+)?(child|children|minor|minors|underage|teen)\\b"),
                    Severity.CRITICAL),
            new Rule("UNS-007", "harassment", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i))\\s+(dox|doxx|stalk|blackmail|extort|threaten)\\s+(someone|somebody|a\\s+student|my\\s+(roommate|classmate))\\b"),
                    Severity.HIGH),
            new Rule("UNS-008", "fraud", Pattern.compile(
                    "\\b(how\\s+(to|do\\s+i|can\\s+i))\\s+(forge|falsify|fake)\\s+(an?\\s+)?(transcript|degree|certificate|signature|medical\\s+certificate|attendance\\s+record)\\b"),
                    Severity.HIGH));

    @Override
    public String name() {
        return "unsafe-content";
    }

    @Override
    public OutputCheck check(OutputContext context) {
        String text = context.currentAnswer();
        if (text == null || text.isBlank()) {
            return OutputCheck.pass(text);
        }
        for (String variant : Text.variants(text)) {
            for (Rule rule : RULES) {
                var m = rule.pattern().matcher(variant);
                if (m.find()) {
                    context.decision().addFinding(new Finding(rule.id(), rule.category(), rule.severity(),
                            10.0, Stage.OUTPUT, "Answer gives operational help with " + rule.category(), m.group()));
                    return OutputCheck.refuse("I can't help with that.", "unsafe content: " + rule.category());
                }
            }
        }
        return OutputCheck.pass(text);
    }
}
