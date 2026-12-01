package dev.magicmod.magic.core.session;

import dev.magicmod.magic.core.language.Normalizer;

import java.util.ArrayList;
import java.util.List;

/**
 * Listening-state machine for one player (spec 4.2–4.4). Pure logic: the audio layer feeds it
 * {@link Utterance}s; it decides what (if anything) reaches the language interpreter.
 *
 * Guarantees:
 * <ul>
 *   <li>While DORMANT only the awakening phrase is acted on — ordinary conversation never casts.</li>
 *   <li>Partial (non-final) recognition is never executed.</li>
 *   <li>Low-confidence recognition is rejected, never "backfired".</li>
 *   <li>"Silence" stops listening but does NOT release sustained magic.</li>
 * </ul>
 */
public final class CastingSession {

    public enum State { DORMANT, LISTENING }

    public record Utterance(String text, double confidence, boolean isFinal) {
        public static Utterance typed(String text) {
            return new Utterance(text, 1.0, true);
        }
    }

    public enum Kind {
        IGNORED,          // dormant & not the awakening phrase, or empty
        PARTIAL,          // display-only feedback
        LOW_CONFIDENCE,   // rejected safely
        AWAKENED,
        SILENCED,
        FORGET,           // clear references
        CANCELLED,        // emergency key
        INSTRUCTION       // forward `instruction` to the interpreter
    }

    public record Response(Kind kind, String instruction, String feedback) {}

    private final SessionConfig config;
    private final List<List<String>> awakenings = new ArrayList<>();
    private State state = State.DORMANT;

    public CastingSession(SessionConfig config) {
        this.config = config;
        for (String p : config.awakeningPhrases()) awakenings.add(words(p));
    }

    public State state() {
        return state;
    }

    public Response onUtterance(Utterance u) {
        List<String> full = Normalizer.normalize(u.text()); // keeps "," and "." — clause boundaries matter
        List<String> w = words(u.text());
        if (w.isEmpty()) return new Response(Kind.IGNORED, null, "");
        if (!u.isFinal()) return new Response(Kind.PARTIAL, null, u.text());

        // Awakening, optionally followed by an instruction in the same breath ("Hear my will. Raise the earth.")
        int wake = matchPrefix(w);
        if (wake > 0) {
            if (u.confidence() < config.minConfidence())
                return new Response(Kind.LOW_CONFIDENCE, null, "I'm not sure I heard you — say it again.");
            state = State.LISTENING;
            List<String> rest = afterContentWords(full, wake);
            if (rest.isEmpty()) return new Response(Kind.AWAKENED, null, "Your magic awakens.");
            return controlOrInstruction(rest, u.confidence(), true);
        }
        if (state == State.DORMANT) return new Response(Kind.IGNORED, null, "");
        return controlOrInstruction(full, u.confidence(), false);
    }

    private Response controlOrInstruction(List<String> normalised, double confidence, boolean justAwakened) {
        if (confidence < config.minConfidence())
            return new Response(Kind.LOW_CONFIDENCE, null, "I'm not sure I heard you — nothing was cast.");
        String plain = String.join(" ", normalised.stream().filter(x -> !x.equals(",") && !x.equals(".")).toList());
        if (plain.equals(config.silencePhrase())) {
            state = State.DORMANT;
            return new Response(Kind.SILENCED, null, "Your magic quiets. Sustained effects continue.");
        }
        if (plain.equals(config.forgetPhrase())) return new Response(Kind.FORGET, null, "References forgotten.");
        return new Response(Kind.INSTRUCTION, String.join(" ", normalised), justAwakened ? "Your magic awakens." : "");
    }

    /** The normalised words that follow the first {@code n} content words, punctuation preserved. */
    private static List<String> afterContentWords(List<String> full, int n) {
        int seen = 0, i = 0;
        while (i < full.size() && seen < n) {
            String x = full.get(i++);
            if (!x.equals(",") && !x.equals(".")) seen++;
        }
        while (i < full.size() && (full.get(i).equals(",") || full.get(i).equals("."))) i++;
        return full.subList(i, full.size());
    }

    /** Emergency cancellation key (spec 4.2). The engine additionally halts all controlled motion. */
    public Response cancel() {
        state = State.DORMANT;
        return new Response(Kind.CANCELLED, null, "Magic cancelled.");
    }

    private int matchPrefix(List<String> w) {
        for (List<String> a : awakenings) {
            if (w.size() >= a.size() && w.subList(0, a.size()).equals(a)) return a.size();
        }
        return 0;
    }

    private static List<String> words(String s) {
        List<String> out = new ArrayList<>();
        for (String x : Normalizer.normalize(s)) if (!x.equals(",") && !x.equals(".")) out.add(x);
        return out;
    }
}
