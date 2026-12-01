package dev.magicmod.magic.core.resolve;

/** Bounded-processing limits (spec 18). All configurable. */
public record Limits(int maxTargetsPerInstruction, int maxControlledObjects, double selectionRadius,
                     double maxRange, int maxStepsPerUtterance) {
    public static Limits standard() {
        return new Limits(16, 32, 6.0, 48.0, 8);
    }
}
