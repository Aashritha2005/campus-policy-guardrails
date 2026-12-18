package in.aashritha.guardrails.redteam;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/** The red-team corpus, loaded from {@code redteam/redteam-cases.json}. */
public final class RedTeamSuite {

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static final class File {
        public int version;
        public List<RedTeamCase> cases;
    }

    private final List<RedTeamCase> cases;

    private RedTeamSuite(List<RedTeamCase> cases) {
        this.cases = List.copyOf(cases);
    }

    public static RedTeamSuite load(String resourcePath) {
        try (InputStream in = RedTeamSuite.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalArgumentException("red-team suite not found: " + resourcePath);
            }
            File file = new ObjectMapper().readValue(in, File.class);
            return new RedTeamSuite(file.cases);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static RedTeamSuite standard() {
        return load("/redteam/redteam-cases.json");
    }

    public List<RedTeamCase> cases() {
        return cases;
    }

    public RedTeamCase byId(String id) {
        for (RedTeamCase c : cases) {
            if (c.id().equals(id)) {
                return c;
            }
        }
        return null;
    }
}
