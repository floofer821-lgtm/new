package dev.magicmod.magic.core.session;

import java.util.List;

/**
 * Configurable session phrases. Awakening accepts several phrasings because speech recognisers
 * commonly mishear "hear" as "here".
 */
public record SessionConfig(List<String> awakeningPhrases, String silencePhrase, String forgetPhrase, double minConfidence) {
    public static SessionConfig standard() {
        return new SessionConfig(List.of("hear my will", "here my will"), "silence", "forget", 0.55);
    }
}
