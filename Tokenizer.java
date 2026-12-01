package dev.magicmod.magic.core.language;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Stages 3–4: synonym recognition and tokenisation. Greedy longest-match over the lexicon
 * (up to {@link Lexicon#MAX_PHRASE_WORDS} words), with number-word parsing and light morphology.
 */
public final class Tokenizer {
    private static final Map<String, Integer> UNITS = Map.ofEntries(
            Map.entry("zero", 0), Map.entry("one", 1), Map.entry("two", 2), Map.entry("three", 3),
            Map.entry("four", 4), Map.entry("five", 5), Map.entry("six", 6), Map.entry("seven", 7),
            Map.entry("eight", 8), Map.entry("nine", 9), Map.entry("ten", 10), Map.entry("eleven", 11),
            Map.entry("twelve", 12), Map.entry("thirteen", 13), Map.entry("fourteen", 14),
            Map.entry("fifteen", 15), Map.entry("sixteen", 16), Map.entry("seventeen", 17),
            Map.entry("eighteen", 18), Map.entry("nineteen", 19), Map.entry("dozen", 12));
    private static final Map<String, Integer> TENS = Map.of(
            "twenty", 20, "thirty", 30, "forty", 40, "fifty", 50,
            "sixty", 60, "seventy", 70, "eighty", 80, "ninety", 90);

    private final Lexicon lexicon;

    public Tokenizer(Lexicon lexicon) {
        this.lexicon = lexicon;
    }

    public List<Token> tokenize(List<String> words) {
        List<Token> out = new ArrayList<>();
        int i = 0;
        while (i < words.size()) {
            String w = words.get(i);
            if (Normalizer.isBoundary(w)) {
                out.add(Token.boundary(w));
                i++;
                continue;
            }
            // 1. longest multi-word lexicon phrase (2..4 words)
            int matched = 0;
            for (int len = Math.min(Lexicon.MAX_PHRASE_WORDS, words.size() - i); len >= 2; len--) {
                String phrase = String.join(" ", words.subList(i, i + len));
                if (phrase.contains(",") || phrase.contains(".")) continue;
                if (lexicon.contains(phrase)) {
                    out.add(new Token(phrase, lexicon.lookup(phrase), false, false, -1));
                    matched = len;
                    break;
                }
            }
            if (matched > 0) {
                i += matched;
                continue;
            }
            // 2. numbers (digits or number words, including "twenty five", "a hundred")
            int[] num = parseNumber(words, i);
            if (num != null) {
                out.add(Token.number(String.join(" ", words.subList(i, i + num[1])), num[0]));
                i += num[1];
                continue;
            }
            // 3. single word with morphology
            var morph = lexicon.lookupWord(w);
            if (morph.isPresent()) {
                var m = morph.get();
                out.add(new Token(w, lexicon.lookup(m.base()), m.plural(), m.participle(), -1));
            } else {
                out.add(Token.unknown(w));
            }
            i++;
        }
        return out;
    }

    /** @return {value, wordsConsumed} or null. */
    static int[] parseNumber(List<String> words, int start) {
        String w = words.get(start);
        if (w.chars().allMatch(Character::isDigit)) {
            try {
                return new int[]{Integer.parseInt(w), 1};
            } catch (NumberFormatException e) {
                return new int[]{Integer.MAX_VALUE, 1};
            }
        }
        int i = start;
        int value = 0;
        boolean any = false;
        if (w.equals("a") && start + 1 < words.size() && (words.get(start + 1).equals("hundred") || words.get(start + 1).equals("dozen"))) {
            value = words.get(start + 1).equals("hundred") ? 100 : 12;
            return new int[]{value, 2};
        }
        if (i < words.size() && TENS.containsKey(words.get(i))) {
            value += TENS.get(words.get(i));
            i++;
            any = true;
            if (i < words.size() && UNITS.containsKey(words.get(i)) && UNITS.get(words.get(i)) < 10 && UNITS.get(words.get(i)) > 0) {
                value += UNITS.get(words.get(i));
                i++;
            }
        } else if (i < words.size() && UNITS.containsKey(words.get(i))) {
            value += UNITS.get(words.get(i));
            i++;
            any = true;
        }
        if (any && i < words.size() && words.get(i).equals("hundred")) {
            value *= 100;
            i++;
        }
        return any ? new int[]{value, i - start} : null;
    }
}
