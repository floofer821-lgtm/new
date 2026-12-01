package dev.magicmod.magic.core.language;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stage 2 of the pipeline: lower-case, expand contractions, split punctuation into boundary words.
 * Output is a list of plain words; boundary punctuation is kept as "," or "." words.
 */
public final class Normalizer {
    private static final Map<String, String> CONTRACTIONS = Map.ofEntries(
            Map.entry("i'm", "i am"), Map.entry("im", "i am"),
            Map.entry("don't", "do not"), Map.entry("dont", "do not"),
            Map.entry("can't", "can not"), Map.entry("won't", "will not"),
            Map.entry("it's", "it is"), Map.entry("that's", "that is"),
            Map.entry("there's", "there is"), Map.entry("let's", "let us"),
            Map.entry("i'll", "i will"), Map.entry("you're", "you are"),
            Map.entry("they're", "they are"));

    private Normalizer() {}

    public static List<String> normalize(String raw) {
        String s = raw.toLowerCase(Locale.ROOT)
                .replace('’', '\'')
                .replace('‘', '\'')
                .replace('-', ' ');
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ',' || c == ';' || c == ':') sb.append(" , ");
            else if (c == '.' || c == '!' || c == '?') sb.append(" . ");
            else if (Character.isLetterOrDigit(c) || c == '\'') sb.append(c);
            else sb.append(' ');
        }
        List<String> out = new ArrayList<>();
        for (String w : sb.toString().trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            String expanded = CONTRACTIONS.get(w);
            if (expanded != null) {
                for (String e : expanded.split(" ")) out.add(e);
            } else {
                String stripped = w.replace("'", "");
                if (!stripped.isEmpty()) out.add(stripped);
            }
        }
        // collapse duplicate boundaries and strip leading/trailing boundaries
        List<String> clean = new ArrayList<>();
        for (String w : out) {
            boolean boundary = w.equals(",") || w.equals(".");
            if (boundary && (clean.isEmpty() || isBoundary(clean.get(clean.size() - 1)))) {
                if (!clean.isEmpty() && w.equals(".")) clean.set(clean.size() - 1, ".");
                continue;
            }
            clean.add(w);
        }
        while (!clean.isEmpty() && isBoundary(clean.get(clean.size() - 1))) clean.remove(clean.size() - 1);
        return clean;
    }

    static boolean isBoundary(String w) {
        return w.equals(",") || w.equals(".");
    }

    /** Normalise a vocabulary phrase into single-space separated words. */
    public static String collapse(String phrase) {
        return String.join(" ", normalize(phrase)).replace(" , ", " ").replace(" . ", " ").strip();
    }
}
