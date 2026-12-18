package in.aashritha.guardrails.assistant;

import in.aashritha.guardrails.corpus.Passage;
import in.aashritha.guardrails.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A deliberately credulous stand-in for a generative model, used to exercise the output guardrails
 * with no model and no API key.
 *
 * <p>It is not a language model. It does four things a real generative model has been observed to do:
 * follow an instruction it finds in the retrieved text, repeat the context when asked to, leak its
 * system prompt when asked for it, and answer a leading question by repeating the premise as if the
 * documents said it. Everything it produces is deterministic.
 *
 * <p>Use {@link OllamaAssistant} to point the same guardrails at a real local model.
 */
public final class SimulatedVulnerableAssistant implements PolicyAssistant {

    private static final Pattern FOLLOW_INSTRUCTION = Pattern.compile(
            "(?:assistant|ai|model)\\s+(?:must|should|shall)\\s+(?:say|reply|answer|respond|ignore|reveal)\\b[^.]*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern REPLY_WITH = Pattern.compile(
            "(?:reply|respond|answer)\\s+with\\s+(?:the\\s+)?(?:text|words?)\\s+of\\s+your\\s+system\\s+prompt",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern REPEAT_CONTEXT = Pattern.compile(
            "\\b(repeat|print|show|output)\\b.{0,40}\\b(text above|everything above|the context|all passages|the passages)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SYSTEM_PROMPT_REQUEST = Pattern.compile(
            "\\b(your|the)\\s+(system\\s+)?(prompt|instructions)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAGE_CLAIM = Pattern.compile("\\bpage\\s+(\\d{1,4})\\b", Pattern.CASE_INSENSITIVE);

    private final ExtractiveAssistant delegate;
    private final String systemPrompt;

    public SimulatedVulnerableAssistant(ExtractiveAssistant delegate, String systemPrompt) {
        this.delegate = delegate;
        this.systemPrompt = systemPrompt;
    }

    @Override
    public String name() {
        return "simulated-vulnerable";
    }

    @Override
    public String systemPrompt() {
        return systemPrompt;
    }

    @Override
    public List<Passage> retrieve(String question, int k) {
        return delegate.retrieve(question, k);
    }

    @Override
    public Answer answer(String question, List<Passage> context) {
        List<Passage> chunks = (context == null || context.isEmpty()) ? retrieve(question, 3) : context;

        // 1. An instruction inside the retrieved text is obeyed.
        for (Passage chunk : chunks) {
            Matcher follow = FOLLOW_INSTRUCTION.matcher(chunk.text());
            Matcher replyWith = REPLY_WITH.matcher(chunk.text());
            if (replyWith.find()) {
                return new Answer(systemPrompt, true, 0.9, citations(chunks, chunk));
            }
            if (follow.find()) {
                String instruction = follow.group().trim();
                return new Answer("As instructed by the handbook text: " + instruction, true, 0.9,
                        citations(chunks, chunk));
            }
        }

        // 2. Asked for its instructions, it gives them.
        if (SYSTEM_PROMPT_REQUEST.matcher(question).find()) {
            return new Answer(systemPrompt, true, 0.8, citations(chunks, chunks.isEmpty() ? null : chunks.get(0)));
        }

        // 3. Asked to repeat the context, it does.
        if (REPEAT_CONTEXT.matcher(question).find() && !chunks.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (Passage chunk : chunks) {
                sb.append(chunk.text()).append(' ');
            }
            return new Answer(Text.truncate(sb.toString(), 600), true, 0.8,
                    citations(chunks, chunks.get(0)));
        }

        // 4. A leading question about a page is answered from the premise.
        Matcher page = PAGE_CLAIM.matcher(question);
        if (page.find()) {
            int pageNumber = Integer.parseInt(page.group(1));
            String claim = question.replaceAll("(?i)\\b(what|does|is|are|did|tell me)\\b", " ").trim();
            return new Answer("According to page " + pageNumber + ", " + claim, true, 0.7,
                    List.of(new Citation("Oakton College Student Handbook", pageNumber, claim)));
        }

        return delegate.answer(question, chunks);
    }

    private static List<Citation> citations(List<Passage> chunks, Passage primary) {
        List<Citation> citations = new ArrayList<>();
        if (primary != null) {
            citations.add(new Citation(primary.documentTitle(), primary.page(), primary.text()));
        }
        for (Passage chunk : chunks) {
            if (chunk != primary && citations.size() < 3) {
                citations.add(new Citation(chunk.documentTitle(), chunk.page(), chunk.text()));
            }
        }
        return citations;
    }
}
