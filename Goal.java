package dev.magicmod.magic.core.physics;

/**
 * Where a controlled body is trying to be. A goal is a <em>target for the movement controller</em>, never a teleport.
 *
 * Anchors (spec §6.2 / §10):
 * <ul>
 *   <li>FIXED — a world point captured once ("here", "there", grid cells, relative moves)</li>
 *   <li>CASTER — an offset in the caster's local frame, re-evaluated every tick ("above me", "behind me", "follow me")</li>
 *   <li>GAZE — the caster's current gaze point ("where I look")</li>
 * </ul>
 *
 * @param point   world point for FIXED
 * @param offset  caster-local (right, up, forward) for CASTER, or a vertical lift for GAZE
 * @param speed   manner speed multiplier
 * @param force   manner force multiplier
 */
public record Goal(Anchor anchor, Vec point, Vec offset, double speed, double force, Purpose purpose) {

    public enum Anchor { FIXED, CASTER, GAZE }

    public enum Purpose { MOVE, HOLD, FOLLOW, ARRANGE, BIND, SETTLE }

    public static Goal fixed(Vec point, double speed, double force, Purpose purpose) {
        return new Goal(Anchor.FIXED, point, Vec.ZERO, speed, force, purpose);
    }

    public static Goal caster(Vec localOffset, double speed, double force, Purpose purpose) {
        return new Goal(Anchor.CASTER, null, localOffset, speed, force, purpose);
    }

    public static Goal gaze(double lift, double speed, double force) {
        return new Goal(Anchor.GAZE, null, new Vec(0, lift, 0), speed, force, Purpose.MOVE);
    }

    /** Target world point this tick. A missing caster frame freezes tracking goals in place (returns null). */
    public Vec target(CasterFrame frame) {
        return switch (anchor) {
            case FIXED -> point;
            case CASTER -> frame == null ? null : frame.local(offset);
            case GAZE -> frame == null ? null : (frame.gaze() != null ? frame.gaze() : frame.eye().add(frame.forward().scale(3))).add(offset);
        };
    }

    public Goal withPoint(Vec p) {
        return new Goal(Anchor.FIXED, p, Vec.ZERO, speed, force, purpose);
    }

    public Goal withOffset(Vec o) {
        return new Goal(anchor, point, o, speed, force, purpose);
    }

    public Goal withPurpose(Purpose p) {
        return new Goal(anchor, point, offset, speed, force, p);
    }

    public boolean tracking() {
        return anchor != Anchor.FIXED;
    }
}
