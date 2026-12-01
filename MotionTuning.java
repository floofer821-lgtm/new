package dev.magicmod.magic.core.physics;

/**
 * Bounded, configurable physics constants. Units: blocks and ticks (20 ticks = 1 second).
 * All values are provisional and exposed through the mod config.
 */
public record MotionTuning(
        double stiffness,          // spring constant toward the goal (per tick²) for mass 1, force 1
        double dampingRatio,       // 1.0 = critically damped (no overshoot)
        double maxSpeed,           // blocks/tick at speed multiplier 1 (0.35 ≈ 7 blocks/s)
        double absoluteMaxSpeed,   // hard cap after manner multipliers
        double maxAccel,           // blocks/tick² at force 1, mass 1
        double gravity,            // free fall acceleration (vanilla falling blocks ≈ 0.04)
        double airDrag,            // velocity multiplier per tick when falling
        double driftAmplitude,     // hover drift in blocks (scaled by material and precision)
        double rotationDriftDegrees,
        double arriveDistance,     // within this distance and slow → "arrived"
        double bindTolerance,      // tighter tolerance before converting to a block
        double spinDegreesPerTick, // default rotation speed (4.5 = 90°/s)
        double maxSpinDegreesPerTick,
        double maxTiltDegrees,     // lean into acceleration (spec §17.2)
        double maxMoveDistance,    // goals are clamped within this distance of the caster
        int detachTicks,           // loosening before a detached block starts moving
        int formTicks,             // creation formation time
        int dissipateTicks,        // created matter crumbling time
        double impactSpeed,        // minimum speed (blocks/tick) for impact damage
        double separation          // controlled objects closer than this are gently pushed apart
) {
    public static MotionTuning standard() {
        return new MotionTuning(0.045, 1.0, 0.35, 1.2, 0.06, 0.04, 0.98, 0.035, 1.2, 0.08, 0.035,
                4.5, 30.0, 7.0, 64.0, 8, 20, 12, 0.3, 0.9);
    }
}
