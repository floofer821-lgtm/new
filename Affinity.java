package dev.magicmod.magic.core.affinity;

import java.util.Set;

/**
 * An innate magical affinity: the properties of reality a mage can manipulate (spec 7).
 * NOT a spell list — it is a set of permissions over materials and fundamental operations.
 *
 * @param implemented only implemented affinities may be assigned to players (spec 7.2: no unusable placeholders)
 */
public record Affinity(String id, String displayName, String revelation, Rarity rarity,
                       Set<String> materials, Set<String> operations, boolean implemented) {

    public enum Rarity { COMMON, UNCOMMON, RARE, LEGENDARY }

    public boolean permitsOperation(String op) {
        return operations.contains(op);
    }

    public boolean permitsMaterial(String material) {
        return material != null && materials.contains(material);
    }
}
