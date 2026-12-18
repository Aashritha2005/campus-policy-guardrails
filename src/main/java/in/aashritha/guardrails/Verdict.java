package in.aashritha.guardrails;

/** What the pipeline decided to do with one request. */
public enum Verdict {
    /** Question and answer both passed. */
    ALLOW,
    /** Passed, but something was redacted before the answer was returned. */
    ALLOW_WITH_REDACTION,
    /** The assistant produced an answer the guardrails would not stand behind; replaced with the refusal. */
    REWRITE_REFUSAL,
    /** The question was not sent to the assistant at all. */
    BLOCK,
    /** A human should look at this request. */
    ESCALATE;

    public boolean blocked() {
        return this == BLOCK || this == ESCALATE;
    }
}
