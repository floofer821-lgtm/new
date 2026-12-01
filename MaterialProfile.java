package dev.magicmod.magic.core.physics;

import java.util.Map;

/**
 * How a material feels when moved by magic (spec §7.2). Heavier materials accelerate more slowly
 * under the same magical force; granular materials shed more debris.
 *
 * @param mass      relative mass (stone = 1.0)
 * @param debris    particle multiplier while moving/detaching (sand & gravel shed more)
 * @param drift     hover-drift multiplier (light materials wobble more)
 * @param granular  true for sand/gravel — affects particles and sounds
 */
public record MaterialProfile(String material, double mass, double debris, double drift, boolean granular) {

    private static final Map<String, MaterialProfile> BY_MATERIAL = Map.of(
            "earth", new MaterialProfile("earth", 0.7, 1.0, 1.25, false),
            "stone", new MaterialProfile("stone", 1.0, 0.6, 1.0, false),
            "sand", new MaterialProfile("sand", 0.8, 1.8, 1.15, true),
            "gravel", new MaterialProfile("gravel", 0.95, 1.6, 1.05, true),
            "clay", new MaterialProfile("clay", 0.9, 0.7, 1.1, false),
            "iron", new MaterialProfile("iron", 2.5, 0.3, 0.6, false),
            "gold", new MaterialProfile("gold", 3.0, 0.3, 0.6, false),
            "diamond", new MaterialProfile("diamond", 1.6, 0.2, 0.8, false));

    /** Block-specific overrides on top of the material (e.g. deepslate is denser than ordinary stone). */
    private static final Map<String, Double> BLOCK_MASS = Map.of(
            "deepslate", 1.35, "cobbled_deepslate", 1.35, "tuff", 1.1, "basalt", 1.2, "blackstone", 1.2,
            "grass_block", 0.65, "coarse_dirt", 0.72, "rooted_dirt", 0.75, "mud", 0.85);

    public static MaterialProfile of(String material) {
        return BY_MATERIAL.getOrDefault(material, new MaterialProfile(material, 1.0, 0.8, 1.0, false));
    }

    /** @param blockPath registry path of the block, e.g. "deepslate" (may be null) */
    public static MaterialProfile of(String material, String blockPath) {
        MaterialProfile base = of(material);
        Double m = blockPath == null ? null : BLOCK_MASS.get(blockPath);
        return m == null ? base : new MaterialProfile(material, m, base.debris(), base.drift() / Math.sqrt(m / base.mass()), base.granular());
    }

    public static double massOf(String material) {
        return of(material).mass();
    }
}
