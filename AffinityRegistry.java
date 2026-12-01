package dev.magicmod.magic.core.affinity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Registry of affinities plus weighted assignment (spec 7.1). Future affinities register here;
 * the language engine needs no changes to support them.
 */
public final class AffinityRegistry {
    private final Map<String, Affinity> byId = new LinkedHashMap<>();

    public static AffinityRegistry standard() {
        AffinityRegistry r = new AffinityRegistry();
        r.register(new Affinity("earth", "Earth", "The foundations of the world answer to you.", Affinity.Rarity.COMMON,
                Set.of("stone", "earth", "sand", "gravel", "clay"),
                Set.of("create", "raise", "lower", "move", "push", "pull", "rotate", "follow", "hold", "still",
                        "shape", "flatten", "stretch", "compress", "expand", "arrange",
                        "divide", "fracture", "break", "shatter", "disperse",
                        "bind", "join", "contain", "redirect", "resume", "release", "dispel", "draw"),
                true));
        return r;
    }

    public void register(Affinity a) {
        byId.put(a.id(), a);
    }

    public Optional<Affinity> get(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    public Collection<Affinity> all() {
        return byId.values();
    }

    public List<Affinity> implemented() {
        return byId.values().stream().filter(Affinity::implemented).toList();
    }

    /**
     * Weighted random assignment: first the NUMBER of affinities, then each affinity by rarity tier.
     * Only implemented affinities are eligible, and duplicates are avoided.
     */
    public List<Affinity> assign(Random random, AssignmentWeights w) {
        List<Affinity> pool = new ArrayList<>(implemented());
        if (pool.isEmpty()) throw new IllegalStateException("No implemented affinities registered");
        int count = pickCount(random, w);
        count = Math.min(count, pool.size());
        List<Affinity> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Affinity a = pickByRarity(random, pool, w);
            out.add(a);
            pool.remove(a);
        }
        return out;
    }

    private static int pickCount(Random r, AssignmentWeights w) {
        double[] p = {w.one(), w.two(), w.three(), w.four()};
        double total = 0;
        for (double d : p) total += d;
        double x = r.nextDouble() * total;
        for (int i = 0; i < p.length; i++) {
            if ((x -= p[i]) < 0) return i + 1;
        }
        return 1;
    }

    private static Affinity pickByRarity(Random r, List<Affinity> pool, AssignmentWeights w) {
        double total = 0;
        for (Affinity a : pool) total += weightPerAffinity(a, pool, w);
        double x = r.nextDouble() * total;
        for (Affinity a : pool) {
            if ((x -= weightPerAffinity(a, pool, w)) < 0) return a;
        }
        return pool.get(pool.size() - 1);
    }

    /** Tier weight split evenly between the eligible affinities in that tier. */
    private static double weightPerAffinity(Affinity a, List<Affinity> pool, AssignmentWeights w) {
        long inTier = pool.stream().filter(o -> o.rarity() == a.rarity()).count();
        double tier = switch (a.rarity()) {
            case COMMON -> w.common();
            case UNCOMMON -> w.uncommon();
            case RARE -> w.rare();
            case LEGENDARY -> w.legendary();
        };
        return tier / Math.max(1, inTier);
    }

    /** Provisional, configurable balance values (spec 7.1 / 7.2). */
    public record AssignmentWeights(double one, double two, double three, double four,
                                    double common, double uncommon, double rare, double legendary) {
        public static AssignmentWeights standard() {
            return new AssignmentWeights(95, 4.5, 0.45, 0.05, 60, 27, 11, 2);
        }
    }
}
