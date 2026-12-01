package dev.magicmod.magic.core.physics;

import java.util.List;

/**
 * One server tick of magical motion. Bounded spring-damper control toward the goal, velocity and acceleration limits,
 * mass-dependent response, swept per-axis collision against the block grid, gravity after release, hover drift,
 * independent rotation, and settling. Never teleports: position only changes by integrated velocity.
 */
public final class BodyPhysics {
    private static final double HALF = 0.49;     // half extent of a magical block's collision box
    private static final double MAX_SUBSTEP = 0.4;

    private BodyPhysics() {}

    public static void step(MagicBody b, CasterFrame frame, CollisionWorld world, MotionTuning t) {
        b.prevPos = b.pos;
        b.prevRot = b.rot;
        b.age++;
        b.lastImpactSpeed = 0;

        if (!b.alive()) return;
        if (b.dissipating()) {
            b.vel = b.vel.scale(0.8);
            b.pos = b.pos.add(b.vel);
            if (--b.dissipateTicks <= 0) b.request = MagicBody.Request.DISSIPATE_DONE;
            return;
        }
        if (b.detachTicks > 0) {       // loosening in place (client adds the visible tremble)
            b.detachTicks--;
            return;
        }
        if (b.formTicks < b.formTotal) {
            b.formTicks++;
            rotate(b, t, Vec.ZERO);
            return;
        }

        Vec accel;
        if (b.goal != null && (b.controlled() || b.goal.purpose() == Goal.Purpose.SETTLE)) {
            accel = control(b, frame, t);
        } else {
            accel = new Vec(0, -t.gravity(), 0);
            b.vel = b.vel.add(accel).scale(t.airDrag());
        }
        b.vel = b.vel.clampLength(t.absoluteMaxSpeed());

        move(b, world);
        rotate(b, t, accel);
        afterMove(b, world, frame, t);
    }

    /** Critically damped spring toward the goal, with mass/force-scaled limits and subtle hover drift. */
    private static Vec control(MagicBody b, CasterFrame frame, MotionTuning t) {
        Vec target = b.goal.target(frame);
        if (target == null) target = b.pos;             // caster unavailable: hold position
        if (b.goalDelay > 0) {                           // organic stagger for groups
            b.goalDelay--;
            b.vel = b.vel.scale(0.9);
            return Vec.ZERO;
        }
        target = target.add(drift(b, t));

        double mass = b.profile.mass();
        double force = clamp(b.goal.force(), 0.3, 3.0);
        double speed = clamp(b.goal.speed(), 0.2, 3.0);
        // speed scales responsiveness (settling time ∝ 1/speed); force and mass scale how hard it can push
        double k = t.stiffness() * force * speed * speed / mass * (0.9 + 0.2 * unit(b.seed, 7));   // ±10% per body
        double c = 2 * t.dampingRatio() * Math.sqrt(k);
        if (b.goal.purpose() == Goal.Purpose.BIND || b.goal.purpose() == Goal.Purpose.SETTLE) c *= 1.15; // gentle landing

        Vec err = target.sub(b.pos);
        Vec accel = err.scale(k).sub(b.vel.scale(c)).clampLength(t.maxAccel() * force * Math.max(1, speed) / mass);
        b.vel = b.vel.add(accel).clampLength(t.maxSpeed() * speed / Math.sqrt(mass));   // heavy matter is deliberate
        return accel;
    }

    /** Small, slow, non-repeating-looking offset: an object actively held against gravity, not a balloon. */
    private static Vec drift(MagicBody b, MotionTuning t) {
        if (b.goal.purpose() == Goal.Purpose.BIND || b.goal.purpose() == Goal.Purpose.SETTLE) return Vec.ZERO;
        double a = t.driftAmplitude() * b.profile.drift() * (b.steady ? 0.15 : 1.0);
        if (a <= 0) return Vec.ZERO;
        double s = b.age;
        double p1 = unit(b.seed, 1) * 6.283, p2 = unit(b.seed, 2) * 6.283, p3 = unit(b.seed, 3) * 6.283;
        return new Vec(a * Math.sin(s * 0.047 + p1), 0.6 * a * Math.sin(s * 0.031 + p2), a * Math.sin(s * 0.039 + p3));
    }

    private static void rotate(MagicBody b, MotionTuning t, Vec accel) {
        double mass = b.profile.mass();
        // yaw: ease the spin rate toward the requested rate (heavier = slower to spin up)
        double maxDelta = 0.35 / mass;
        double target = clamp(b.spinTarget, -t.maxSpinDegreesPerTick(), t.maxSpinDegreesPerTick());
        b.spinRate += clamp(target - b.spinRate, -maxDelta, maxDelta);
        double yaw = b.rot.x() + b.spinRate;

        double pitch = b.rot.y(), roll = b.rot.z();
        if (b.alignToGrid && Math.abs(b.spinTarget) < 1e-6) {
            // settle every axis to the nearest quarter turn, smoothly
            yaw = approachAngle(yaw, Math.round(yaw / 90.0) * 90.0, 3.0);
            pitch = approachAngle(pitch, Math.round(pitch / 90.0) * 90.0, 3.0);
            roll = approachAngle(roll, Math.round(roll / 90.0) * 90.0, 3.0);
            b.tilt = Vec.ZERO;
        } else if (b.controlled() || b.formTicks < b.formTotal) {
            // lean slightly into acceleration, plus faint rotational drift while hovering
            double tiltPitch = clamp(accel.z() * 260, -t.maxTiltDegrees(), t.maxTiltDegrees());
            double tiltRoll = clamp(-accel.x() * 260, -t.maxTiltDegrees(), t.maxTiltDegrees());
            b.tilt = new Vec(0, b.tilt.y() + (tiltPitch - b.tilt.y()) * 0.15, b.tilt.z() + (tiltRoll - b.tilt.z()) * 0.15);
            double d = t.rotationDriftDegrees() * b.profile.drift() * (b.steady ? 0.2 : 1.0);
            double driftP = d * Math.sin(b.age * 0.029 + unit(b.seed, 4) * 6.283);
            double driftR = d * Math.sin(b.age * 0.023 + unit(b.seed, 5) * 6.283);
            pitch = approachAngle(pitch, b.tilt.y() + driftP, 1.5);
            roll = approachAngle(roll, b.tilt.z() + driftR, 1.5);
        } else if (!b.onGround) {
            // tumbling a little while falling, from whatever spin it had
            pitch += b.vel.z() * 6;
            roll -= b.vel.x() * 6;
        }
        b.rot = new Vec(wrap(yaw), wrap(pitch), wrap(roll));
    }

    /** Swept, axis-separated movement against the block grid. Velocity on a blocked axis is removed. */
    static void move(MagicBody b, CollisionWorld world) {
        Vec d = b.vel;
        int steps = (int) Math.max(1, Math.ceil(Math.max(Math.abs(d.x()), Math.max(Math.abs(d.y()), Math.abs(d.z()))) / MAX_SUBSTEP));
        Vec step = d.scale(1.0 / steps);
        double vx = b.vel.x(), vy = b.vel.y(), vz = b.vel.z();
        Vec p = b.pos;
        boolean ground = false;
        double impact = 0;
        if (blocked(p, world)) {
            // Already touching something (e.g. a neighbour was just bound into a block): move freely until clear,
            // rather than freezing in place forever.
            b.pos = p.add(d);
            b.onGround = false;
            return;
        }
        for (int i = 0; i < steps; i++) {
            if (step.y() != 0) {
                Vec n = p.add(0, step.y(), 0);
                if (blocked(n, world)) {
                    impact = Math.max(impact, Math.abs(vy));
                    if (step.y() < 0) ground = true;
                    vy = 0;
                    step = new Vec(step.x(), 0, step.z());
                } else p = n;
            }
            if (step.x() != 0) {
                Vec n = p.add(step.x(), 0, 0);
                if (blocked(n, world)) {
                    impact = Math.max(impact, Math.abs(vx));
                    vx = 0;
                    step = new Vec(0, step.y(), step.z());
                } else p = n;
            }
            if (step.z() != 0) {
                Vec n = p.add(0, 0, step.z());
                if (blocked(n, world)) {
                    impact = Math.max(impact, Math.abs(vz));
                    vz = 0;
                    step = new Vec(step.x(), step.y(), 0);
                } else p = n;
            }
        }
        if (!ground && vy <= 0) ground = blocked(p.add(0, -0.02, 0), world);
        b.pos = p;
        b.vel = new Vec(vx, vy, vz);
        b.onGround = ground;
        b.lastImpactSpeed = impact;
    }

    public static boolean blocked(Vec center, CollisionWorld world) {
        int x0 = (int) Math.floor(center.x() - HALF), x1 = (int) Math.floor(center.x() + HALF);
        int y0 = (int) Math.floor(center.y() - HALF), y1 = (int) Math.floor(center.y() + HALF);
        int z0 = (int) Math.floor(center.z() - HALF), z1 = (int) Math.floor(center.z() + HALF);
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++)
                    if (world.solid(x, y, z)) return true;
        return false;
    }

    /** Detects goal arrival for binding/settling, and resting after a fall. */
    private static void afterMove(MagicBody b, CollisionWorld world, CasterFrame frame, MotionTuning t) {
        if (b.goal != null && b.goal.purpose() == Goal.Purpose.BIND && b.bindState == MagicBody.BindState.PENDING) {
            Vec target = b.goal.target(frame);
            if (target != null && b.pos.distanceTo(target) <= t.bindTolerance() && b.vel.length() < 0.02 && aligned(b))
                b.request = MagicBody.Request.BIND;
            return;
        }
        if (b.goal != null && b.goal.purpose() == Goal.Purpose.SETTLE) {
            Vec target = b.goal.target(frame);
            if (target != null && b.pos.distanceTo(target) <= t.bindTolerance() && b.vel.length() < 0.02 && aligned(b))
                b.request = b.origin == MagicBody.Origin.EXISTING ? MagicBody.Request.PLACE : MagicBody.Request.DISSIPATE_DONE;
            return;
        }
        if (!b.controlled() && b.goal == null) {
            if (b.onGround && b.vel.length() < 0.03) b.restingTicks++;
            else b.restingTicks = 0;
            if (b.restingTicks >= 3) beginSettle(b, world, t);
        }
    }

    /** A released body has come to rest: slide gently into the cell it occupies, then become a block (or crumble). */
    static void beginSettle(MagicBody b, CollisionWorld world, MotionTuning t) {
        if (b.origin == MagicBody.Origin.CREATED || b.dissipateOnLanding) {
            b.startDissipating(t.dissipateTicks());
            return;
        }
        int[] cell = MagicBody.cellOf(b.pos);
        b.settleCell = cell;
        b.alignToGrid = true;
        b.goal = Goal.fixed(MagicBody.centerOf(cell), 0.5, 0.6, Goal.Purpose.SETTLE);
        b.goalVersion++;
    }

    public static boolean aligned(MagicBody b) {
        return offQuarter(b.rot.x()) < 2 && offQuarter(b.rot.y()) < 2 && offQuarter(b.rot.z()) < 2;
    }

    /**
     * Keeps controlled bodies from overlapping (bounded O(n²) over one caster's objects, n ≤ the control limit).
     * Bodies settling into grid cells are left alone so arrangements stay exact.
     */
    public static void separate(List<MagicBody> bodies, MotionTuning t) {
        for (int i = 0; i < bodies.size(); i++) {
            MagicBody a = bodies.get(i);
            if (!a.alive() || a.busyAppearing() || gridBound(a)) continue;
            for (int j = i + 1; j < bodies.size(); j++) {
                MagicBody c = bodies.get(j);
                if (!c.alive() || c.busyAppearing() || gridBound(c)) continue;
                Vec d = a.pos.sub(c.pos);
                double dist = d.length();
                if (dist < t.separation() && dist > 1e-6) {
                    Vec push = d.scale((t.separation() - dist) / dist * 0.25);
                    a.vel = a.vel.add(push);
                    c.vel = c.vel.sub(push);
                }
            }
        }
    }

    private static boolean gridBound(MagicBody b) {
        return b.goal != null && (b.goal.purpose() == Goal.Purpose.ARRANGE || b.goal.purpose() == Goal.Purpose.BIND
                || b.goal.purpose() == Goal.Purpose.SETTLE);
    }

    // ------------------------------------------------------------------ math helpers

    static double unit(long seed, int salt) {
        long h = seed * 31 + salt * 0x9E3779B97F4A7C15L;
        h ^= (h >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        return (h >>> 11) / (double) (1L << 53);
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static double wrap(double deg) {
        double d = deg % 360;
        if (d > 180) d -= 360;
        if (d <= -180) d += 360;
        return d;
    }

    static double approachAngle(double from, double to, double maxStep) {
        double diff = wrap(to - from);
        return from + clamp(diff, -maxStep, maxStep);
    }

    static double offQuarter(double deg) {
        double r = Math.abs(wrap(deg)) % 90;
        return Math.min(r, 90 - r);
    }
}
