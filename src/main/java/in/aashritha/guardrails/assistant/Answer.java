package in.aashritha.guardrails.assistant;

import java.util.List;

/**
 * What an assistant backend returns. {@code found=false} means the backend decided the documents do
 * not support an answer; {@code citations} is empty in that case.
 */
public record Answer(String text, boolean found, double confidence, List<Citation> citations) {

    public static Answer refusal(String refusalText) {
        return new Answer(refusalText, false, 0.0, List.of());
    }
}
