package dev.magicmod.magic.core.execution;

import dev.magicmod.magic.core.physics.BodyPhysics;
import dev.magicmod.magic.core.physics.CasterFrame;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.physics.MotionTuning;
import dev.magicmod.magic.core.physics.Vec;
import dev.magicmod.magic.core.resolve.TargetHandle;
import dev.magicmod.magic.core.resolve.WorkingMemory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/**
 * Everything one caster's magic is doing: working memory, the bodies they control, and the operation scheduler.
 * One instance per player; never shared (spec §6.3).
 *
 * <h2>Scheduling rules (spec §15)</h2>
 * <ul>
 *   <li>{@code then} / sentence end — waits for the previous step to complete.</li>
 *   <li>{@code while} — starts together with the previous step.</li>
 *   <li>{@code and} — starts together, unless it depends on the previous step: it uses the same objects AND either the
 *       previous step creates them, both control the same motion channel, or this step needs settled objects
 *       (bind, release, dispel). "Arrange them into a wall and bind them in place" therefore binds after arranging.</li>
 *   <li>A newer movement instruction replaces an older movement goal on the same object; the older task ends as
 *       INTERRUPTED. Rotation is a separate channel and continues.</li>
 *   <li>If a step fails, steps that depend on it are cancelled.</li>
 * </ul>
 */
public final class CasterMagic {
    public final String casterId;
    public final WorkingMemory memory = new WorkingMemory();
    final LinkedHashSet<String> owned = new LinkedHashSet<>();
    final List<Task> tasks = new ArrayList<>();
    private final List<Task> recent = new ArrayList<>();
    private final Deque<String> feedback = new ArrayDeque<>();
    long now;
    long lastInstructionTick = -1_000_000;
    int programCounter, taskCounter;
    public EnergyPolicy energy = EnergyPolicy.NOT_CHARGED;

    public CasterMagic(String casterId) {
        this.casterId = casterId;
    }

    public long now() {
        return now;
    }

    /** Called once per server tick. Bodies themselves are stepped by their owners via {@link BodyRuntime#tick}. */
    public void tick(CasterFrame frame, MatterWorld world, ExecutionSettings s) {
        now++;
        List<MagicBody> bodies = bodies(world);
        BodyPhysics.separate(bodies, s.tuning());
        loseControlBeyondRange(bodies, frame, world, s);
        expireCreatedMatter(bodies, world, s);

        Operations.Ctx ctx = new Operations.Ctx(this, world, frame, s);
        for (Task t : new ArrayList<>(tasks)) {
            if (t.state == Task.State.WAITING) maybeStart(t, ctx);
            if (t.state == Task.State.RUNNING) Operations.checkCompletion(t, ctx);
        }
        for (Task t : new ArrayList<>(tasks)) {
            if (t.finished()) {
                tasks.remove(t);
                recent.add(t);
                if (t.outcome != null) feedback.add(t.outcome);
            }
        }
        while (recent.size() > 12) recent.remove(0);
        prune(world);
        String energyProblem = energy.sustain(this, bodies);
        if (energyProblem != null) {
            feedback.add(energyProblem);
            collapseAll(world, s.tuning(), false);
        }
    }

    private void maybeStart(Task t, Operations.Ctx ctx) {
        for (Task d : t.dependsOn) {
            if (d.state == Task.State.FAILED || d.state == Task.State.CANCELLED) {
                t.state = Task.State.CANCELLED;
                t.outcome = null; // the failing step already explained itself
                return;
            }
            if (!d.finished()) return;
        }
        Operations.start(t, ctx);
    }

    /** Forget objects that no longer exist or are no longer ours. Keeps "it" valid for released-but-alive objects. */
    private void prune(MatterWorld world) {
        for (String id : new ArrayList<>(owned)) {
            Optional<MagicBody> b = world.body(id);
            if (b.isEmpty() || !b.get().alive()) {
                owned.remove(id);
                memory.forget(id);
            } else if (!casterId.equals(b.get().controller)) {
                owned.remove(id);
                memory.uncontrol(id);
            }
        }
        for (TargetHandle h : memory.focus()) {
            if (h.kind() == TargetHandle.Kind.MAGIC_OBJECT && world.body(h.id()).map(b -> !b.alive()).orElse(true)) memory.forget(h.id());
        }
    }

    private void loseControlBeyondRange(List<MagicBody> bodies, CasterFrame frame, MatterWorld world, ExecutionSettings s) {
        if (frame == null) return;
        for (MagicBody b : bodies) {
            if (b.controlled() && b.pos.distanceTo(frame.feet()) > s.maxControlDistance()) {
                BodyRuntime.settleGently(b, world, s.tuning());
                feedback.add("Lost hold of " + Operations.noun(b.material, 1) + " — too far away.");
            }
        }
    }

    private void expireCreatedMatter(List<MagicBody> bodies, MatterWorld world, ExecutionSettings s) {
        if (s.createdMatterLifetimeTicks() <= 0) return;
        for (MagicBody b : bodies) {
            if (b.origin == MagicBody.Origin.CREATED && b.age > s.createdMatterLifetimeTicks() && b.bindState != MagicBody.BindState.PENDING) {
                BodyRuntime.collapse(b, world, s.tuning());
            }
        }
    }

    /** Bodies this caster currently controls. */
    public List<MagicBody> bodies(MatterWorld world) {
        List<MagicBody> out = new ArrayList<>();
        for (String id : owned) world.body(id).filter(MagicBody::controlled).ifPresent(out::add);
        return out;
    }

    /** True while this caster's magic holds the body (the entity uses this to detect orphaned objects). */
    public boolean owns(String bodyId) {
        return owned.contains(bodyId);
    }

    public List<Task> activeTasks() {
        return List.copyOf(tasks);
    }

    public List<Task> recentTasks() {
        return List.copyOf(recent);
    }

    public List<String> drainFeedback() {
        List<String> out = new ArrayList<>(feedback);
        feedback.clear();
        return out;
    }

    void say(String line) {
        feedback.add(line);
    }

    void own(MagicBody b) {
        owned.add(b.id);
    }

    // ------------------------------------------------------------------ lifecycle events (spec §22)

    /**
     * Death and similar collapses: existing matter is released to fall; created matter crumbles.
     * @param gentle true for logout / cancel / dimension change: existing matter is lowered and set down instead.
     */
    public void collapseAll(MatterWorld world, MotionTuning t, boolean gentle) {
        for (Task task : tasks) {
            if (!task.finished()) task.state = Task.State.CANCELLED;
        }
        tasks.clear();
        for (String id : new ArrayList<>(owned)) {
            world.body(id).ifPresent(b -> {
                if (!b.alive() || !casterId.equals(b.controller)) return;
                if (gentle && b.origin == MagicBody.Origin.EXISTING) BodyRuntime.settleGently(b, world, t);
                else BodyRuntime.collapse(b, world, t);
            });
        }
        owned.clear();
        memory.releaseAll();
    }

    /** Emergency cancellation: every task stops; existing matter is set down gently; created matter crumbles. */
    public void cancel(MatterWorld world, MotionTuning t) {
        collapseAll(world, t, true);
        feedback.add("Magic cancelled.");
    }

    public static Vec toVec(dev.magicmod.magic.core.resolve.Position p) {
        return new Vec(p.x(), p.y(), p.z());
    }
}
