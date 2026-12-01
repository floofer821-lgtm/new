package dev.magicmod.magic.core.language;

import java.util.List;
import java.util.Optional;

/**
 * A recognised unit of speech: one word or a multi-word phrase, with every meaning it may carry.
 * The parser chooses between meanings using grammatical context.
 */
public record Token(String text, List<LexEntry> meanings, boolean plural, boolean participle, int number) {

    public static Token boundary(String text) {
        return new Token(text, List.of(new LexEntry(WordClass.BOUNDARY, text, java.util.Map.of())), false, false, -1);
    }

    public static Token unknown(String text) {
        return new Token(text, List.of(), false, false, -1);
    }

    public static Token number(String text, int value) {
        return new Token(text, List.of(new LexEntry(WordClass.NUMBER, Integer.toString(value), java.util.Map.of())),
                false, false, value);
    }

    public boolean is(WordClass wc) {
        for (LexEntry e : meanings) if (e.wordClass() == wc) return true;
        return false;
    }

    public Optional<LexEntry> as(WordClass wc) {
        for (LexEntry e : meanings) if (e.wordClass() == wc) return Optional.of(e);
        return Optional.empty();
    }

    public LexEntry primary() {
        return meanings.isEmpty() ? new LexEntry(WordClass.UNKNOWN, text, java.util.Map.of()) : meanings.get(0);
    }

    public WordClass primaryClass() {
        return primary().wordClass();
    }

    public boolean isUnknown() {
        return meanings.isEmpty();
    }

    @Override
    public String toString() {
        if (isUnknown()) return "?" + text;
        StringBuilder sb = new StringBuilder("[").append(text).append(" → ");
        for (int i = 0; i < meanings.size(); i++) {
            if (i > 0) sb.append(" | ");
            LexEntry e = meanings.get(i);
            sb.append(e.wordClass().name().toLowerCase()).append(':').append(e.canonical());
        }
        if (plural) sb.append(" pl");
        if (participle) sb.append(" -ing");
        return sb.append(']').toString();
    }
}
