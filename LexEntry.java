package dev.magicmod.magic.core.language;

import java.util.Map;

/**
 * One meaning of a word or phrase: its grammatical class, the canonical concept it maps to,
 * and optional attributes (e.g. manner multipliers, quantity count, material kind).
 */
public record LexEntry(WordClass wordClass, String canonical, Map<String, String> attrs) {

    public String attr(String key, String fallback) {
        return attrs.getOrDefault(key, fallback);
    }

    public double attrDouble(String key, double fallback) {
        String v = attrs.get(key);
        return v == null ? fallback : Double.parseDouble(v);
    }

    @Override
    public String toString() {
        return wordClass + ":" + canonical + (attrs.isEmpty() ? "" : attrs);
    }
}
