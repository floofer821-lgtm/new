package dev.magicmod.magic.core.animation;

import dev.magicmod.magic.core.execution.Task;
import dev.magicmod.magic.core.physics.CasterFrame;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.physics.Vec;

import java.util.List;

/**
 * Chooses the caster's pose from what their magic is doing (spec §18). Independent of physics and rendering:
 * it reads task and body state and outputs a {@link Pose}. Any renderer (vanilla model hook, Epic Fight
 * compatibility module, first-person arms) consumes the same output.
 *
 * Selection is by active fundamental operation, never by sentence.
 */
public final class AnimationSelector {

    public enum Gesture {
        IDLE, AWAKEN, RAISE_ONE_HAND, RAISE_TWO_HANDS, PULL, PUSH, ROTATE, SHAPE, BIND, SUSTAIN, RELEASE, STRAIN
    }

    /**
     * @param intensity  0..1 effort (mass × force), drives stance strength and blend speed
     * @param aimYaw     world yaw toward the magical targets, so gestures point where the magic is
     * @param blendTicks suggested blend time from the previous pose
     */
    public record Pose(Gesture gesture, double intensity, double aimYaw, int blendTicks) {
        public static final Pose IDLE = new Pose(Gesture.IDLE, 0, 0, 8);
    }

    private AnimationSelector() {}

    public static Pose select(List<Task> active, List<MagicBody> bodies, CasterFrame frame, long ticksSinceRelease) {
        double mass = 0;
        for (MagicBody b : bodies) mass += b.profile.mass();
        double aim = aimYaw(bodies, frame);
        double effort = Math.min(1.0, mass / 4.0);

        Gesture g = null;
        double force = 1;
        for (Task t : active) {
            if (t.state != Task.State.RUNNING) continue;
            force = Math.max(force, t.instruction().manner.force());
            Gesture candidate = switch (t.op()) {
                case "bind" -> Gesture.BIND;
                case "arrange" -> Gesture.SHAPE;
                case "pull" -> Gesture.PULL;
                case "push" -> Gesture.PUSH;
                case "raise", "create" -> mass > 2.5 || bodies.size() > 2 ? Gesture.RAISE_TWO_HANDS : Gesture.RAISE_ONE_HAND;
                case "rotate" -> Gesture.ROTATE;
                case "lower", "move", "hold", "follow" -> Gesture.SUSTAIN;
                default -> null;
            };
            if (candidate != null && (g == null || priority(candidate) > priority(g))) g = candidate;
        }
        if (g == null) {
            if (!bodies.isEmpty()) {
                boolean spinning = bodies.stream().anyMatch(b -> Math.abs(b.spinTarget) > 0.1);
                g = spinning ? Gesture.ROTATE : Gesture.SUSTAIN;
            } else if (ticksSinceRelease < 12) {
                g = Gesture.RELEASE;
            } else {
                return new Pose(Gesture.IDLE, 0, aim, 10);
            }
        }
        double stability = bodies.stream().mapToDouble(b -> b.stability).min().orElse(1.0);
        if (stability < 0.4) g = Gesture.STRAIN;
        double intensity = Math.min(1.0, effort * Math.min(2.0, force));
        int blend = g == Gesture.SUSTAIN ? 10 : g == Gesture.RELEASE ? 8 : 5;
        return new Pose(g, intensity, aim, blend);
    }

    private static int priority(Gesture g) {
        return switch (g) {
            case BIND -> 9;
            case SHAPE -> 8;
            case PUSH, PULL -> 7;
            case RAISE_TWO_HANDS -> 6;
            case RAISE_ONE_HAND -> 5;
            case ROTATE -> 4;
            default -> 1;
        };
    }

    private static double aimYaw(List<MagicBody> bodies, CasterFrame frame) {
        if (bodies.isEmpty() || frame == null) return frame == null ? 0 : frame.yawDegrees();
        double x = 0, z = 0;
        for (MagicBody b : bodies) {
            x += b.pos.x();
            z += b.pos.z();
        }
        Vec c = new Vec(x / bodies.size(), 0, z / bodies.size()).sub(frame.feet().withY(0));
        if (c.horizontalLength() < 0.5) return frame.yawDegrees();
        return Math.toDegrees(Math.atan2(-c.x(), c.z()));
    }
}
