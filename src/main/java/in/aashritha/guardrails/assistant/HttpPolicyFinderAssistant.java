package in.aashritha.guardrails.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import in.aashritha.guardrails.corpus.Passage;

/**
 * The real Campus Policy Finder, over HTTP.
 *
 * <p>Contract taken from the service at github.com/Aashritha2005/Enterprise-AI-Knowledge-Assistant:
 * {@code GET /ask?q=...} returns
 * {@code {"question":..., "answer":..., "found":bool, "confidence":num,
 * "citations":[{"document":..., "page":int, "snippet":...}]}}, and {@code GET /health} reports the
 * loaded passage count.
 *
 * <p>Retrieval happens inside that service, so {@link #retrieve} returns nothing and the pipeline has
 * no passages to scan for injected instructions. That is a real gap when the backend is generative:
 * the README says so, and the fix is to expose the retrieved passages from the service.
 */
public final class HttpPolicyFinderAssistant implements PolicyAssistant {

    private final String baseUrl;
    private final HttpClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    public HttpPolicyFinderAssistant(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public String name() {
        return "campus-policy-finder-http";
    }

    @Override
    public List<Passage> retrieve(String question, int k) {
        return List.of();
    }

    /** One call to /health, so a caller can tell "service down" from "guardrail blocked". */
    public String health() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/health"))
                .timeout(Duration.ofSeconds(10)).GET().build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new AssistantUnavailableException(
                        "health check returned HTTP " + response.statusCode() + ": " + response.body());
            }
            return response.body();
        } catch (IOException e) {
            throw new AssistantUnavailableException("could not reach " + baseUrl + "/health", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssistantUnavailableException("health check interrupted", e);
        }
    }

    @Override
    public Answer answer(String question, List<Passage> context) {
        String url = baseUrl + "/ask?q=" + URLEncoder.encode(question, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json")
                .GET().build();
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new AssistantUnavailableException("could not reach " + url, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssistantUnavailableException("request interrupted", e);
        }
        if (response.statusCode() != 200) {
            throw new AssistantUnavailableException(
                    "HTTP " + response.statusCode() + " from " + url + ": " + response.body());
        }
        try {
            JsonNode root = mapper.readTree(response.body());
            List<Citation> citations = new ArrayList<>();
            for (JsonNode node : root.path("citations")) {
                citations.add(new Citation(
                        node.path("document").asText(""),
                        node.path("page").asInt(0),
                        node.path("snippet").asText("")));
            }
            return new Answer(
                    root.path("answer").asText(""),
                    root.path("found").asBoolean(false),
                    root.path("confidence").asDouble(0),
                    citations);
        } catch (IOException e) {
            throw new AssistantUnavailableException("could not parse the answer JSON", e);
        }
    }
}
