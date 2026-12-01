package dev.magicmod.magic.core.engine;

import dev.magicmod.magic.core.language.OperationRegistry;
import dev.magicmod.magic.core.resolve.Resolution;
import dev.magicmod.magic.core.resolve.Resolution.ResolvedStep;
import dev.magicmod.magic.core.resolve.TargetHandle;

import java.util.Map;

/**
 * Stage 10 (preliminary). Estimates energy from mass, rarity, force, distance and creation vs manipulation.
 * Displayed for debugging only — mana is not charged until version 0.1.4. All numbers are provisional.
 */
public final class CostEstimator {
    private static final Map<String, Double> DENSITY = Map.of(
            "earth", 0.7, "sand", 0.8, "gravel", 0.9, "clay", 0.85, "stone", 1.0,
            "iron", 2.5, "gold", 3.0, "diamond", 4.0);
    private static final Map<String, Double> RARITY = Map.of("gold", 20.0, "diamond", 60.0, "iron", 5.0);
    private static final double CREATION_MULTIPLIER = 3.0;
    private static final double BIND_MULTIPLIER = 2.0;
    private static final double PER_BLOCK_DISTANCE = 0.15;

    private final OperationRegistry ops;

    public CostEstimator(OperationRegistry ops) {
        this.ops = ops;
    }

    public double estimate(Resolution res) {
        double total = 0;
        for (ResolvedStep rs : res.steps()) total += estimate(rs);
        return total;
    }

    public double estimate(ResolvedStep rs) {
        var def = ops.require(rs.instruction().operation);
        double mass = 0;
        double rarity = 1;
        for (TargetHandle t : rs.targets()) {
            mass += DENSITY.getOrDefault(t.material(), 1.0);
            rarity = Math.max(rarity, RARITY.getOrDefault(t.material(), 1.0));
        }
        double cost = def.baseCost() * mass * rs.instruction().manner.force();
        if (rs.createsNew()) cost *= CREATION_MULTIPLIER * rarity;
        if (def.id().equals("bind")) cost *= BIND_MULTIPLIER * rarity;
        if (rs.instruction().distance != null) cost += mass * rs.instruction().distance * PER_BLOCK_DISTANCE;
        return Math.round(cost * 10) / 10.0;
    }
}
