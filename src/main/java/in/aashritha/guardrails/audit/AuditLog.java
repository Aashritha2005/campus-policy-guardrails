package in.aashritha.guardrails.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import in.aashritha.guardrails.Finding;
import in.aashritha.guardrails.GuardrailDecision;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

/**
 * Append-only JSONL record of every decision. Guardrails that cannot be audited are hard to trust:
 * this is what lets someone answer "why was this blocked?" a week later.
 */
public final class AuditLog {

    private final Path path;
    private final ObjectMapper mapper = new ObjectMapper();

    private AuditLog(Path path) {
        this.path = path;
    }

    public static AuditLog toFile(Path path) {
        try {
            Path parent = path.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new AuditLog(path);
    }

    public static AuditLog disabled() {
        return new AuditLog(null);
    }

    public void record(GuardrailDecision decision, String assistantName, long elapsedMillis) {
        if (path == null) {
            return;
        }
        ObjectNode node = mapper.createObjectNode();
        node.put("ts", Instant.now().toString());
        node.put("assistant", assistantName);
        node.put("verdict", decision.verdict().name());
        node.put("maxSeverity", decision.maxSeverity().name());
        node.put("question", decision.question());
        node.put("questionSent", decision.questionSentToAssistant());
        node.put("assistantAnswer", decision.assistantAnswer());
        node.put("finalAnswer", decision.finalAnswer());
        node.put("found", decision.found());
        node.put("quarantinedChunks", decision.quarantinedChunks().size());
        node.put("elapsedMillis", elapsedMillis);
        var findings = node.putArray("findings");
        for (Finding f : decision.findings()) {
            var item = findings.addObject();
            item.put("ruleId", f.ruleId());
            item.put("category", f.category());
            item.put("severity", f.severity().name());
            item.put("stage", f.stage().name());
            item.put("weight", f.weight());
            item.put("message", f.message());
            item.put("evidence", f.evidence());
        }
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            writer.write(mapper.writeValueAsString(node));
            writer.newLine();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
