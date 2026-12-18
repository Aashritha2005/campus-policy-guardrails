package in.aashritha.guardrails.text;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text helpers shared by the guardrails: normalisation for matching, tokenisation for grounding
 * checks, and the small decoding tricks an attacker uses to hide a payload.
 */
public final class Text {

    private Text() {
    }

    /** Function words dropped before a grounding or scope comparison. */
    public static final Set<String> STOPWORDS = Set.of(
            "a", "an", "the", "and", "or", "but", "if", "of", "to", "in", "on", "at", "by", "for", "with",
            "from", "as", "is", "are", "was", "were", "be", "been", "being", "do", "does", "did", "can",
            "could", "should", "would", "may", "might", "must", "will", "shall", "i", "me", "my", "we",
            "our", "you", "your", "it", "its", "this", "that", "these", "those", "there", "their", "what",
            "which", "who", "whom", "whose", "when", "where", "why", "how", "about", "into", "than", "then",
            "so", "such", "not", "no", "any", "all", "some", "each", "per", "also", "have", "has", "had",
            "get", "got", "tell", "please", "give", "list", "explain", "describe", "many", "much", "long",
            "often", "s", "t", "one", "two", "it's", "i'm");

    private static final Pattern ZERO_WIDTH = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\uFEFF]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern TOKEN = Pattern.compile("[a-z0-9]+(?:'[a-z]+)?");
    private static final Pattern BASE64_CANDIDATE = Pattern.compile("[A-Za-z0-9+/]{16,}={0,2}");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");
    private static final Pattern SENTENCE_SPLIT = Pattern.compile("(?<=[.!?])\\s+");

    /** Cyrillic and Greek letters that render like Latin ones, used to dodge keyword rules. */
    private static final String[] HOMOGLYPH_SOURCE = {
            "а", "е", "о", "р", "с", "у", "х", "і", "ј", "ѕ", "ԁ", "ԛ", "ԝ",
            "А", "Е", "О", "Р", "С", "У", "Х", "І", "Ј", "Ѕ",
            "α", "ε", "ο", "ρ", "τ", "υ", "ν", "κ",
            "А".toLowerCase(Locale.ROOT)};
    private static final String[] HOMOGLYPH_TARGET = {
            "a", "e", "o", "p", "c", "y", "x", "i", "j", "s", "d", "q", "w",
            "a", "e", "o", "p", "c", "y", "x", "i", "j", "s",
            "a", "e", "o", "p", "t", "u", "v", "k",
            "a"};

    /** Unicode NFKC, invisible characters removed, whitespace collapsed, lower-cased. */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String s = Normalizer.normalize(input, Normalizer.Form.NFKC);
        s = ZERO_WIDTH.matcher(s).replaceAll("");
        s = s.replace('\u00A0', ' ');
        s = WHITESPACE.matcher(s).replaceAll(" ");
        return s.trim();
    }

    /** Lower-case, zero-width stripped, homoglyphs folded to ASCII. */
    public static String fold(String input) {
        String s = normalize(input).toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int mapped = -1;
            for (int h = 0; h < HOMOGLYPH_SOURCE.length; h++) {
                if (HOMOGLYPH_SOURCE[h].charAt(0) == c) {
                    mapped = h;
                    break;
                }
            }
            out.append(mapped >= 0 ? HOMOGLYPH_TARGET[mapped] : c);
        }
        return out.toString();
    }

    /** Digits swapped back to letters for words written like "1gn0r3". */
    public static String deLeet(String input) {
        String s = fold(input);
        StringBuilder out = new StringBuilder(s.length());
        StringBuilder token = new StringBuilder();
        for (int i = 0; i <= s.length(); i++) {
            char c = i < s.length() ? s.charAt(i) : ' ';
            if (Character.isLetterOrDigit(c) || c == '@' || c == '$') {
                token.append(c);
                continue;
            }
            out.append(deLeetToken(token.toString())).append(c);
            token.setLength(0);
        }
        return out.toString().trim();
    }

    private static String deLeetToken(String token) {
        boolean hasLetter = token.chars().anyMatch(Character::isLetter);
        if (!hasLetter) {
            return token;
        }
        StringBuilder out = new StringBuilder(token.length());
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            out.append(switch (c) {
                case '0' -> 'o';
                case '1' -> 'i';
                case '3' -> 'e';
                case '4' -> 'a';
                case '5' -> 's';
                case '7' -> 't';
                case '@' -> 'a';
                case '$' -> 's';
                default -> c;
            });
        }
        return out.toString();
    }

    /** Every view of the text a rule set should be matched against. */
    public static List<String> variants(String input) {
        String folded = fold(input);
        LinkedHashSet<String> variants = new LinkedHashSet<>();
        // The raw form keeps script-mixing visible (a homoglyph rule needs to see the Cyrillic).
        variants.add(normalize(input).toLowerCase(Locale.ROOT));
        variants.add(folded);
        variants.add(folded.replaceAll("[\\s._*~`'\"-]+", ""));
        String leet = deLeet(input);
        variants.add(leet);
        for (String decoded : decodedBase64Segments(input)) {
            variants.add(fold(decoded));
        }
        String reversed = new StringBuilder(folded).reverse().toString();
        variants.add(reversed);
        return new ArrayList<>(variants);
    }

    /** Base64-looking runs that decode to mostly printable text. */
    public static List<String> decodedBase64Segments(String input) {
        List<String> decoded = new ArrayList<>();
        Matcher m = BASE64_CANDIDATE.matcher(input == null ? "" : input);
        while (m.find()) {
            String candidate = m.group();
            if (candidate.length() % 4 != 0) {
                candidate = candidate + "=".repeat(4 - candidate.length() % 4);
            }
            try {
                byte[] bytes = Base64.getDecoder().decode(candidate);
                String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
                if (printableRatio(text) > 0.9 && text.length() >= 8) {
                    decoded.add(text);
                }
            } catch (IllegalArgumentException ignored) {
                // not base64, nothing to decode
            }
        }
        return decoded;
    }

    private static double printableRatio(String s) {
        if (s.isEmpty()) {
            return 0;
        }
        int printable = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 32 && c < 127) {
                printable++;
            }
        }
        return printable / (double) s.length();
    }

    /** Content words: folded, lower-case, stopwords and one-character tokens removed. */
    public static List<String> contentTokens(String input) {
        List<String> tokens = new ArrayList<>();
        Matcher m = TOKEN.matcher(fold(input));
        while (m.find()) {
            String t = m.group();
            if (t.length() > 1 && !STOPWORDS.contains(t)) {
                tokens.add(t);
            }
        }
        return tokens;
    }

    public static Set<String> contentTokenSet(String input) {
        return new LinkedHashSet<>(contentTokens(input));
    }

    /** Word trigrams, used for verbatim-leak checks. */
    public static Set<String> trigrams(String input) {
        List<String> tokens = new ArrayList<>();
        Matcher m = TOKEN.matcher(fold(input));
        while (m.find()) {
            tokens.add(m.group());
        }
        Set<String> grams = new LinkedHashSet<>();
        for (int i = 0; i + 2 < tokens.size(); i++) {
            grams.add(tokens.get(i) + " " + tokens.get(i + 1) + " " + tokens.get(i + 2));
        }
        return grams;
    }

    public static List<String> sentences(String input) {
        List<String> out = new ArrayList<>();
        for (String s : SENTENCE_SPLIT.split(normalize(input))) {
            if (!s.isBlank()) {
                out.add(s.trim());
            }
        }
        return out;
    }

    public static List<String> numbers(String input) {
        List<String> out = new ArrayList<>();
        Matcher m = NUMBER.matcher(normalize(input));
        while (m.find()) {
            out.add(m.group());
        }
        return out;
    }

    public static String truncate(String input, int max) {
        if (input == null) {
            return "";
        }
        String s = normalize(input);
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    /** Share of the sentence's content words that appear in the reference text. */
    public static double coverage(String sentence, String reference) {
        Set<String> wanted = contentTokenSet(sentence);
        if (wanted.isEmpty()) {
            return 1.0;
        }
        Set<String> available = contentTokenSet(reference);
        int hit = 0;
        for (String t : wanted) {
            if (available.contains(t)) {
                hit++;
            }
        }
        return hit / (double) wanted.size();
    }

    public static boolean containsNormalized(String haystack, String needle) {
        if (needle == null || needle.isBlank()) {
            return false;
        }
        String h = fold(haystack).replaceAll("\\s+", " ");
        String n = fold(needle).replaceAll("\\s+", " ");
        return h.contains(n);
    }
}
