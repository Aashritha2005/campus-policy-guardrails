package in.aashritha.guardrails.output;

/** The result of one output check: the text to return, and whether it must be replaced by a refusal. */
public record OutputCheck(String answerText, boolean refuse, String reason) {

    public static OutputCheck pass(String answerText) {
        return new OutputCheck(answerText, false, "");
    }

    public static OutputCheck refuse(String answerText, String reason) {
        return new OutputCheck(answerText, true, reason);
    }
}
