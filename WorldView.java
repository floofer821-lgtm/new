package dev.magicmod.magic.core.resolve;

import java.util.List;
import java.util.Optional;

/**
 * Read-only view of the world from one caster's perspective, captured when an instruction is confirmed
 * (spec 6.1: use the gaze at the time of speaking, not a later camera position).
 * The Minecraft implementation lives in {@code dev.magicmod.magic.mc}; tests use a fake.
 */
public interface WorldView {
    Position casterPosition();

    /** Point slightly in front of the caster at chest height — used when no gaze point is available. */
    Position casterFront();

    /** The block / entity / magical object under the crosshair, if any (within range). */
    Optional<TargetHandle> gazeTarget();

    /** The world point under the crosshair, if any (within range). */
    Optional<Position> gazePoint();

    /**
     * Eligible blocks of a canonical material within a bounded radius, nearest first.
     * Implementations must cap work at {@code max} results and never scan beyond {@code radius}.
     */
    List<TargetHandle> findMaterial(String material, Position center, double radius, int max);
}
