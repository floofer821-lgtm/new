package dev.magicmod.magic.core.physics;

/**
 * The caster as seen by the physics this tick: feet position, horizontal facing and gaze point.
 * Player-relative goals ("above me", "behind me") are expressed in this frame so they follow the player.
 *
 * Minecraft yaw convention: 0° faces +Z (south), 90° faces −X (west).
 */
public record CasterFrame(Vec feet, double yawDegrees, Vec gaze, double eyeHeight) {

    public Vec forward() {
        double r = Math.toRadians(yawDegrees);
        return new Vec(-Math.sin(r), 0, Math.cos(r));
    }

    /** The caster's right-hand side. */
    public Vec right() {
        Vec f = forward();
        return new Vec(-f.z(), 0, f.x());
    }

    public Vec eye() {
        return feet.add(0, eyeHeight, 0);
    }

    /** Converts caster-local (right, up, forward) into a world position. */
    public Vec local(Vec offset) {
        return feet.add(right().scale(offset.x())).add(0, offset.y(), 0).add(forward().scale(offset.z()));
    }

    /** Converts a world position into caster-local (right, up, forward). */
    public Vec toLocal(Vec world) {
        Vec d = world.sub(feet);
        return new Vec(d.dot(right()), d.y(), d.dot(forward()));
    }

    /** Forward axis snapped to the nearest cardinal direction (for building on the block grid). */
    public Vec cardinalForward() {
        Vec f = forward();
        return Math.abs(f.x()) > Math.abs(f.z()) ? new Vec(Math.signum(f.x()), 0, 0) : new Vec(0, 0, Math.signum(f.z()) == 0 ? 1 : Math.signum(f.z()));
    }

    public Vec cardinalRight() {
        Vec f = cardinalForward();
        return new Vec(-f.z(), 0, f.x());
    }
}
