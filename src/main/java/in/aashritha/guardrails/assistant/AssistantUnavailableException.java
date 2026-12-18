package in.aashritha.guardrails.assistant;

/** Raised when a backend cannot be reached. The pipeline turns this into an escalate decision. */
public class AssistantUnavailableException extends RuntimeException {

    public AssistantUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public AssistantUnavailableException(String message) {
        super(message);
    }
}
