package dev.magicmod.magic.core.physics;

import java.util.EnumSet;
import java.util.Set;

/**
 * Server-authoritative state of one magical object (spec §5 Update 1). Pure data + small helpers; the Minecraft
 * entity owns one of these and mirrors it to clients. Operations change goals; {@link BodyPhysics} moves the body.
 *
 * Lifecycle phases are a SET, not a single state, so compatible activities overlap
 * (a stone can be MOVING, ROTATING and following the caster at once).
 */
public final class MagicBody {

    public enum Origin {
        /** Detached from the world. Must always end as a block again or a dropped item — never lost, never duplicated. */
        EXISTING,
        /** Manifested by magic. Never yields resources unless bound. */
        CREATED
    }

    public enum Phase { DETACHING, FORMING, CONTROLLED, MOVING, SUSPENDED, ROTATING, ARRANGING, BINDING, RELEASED, FALLING, SETTLING, DISSIPATING }

    public enum BindState { NONE, PENDING, BOUND, FAILED }

    /** What the owning world must do next. Set by physics/operations, performed by {@link MatterWorld} glue. */
    public enum Request { NONE, BIND, PLACE, DROP, DISSIPATE_DONE }

    /** How the body ended. Once set, the body is gone. */
    public enum Terminal { BOUND, PLACED, DROPPED, DISSIPATED, REMOVED }

    // ---- identity
    public final String id;
    public final Origin origin;
    public final String material;
    public final String blockKey;     // e.g. "minecraft:grass_block" — appearance and what binding places
    public final MaterialProfile profile;
    public final int[] originCell;    // null for created matter
    public final String creator;
    public final long seed;           // deterministic per-body variation (organic group motion, §17.4)

    // ---- control
    public String controller;         // player id or null when released
    public String groupId;
    public Goal goal;
    public int goalVersion;           // bumped whenever a new movement goal replaces the old one (§15.5)
    public int goalDelay;             // tiny per-body start delay so groups don't move robotically
    public Goal pausedGoal;
    public double pausedSpin;
    public boolean steady;            // "be still" / "hold it steady": minimal drift

    // ---- kinematics
    public Vec pos, prevPos, vel = Vec.ZERO;
    public Vec rot = Vec.ZERO, prevRot = Vec.ZERO;   // degrees (yaw, pitch, roll)
    public double spinRate;          // current yaw rate (deg/tick)
    public double spinTarget;        // requested yaw rate
    public boolean alignToGrid;      // rotation settles to multiples of 90°
    public Vec tilt = Vec.ZERO;      // lean (pitch, roll) from acceleration
    public boolean onGround;
    public double lastImpactSpeed;

    // ---- lifecycle
    public int detachTicks;
    public int formTicks, formTotal;
    public int dissipateTicks;
    public int restingTicks;
    public long age;
    public boolean dissipateOnLanding;
    public final EnumSet<Phase> phases = EnumSet.noneOf(Phase.class);
    public double stability = 1.0;

    // ---- arrangement & binding
    public int[] plannedCell;         // assigned by ARRANGE; used by BIND
    public int[] bindCell;
    public BindState bindState = BindState.NONE;
    public String bindFailure;
    public int[] settleCell;

    public Request request = Request.NONE;
    public Terminal terminal;

    public MagicBody(String id, Origin origin, String material, String blockKey, String blockPath, int[] originCell,
                     String creator, Vec pos) {
        this.id = id;
        this.origin = origin;
        this.material = material;
        this.blockKey = blockKey;
        this.profile = MaterialProfile.of(material, blockPath);
        this.originCell = originCell;
        this.creator = creator;
        this.controller = creator;
        this.pos = pos;
        this.prevPos = pos;
        this.seed = id.hashCode() * 2654435761L;
    }

    public boolean alive() {
        return terminal == null;
    }

    public boolean controlled() {
        return controller != null && alive();
    }

    public boolean busyAppearing() {
        return detachTicks > 0 || formTicks < formTotal;
    }

    public boolean dissipating() {
        return dissipateTicks > 0;
    }

    /** Replace the movement goal (latest instruction wins). Returns the new version so tasks can detect supersession. */
    public int setGoal(Goal g) {
        goal = g;
        goalVersion++;
        goalDelay = (int) Math.floorMod(seed + goalVersion, 4L);
        if (g != null && g.purpose() != Goal.Purpose.BIND && bindState == BindState.PENDING) {
            bindState = BindState.NONE;
            bindCell = null;
        }
        if (g == null || g.purpose() != Goal.Purpose.ARRANGE) {
            if (g == null || g.purpose() != Goal.Purpose.BIND) plannedCell = null;
        }
        return goalVersion;
    }

    public void release() {
        controller = null;
        goal = null;
        goalVersion++;
        steady = false;
        alignToGrid = false;
        if (bindState == BindState.PENDING) bindState = BindState.NONE;
        if (origin == Origin.CREATED) dissipateOnLanding = true;
    }

    public void startDissipating(int ticks) {
        if (dissipateTicks > 0 || !alive()) return;
        if (origin == Origin.EXISTING) {   // real world matter never turns to dust
            release();
            return;
        }
        controller = null;
        goal = null;
        dissipateTicks = Math.max(1, ticks);
    }

    /** Arrived at the current goal (position and speed both small). */
    public boolean arrived(CasterFrame frame, double tolerance) {
        if (goal == null) return true;
        Vec t = goal.target(frame);
        if (t == null) return false;
        return pos.distanceTo(t) <= tolerance && vel.length() < 0.03 && goalDelay == 0;
    }

    /** Recomputes the descriptive phase set (for debug and the animation selector). */
    public void refreshPhases(CasterFrame frame, double tolerance) {
        phases.clear();
        if (detachTicks > 0) phases.add(Phase.DETACHING);
        if (formTicks < formTotal) phases.add(Phase.FORMING);
        if (dissipating()) phases.add(Phase.DISSIPATING);
        if (controlled()) {
            phases.add(Phase.CONTROLLED);
            if (goal != null && !arrived(frame, tolerance)) phases.add(Phase.MOVING);
            else phases.add(Phase.SUSPENDED);
            if (goal != null && goal.purpose() == Goal.Purpose.ARRANGE) phases.add(Phase.ARRANGING);
            if (bindState == BindState.PENDING) phases.add(Phase.BINDING);
        } else if (alive() && !dissipating()) {
            phases.add(Phase.RELEASED);
            if (goal != null && goal.purpose() == Goal.Purpose.SETTLE) phases.add(Phase.SETTLING);
            else if (!onGround) phases.add(Phase.FALLING);
        }
        if (Math.abs(spinRate) > 0.05) phases.add(Phase.ROTATING);
    }

    public Set<Phase> phases() {
        return phases;
    }

    public String shortId() {
        return id.length() > 8 ? id.substring(0, 8) : id;
    }

    public static int[] cellOf(Vec center) {
        return new int[]{(int) Math.floor(center.x()), (int) Math.floor(center.y()), (int) Math.floor(center.z())};
    }

    public static Vec centerOf(int[] cell) {
        return new Vec(cell[0] + 0.5, cell[1] + 0.5, cell[2] + 0.5);
    }
}
