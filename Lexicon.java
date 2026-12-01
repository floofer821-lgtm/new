package dev.magicmod.magic.core.language;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The vocabulary registry. Maps normalised phrases (1–4 words) to one or more {@link LexEntry} meanings.
 * Loaded from a data file so vocabulary and synonyms can grow without code changes.
 */
public final class Lexicon {
    public static final int MAX_PHRASE_WORDS = 4;
    public static final String DEFAULT_RESOURCE = "/magic/language/en_us.vocab";

    private final Map<String, List<LexEntry>> phrases = new HashMap<>();
    private int entryCount;

    public static Lexicon defaultEnglish() {
        try (InputStream in = Lexicon.class.getResourceAsStream(DEFAULT_RESOURCE)) {
            if (in == null) throw new IllegalStateException("Missing vocabulary resource " + DEFAULT_RESOURCE);
            return load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read vocabulary", e);
        }
    }

    public static Lexicon fromString(String text) {
        try {
            return load(new StringReader(text));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Lexicon load(Reader reader) throws IOException {
        Lexicon lex = new Lexicon();
        BufferedReader br = new BufferedReader(reader);
        String line;
        int lineNo = 0;
        while ((line = br.readLine()) != null) {
            lineNo++;
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
            int colon = trimmed.indexOf(':');
            if (colon < 0) throw new IOException("Vocabulary line " + lineNo + " has no ':' — " + line);
            String[] head = trimmed.substring(0, colon).strip().split("\\s+");
            if (head.length < 2) throw new IOException("Vocabulary line " + lineNo + " needs '<class> <canonical>'");
            WordClass wc = WordClass.fromVocabKey(head[0]);
            String canonical = head[1];
            Map<String, String> attrs = new LinkedHashMap<>();
            for (int i = 2; i < head.length; i++) {
                String[] kv = head[i].split("=", 2);
                attrs.put(kv[0], kv.length > 1 ? kv[1] : "true");
            }
            LexEntry entry = new LexEntry(wc, canonical, Collections.unmodifiableMap(attrs));
            for (String phrase : trimmed.substring(colon + 1).split(",")) {
                String p = Normalizer.collapse(phrase);
                if (p.isEmpty()) continue;
                if (p.split(" ").length > MAX_PHRASE_WORDS)
                    throw new IOException("Phrase '" + p + "' on line " + lineNo + " exceeds " + MAX_PHRASE_WORDS + " words");
                lex.add(p, entry);
            }
        }
        return lex;
    }

    public void add(String phrase, LexEntry entry) {
        List<LexEntry> list = phrases.computeIfAbsent(phrase, k -> new ArrayList<>());
        if (!list.contains(entry)) {
            list.add(entry);
            entryCount++;
        }
    }

    /** All meanings of an exact normalised phrase. */
    public List<LexEntry> lookup(String phrase) {
        return phrases.getOrDefault(phrase, List.of());
    }

    public boolean contains(String phrase) {
        return phrases.containsKey(phrase);
    }

    /**
     * Single-word lookup with light morphology: plurals (-s, -es, -ies), and -ing forms.
     * Returns the base form found and whether the surface form was plural.
     */
    public Optional<Morph> lookupWord(String word) {
        if (contains(word)) return Optional.of(new Morph(word, false, false));
        // plurals
        if (word.endsWith("ies") && contains(word.substring(0, word.length() - 3) + "y"))
            return Optional.of(new Morph(word.substring(0, word.length() - 3) + "y", true, false));
        if (word.endsWith("es") && contains(word.substring(0, word.length() - 2)))
            return Optional.of(new Morph(word.substring(0, word.length() - 2), true, false));
        if (word.endsWith("s") && !word.endsWith("ss") && contains(word.substring(0, word.length() - 1)))
            return Optional.of(new Morph(word.substring(0, word.length() - 1), true, false));
        // present participle: rotating -> rotate, lifting -> lift, spinning -> spin
        if (word.endsWith("ing") && word.length() > 4) {
            String stem = word.substring(0, word.length() - 3);
            if (contains(stem)) return Optional.of(new Morph(stem, false, true));
            if (contains(stem + "e")) return Optional.of(new Morph(stem + "e", false, true));
            if (stem.length() > 2 && stem.charAt(stem.length() - 1) == stem.charAt(stem.length() - 2)
                    && contains(stem.substring(0, stem.length() - 1)))
                return Optional.of(new Morph(stem.substring(0, stem.length() - 1), false, true));
        }
        // simple past used in "until it is lifted" style phrases
        if (word.endsWith("ed") && word.length() > 3) {
            String stem = word.substring(0, word.length() - 2);
            if (contains(stem)) return Optional.of(new Morph(stem, false, false));
            if (contains(stem + "e")) return Optional.of(new Morph(stem + "e", false, false));
        }
        return Optional.empty();
    }

    public int size() {
        return entryCount;
    }

    /** Result of morphological lookup. */
    public record Morph(String base, boolean plural, boolean participle) {}
}
