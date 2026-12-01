package dev.magicmod.magic.core.execution;

import dev.magicmod.magic.core.physics.BodyPhysics;
import dev.magicmod.magic.core.physics.CasterFrame;
import dev.magicmod.magic.core.physics.Goal;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.physics.MotionTuning;

/**
 * The single per-tick routine for a body, used by the Minecraft entity and by tests alike:
 * physics step → handle the body's request (bind / place / drop / dust) → cosmetic effects.
 *
 * Material conservation rules enforced here:
 * <ul>
 *   <li>EXISTING matter ends as exactly one block (placed) or one dropped item — never dust, never two.</li>
 *   <li>CREATED matter ends as a block only through BIND; otherwise it crumbles to dust (no item, ever).</li>
 *   <li>A failed bind keeps the body under control and reports why; nothing is deleted.</li>
 * </ul>
 */
public final class BodyRuntime {
    private BodyRuntime() {}

    public static void tick(MagicBody b, CasterFrame frame, MatterWorld world, MotionTuning t) {
        if (!b.alive()) return;
        boolean wasMoving = b.vel.length() > 0.05;
        BodyPhysics.step(b, frame, world, t);
        if (b.lastImpactSpeed > 0.25) world.effect(b, MatterWorld.Effect.IMPACT, b.lastImpactSpeed);
        if (!wasMoving && b.vel.length() > 0.08 && b.controlled()) world.effect(b, MatterWorld.Effect.MOVE, b.vel.length());
        handleRequest(b, world, t);
    }

    static void handleRequest(MagicBody b, MatterWorld world, MotionTuning t) {
        MagicBody.Request r = b.request;
        b.request = MagicBody.Request.NONE;
        switch (r) {
            case NONE -> { }
            case BIND -> bind(b, world, t);
            case PLACE -> settle(b, world);
            case DROP -> drop(b, world);
            case DISSIPATE_DONE -> {
                if (b.origin == MagicBody.Origin.EXISTING) {
                    settle(b, world); // safety net: existing matter must never vanish
                } else {
                    b.terminal = MagicBody.Terminal.DISSIPATED;
                    world.discard(b);
                }
            }
        }
    }

    private static void bind(MagicBody b, MatterWorld world, MotionTuning t) {
        if (b.bindState != MagicBody.BindState.PENDING || b.bindCell == null) return;
        String problem = world.placementProblem(b.bindCell, b, b.controller);
        if (problem == null && world.placeBlock(b, b.bindCell)) {
            b.bindState = MagicBody.BindState.BOUND;
            b.terminal = MagicBody.Terminal.BOUND;
            world.effect(b, MatterWorld.Effect.BIND, b.profile.mass());
            world.discard(b);
            return;
        }
        // Invalid placement: keep control, keep the matter, report (spec §14.2).
        b.bindState = MagicBody.BindState.FAILED;
        b.bindFailure = problem != null ? problem : "the block could not be placed";
        b.alignToGrid = false;
        b.setGoal(Goal.fixed(b.pos, 1, 1, Goal.Purpose.HOLD));
        world.effect(b, MatterWorld.Effect.BIND_FAILED, 1);
    }

    /** EXISTING matter at rest: become a block in its cell, a cell just above, or an item. */
    private static void settle(MagicBody b, MatterWorld world) {
        int[] cell = b.settleCell != null ? b.settleCell : MagicBody.cellOf(b.pos);
        for (int dy = 0; dy <= 2; dy++) {
            int[] c = {cell[0], cell[1] + dy, cell[2]};
            if (world.placementProblem(c, b, null) == null && world.placeBlock(b, c)) {
                b.terminal = MagicBody.Terminal.PLACED;
                world.effect(b, MatterWorld.Effect.SETTLE, b.profile.mass());
                world.discard(b);
                return;
            }
        }
        drop(b, world);
    }

    private static void drop(MagicBody b, MatterWorld world) {
        if (b.origin == MagicBody.Origin.CREATED) {   // temporary matter never yields items
            b.startDissipating(12);
            return;
        }
        world.dropAsItem(b);
        b.terminal = MagicBody.Terminal.DROPPED;
        world.effect(b, MatterWorld.Effect.DROP, 1);
        world.discard(b);
    }

    /**
     * Ends magic on a body in the safe way for its origin (death, logout, cancel, orphaned after reload).
     * Existing matter is released to fall and settle; created matter crumbles.
     */
    public static void collapse(MagicBody b, MatterWorld world, MotionTuning t) {
        if (!b.alive()) return;
        if (b.origin == MagicBody.Origin.CREATED) {
            b.startDissipating(t.dissipateTicks());
            world.effect(b, MatterWorld.Effect.DISSIPATE, 1);
        } else {
            b.release();
            world.effect(b, MatterWorld.Effect.RELEASE, b.profile.mass());
        }
    }

    /** Lower existing matter straight down onto solid ground, then let it become a block again. */
    public static void settleGently(MagicBody b, MatterWorld world, MotionTuning t) {
        if (b.origin == MagicBody.Origin.CREATED) {
            collapse(b, world, t);
            return;
        }
        int[] c = MagicBody.cellOf(b.pos);
        Integer restY = null;
        for (int y = c[1]; y > c[1] - 48; y--) {
            if (world.solid(c[0], y - 1, c[2]) && !world.solid(c[0], y, c[2])) {
                restY = y;
                break;
            }
        }
        b.release();
        if (restY == null) return; // nothing below within reach: it simply falls
        int[] cell = {c[0], restY, c[2]};
        b.settleCell = cell;
        b.alignToGrid = true;
        b.spinTarget = 0;
        b.goal = Goal.fixed(MagicBody.centerOf(cell), 0.6, 0.7, Goal.Purpose.SETTLE);
        b.goalVersion++;
    }

}
