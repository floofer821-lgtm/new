package dev.magicmod.magic.core.execution;

import dev.magicmod.magic.core.language.Ast;
import dev.magicmod.magic.core.language.Ast.Direction;
import dev.magicmod.magic.core.language.Ast.Instruction;
import dev.magicmod.magic.core.language.Ast.SpatialRelation;
import dev.magicmod.magic.core.physics.CasterFrame;
import dev.magicmod.magic.core.physics.GeometryPlanner;
import dev.magicmod.magic.core.physics.Goal;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.physics.MotionTuning;
import dev.magicmod.magic.core.physics.Vec;
import dev.magicmod.magic.core.resolve.Position;
import dev.magicmod.magic.core.resolve.Resolution;
import dev.magicmod.magic.core.resolve.Resolution.AnchorMode;
import dev.magicmod.magic.core.resolve.Resolution.ResolvedPlace;
import dev.magicmod.magic.core.resolve.TargetHandle;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The physical meaning of each fundamental operation. Every operation works on any number of bodies of any
 * permitted material; nothing here knows about walls-as-spells, bridges or "rock throwing".
 */
final class Operations {
    /** Operations the physical engine can perform in 0.1.0. Everything else is understood but rejected up front. */
    static final Set<String> SUPPORTED = Set.of("create", "raise", "lower", "move", "push", "pull", "rotate", "follow",
            "hold", "still", "resume", "arrange", "bind", "join", "release", "dispel");

    /** These act only on objects already under control; they never detach blocks from the world. */
    private static final Set<String> CONTROLLED_ONLY = Set.of("release", "dispel", "bind", "still", "resume", "join");
    private static final Set<String> MOVEMENT = Set.of("raise", "lower", "move", "push", "pull", "hold", "follow", "arrange");

    private Operations() {}

    record Ctx(CasterMagic magic, MatterWorld world, CasterFrame frame, ExecutionSettings s) {
        MotionTuning t() {
            return s.tuning();
        }
    }

    // ------------------------------------------------------------------ start

    static void start(Task task, Ctx ctx) {
        task.state = Task.State.RUNNING;
        task.startedTick = ctx.magic().now;
        Instruction ins = task.instruction();
        String op = ins.operation;

        String energy = ctx.magic().energy.beforeStart(task, 0);
        if (energy != null) {
            fail(task, energy);
            return;
        }

        List<MagicBody> bodies;
        if (op.equals("create")) {
            bodies = create(task, ctx);
            if (bodies.isEmpty()) return;
        } else {
            bodies = materialize(task, ctx);
            if (bodies.isEmpty()) {
                fail(task, task.problems.isEmpty() ? "Nothing to act on." : task.problems.get(0));
                return;
            }
        }
        for (MagicBody b : bodies) task.bodyIds.add(b.id);

        double speed = clamp(ins.manner.relative() ? 1 : ins.manner.speed(), 0.2, 3.0);
        double force = clamp(ins.manner.relative() ? 1 : ins.manner.force(), 0.3, 3.0);
        if (op.equals("push")) force *= 1.4;

        try {
            switch (op) {
                case "create" -> task.continuous = false;
                case "raise" -> raise(task, bodies, ctx, speed, force);
                case "lower" -> lower(task, bodies, ctx, speed, force);
                case "move", "push", "pull" -> move(task, bodies, ctx, speed, force);
                case "hold" -> hold(task, bodies, ctx, speed, force);
                case "follow" -> follow(task, bodies, ctx, speed, force);
                case "arrange" -> arrange(task, bodies, ctx, speed, force);
                case "rotate" -> rotate(task, bodies, ctx);
                case "still" -> still(task, bodies);
                case "resume" -> resume(task, bodies);
                case "bind" -> bind(task, bodies, ctx);
                case "join" -> {
                    for (MagicBody b : bodies) b.groupId = "g" + task.program.id;
                    complete(task, cap(count(bodies.size()) + " " + noun(bodies.get(0).material, bodies.size())) + " joined together.");
                }
                case "release" -> {
                    for (MagicBody b : bodies) {
                        b.release();
                        ctx.world().effect(b, MatterWorld.Effect.RELEASE, b.profile.mass());
                        ctx.magic().memory.uncontrol(b.id);
                    }
                    complete(task, "Released.");
                }
                case "dispel" -> {
                    for (MagicBody b : bodies) {
                        BodyRuntime.collapse(b, ctx.world(), ctx.t());
                        ctx.magic().memory.uncontrol(b.id);
                    }
                    complete(task, "Dispelled.");
                }
                default -> fail(task, "\"" + op + "\" is understood but not physically possible yet.");
            }
        } catch (OpFailure f) {
            fail(task, f.getMessage());
        }
        if (task.state == Task.State.RUNNING) {
            for (MagicBody b : bodies) task.goalVersions.put(b.id, b.goalVersion);
            if (task.deadline == 0) task.deadline = task.startedTick + 200;
        }
    }

    /** Turns resolved handles into live bodies: detaching blocks, mapping created matter, regaining fallen objects. */
    private static List<MagicBody> materialize(Task task, Ctx ctx) {
        List<MagicBody> out = new ArrayList<>();
        String caster = ctx.magic().casterId;
        for (TargetHandle h : task.step.targets()) {
            String mapped = task.program.handleToBody.get(h.id());
            Optional<MagicBody> body = Optional.empty();
            if (mapped != null) {
                body = ctx.world().body(mapped);
            } else if (h.kind() == TargetHandle.Kind.MAGIC_OBJECT) {
                body = ctx.world().body(h.id());
            } else if (h.kind() == TargetHandle.Kind.BLOCK) {
                if (CONTROLLED_ONLY.contains(task.op())) {
                    task.problems.add("That isn't under magical control.");
                    continue;
                }
                MatterWorld.Outcome<MagicBody> d = ctx.world().detach(h, caster);
                if (!d.ok()) {
                    task.problems.add(d.error());
                    continue;
                }
                MagicBody b = d.value();
                b.detachTicks = ctx.t().detachTicks();
                b.setGoal(Goal.fixed(b.pos, 1, 1, Goal.Purpose.HOLD));
                ctx.world().effect(b, MatterWorld.Effect.DETACH, b.profile.mass());
                body = Optional.of(b);
            } else {
                task.problems.add(h.kind() == TargetHandle.Kind.PENDING_CREATION ? "That was never created." : h.displayName() + " can't be moved yet.");
                continue;
            }
            if (body.isEmpty() || !body.get().alive() || body.get().dissipating()) {
                task.problems.add("That no longer exists.");
                continue;
            }
            MagicBody b = body.get();
            if (b.controller != null && !b.controller.equals(caster)) {
                task.problems.add("That is held by another mage's magic.");
                continue;
            }
            if (b.controller == null) {           // a released or settling object can be caught again
                if (CONTROLLED_ONLY.contains(task.op()) && !task.op().equals("bind")) {
                    task.problems.add("That isn't under magical control.");
                    continue;
                }
                b.controller = caster;
                b.settleCell = null;
                b.alignToGrid = false;
                b.dissipateOnLanding = false;
                b.setGoal(Goal.fixed(b.pos, 1, 1, Goal.Purpose.HOLD));
            }
            ctx.magic().own(b);
            task.program.handleToBody.put(h.id(), b.id);
            ctx.magic().memory.remap(h.id(), handle(b));
            out.add(b);
        }
        return out;
    }

    private static List<MagicBody> create(Task task, Ctx ctx) {
        Instruction ins = task.instruction();
        int n = task.step.targets().size();
        if (n > ctx.s().maxCreatePerInstruction()) {
            fail(task, "Creating " + n + " blocks at once exceeds the limit of " + ctx.s().maxCreatePerInstruction() + ".");
            return List.of();
        }
        List<Goal> spots = placeGoals(task.step.destination(), n, false, 1, 1, Goal.Purpose.HOLD, ctx, ins, null);
        if (spots == null) {
            Vec centre = ctx.frame().feet().add(ctx.frame().forward().scale(2.6)).add(0, 1.4, 0);
            spots = fixedFormation(centre, GeometryPlanner.formation("cluster", n, 1.15), ctx.frame(), 1, 1, Goal.Purpose.HOLD);
        }
        List<MagicBody> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Vec at = spots.get(i).target(ctx.frame());
            MatterWorld.Outcome<MagicBody> c = ctx.world().create(ins.target.material(), at, ctx.magic().casterId);
            if (!c.ok()) {
                task.problems.add(c.error());
                continue;
            }
            MagicBody b = c.value();
            b.formTotal = ctx.t().formTicks();
            b.formTicks = 0;
            b.setGoal(Goal.fixed(b.pos, 1, 1, Goal.Purpose.HOLD));
            ctx.world().effect(b, MatterWorld.Effect.FORM, b.profile.mass());
            ctx.magic().own(b);
            TargetHandle pending = task.step.targets().get(i);
            task.program.handleToBody.put(pending.id(), b.id);
            ctx.magic().memory.remap(pending.id(), handle(b));
            out.add(b);
        }
        if (out.isEmpty()) fail(task, task.problems.isEmpty() ? "Nothing could be formed there." : task.problems.get(0));
        task.deadline = task.startedTick + ctx.t().formTicks() + 10;
        return out;
    }

    // ------------------------------------------------------------------ movement

    private static void raise(Task task, List<MagicBody> bodies, Ctx ctx, double speed, double force) {
        Instruction ins = task.instruction();
        if (task.step.destination() != null) {
            moveToPlace(task, bodies, ctx, speed, force, Goal.Purpose.MOVE);
            return;
        }
        double d = ins.distance != null ? ins.distance : ctx.s().defaults().raiseHeightBlocks();
        for (MagicBody b : bodies) shiftGoal(b, ctx, new Vec(0, d, 0), speed, force);
        expectArrival(task, bodies, ctx, speed);
    }

    private static void lower(Task task, List<MagicBody> bodies, Ctx ctx, double speed, double force) {
        Instruction ins = task.instruction();
        if (task.step.destination() != null) {
            moveToPlace(task, bodies, ctx, speed, force, Goal.Purpose.MOVE);
            return;
        }
        for (MagicBody b : bodies) {
            if (ins.distance != null) {
                shiftGoal(b, ctx, new Vec(0, -ins.distance, 0), speed, force);
                continue;
            }
            // descend until resting on solid ground or a liquid surface
            Vec base = base(b, ctx.frame());
            int[] c = MagicBody.cellOf(base);
            Integer rest = null;
            for (int y = c[1] - 1; y > c[1] - 48; y--) {
                if (ctx.world().supportsLowering(c[0], y, c[2])) {
                    rest = y + 1;
                    break;
                }
            }
            if (rest == null) throw new OpFailure("There's nothing beneath to rest on.");
            b.setGoal(Goal.fixed(new Vec(base.x(), rest + 0.5, base.z()), speed, force, Goal.Purpose.MOVE));
        }
        expectArrival(task, bodies, ctx, speed);
    }

    private static void move(Task task, List<MagicBody> bodies, Ctx ctx, double speed, double force) {
        Instruction ins = task.instruction();
        CasterFrame f = ctx.frame();
        if (task.step.destination() != null) {
            moveToPlace(task, bodies, ctx, speed, force, Goal.Purpose.MOVE);
            return;
        }
        String op = ins.operation;
        if (op.equals("pull") && ins.direction == null && ins.distance == null) {
            // "bring it closer": halve the distance, never closer than a safe approach distance
            double approach = ctx.s().defaults().approachDistance();
            for (MagicBody b : bodies) {
                Vec eye = f.eye();
                Vec rel = base(b, f).sub(eye);
                double dist = rel.length();
                Vec dir = rel.normalize();
                double nd = Math.max(approach, dist * 0.5);
                b.setGoal(Goal.fixed(clampToRange(eye.add(dir.scale(nd)), ctx), speed, force, Goal.Purpose.MOVE));
            }
            expectArrival(task, bodies, ctx, speed);
            return;
        }
        double dist = ins.distance != null ? ins.distance
                : op.equals("push") ? ctx.s().defaults().pushDefaultBlocks() : ctx.s().defaults().moveDefaultBlocks();
        if (dist > ctx.t().maxMoveDistance()) throw new OpFailure("That's farther than magic can carry it (" + (int) ctx.t().maxMoveDistance() + " blocks).");
        for (MagicBody b : bodies) {
            Vec dir = direction(op, ins.direction, b, f);
            shiftGoal(b, ctx, dir.scale(dist), speed, force);
        }
        expectArrival(task, bodies, ctx, speed);
    }

    private static Vec direction(String op, Direction d, MagicBody b, CasterFrame f) {
        Vec away = base(b, f).sub(f.feet()).horizontal().normalize();
        if (away.length() < 1e-6) away = f.forward();
        if (d == null) return op.equals("pull") ? away.scale(-1) : op.equals("push") ? away : f.forward();
        return switch (d) {
            case UP -> Vec.UP;
            case DOWN -> Vec.UP.scale(-1);
            case FORWARD -> f.forward();
            case LEFT -> f.right().scale(-1);
            case RIGHT -> f.right();
            case CLOSER -> away.scale(-1);
            case AWAY -> away;
        };
    }

    private static void hold(Task task, List<MagicBody> bodies, Ctx ctx, double speed, double force) {
        Instruction ins = task.instruction();
        if (task.step.destination() != null) {
            moveToPlace(task, bodies, ctx, speed, force, Goal.Purpose.HOLD);
        } else {
            for (MagicBody b : bodies) b.setGoal(Goal.fixed(b.pos, speed, force, Goal.Purpose.HOLD));
            expectArrival(task, bodies, ctx, speed);
        }
        for (MagicBody b : bodies) b.steady = ins.steady;
    }

    private static void follow(Task task, List<MagicBody> bodies, Ctx ctx, double speed, double force) {
        ResolvedPlace d = task.step.destination();
        if (d != null && !(d.mode() == AnchorMode.FOLLOW_CASTER && d.relation() == SpatialRelation.NEAR)) {
            moveToPlace(task, bodies, ctx, speed, force, Goal.Purpose.FOLLOW);
            return;
        }
        // trail behind the caster in a loose arc at shoulder height, clear of their collision box
        double back = ctx.s().defaults().approachDistance() + 0.6;
        List<Vec> offs = GeometryPlanner.formation("arc", bodies.size(), 1.3);
        List<Goal> goals = new ArrayList<>();
        for (Vec o : offs) goals.add(Goal.caster(new Vec(o.x(), 1.5 + o.y(), -back + o.z()), speed, force, Goal.Purpose.FOLLOW));
        assignGoals(bodies, goals, ctx, false);
        expectArrival(task, bodies, ctx, speed);
        task.continuous = true;
    }

    /** Sends a group to a resolved place, as a formation, tracking the caster only for HOLD/FOLLOW (spec §6.2, §10). */
    private static void moveToPlace(Task task, List<MagicBody> bodies, Ctx ctx, double speed, double force, Goal.Purpose purpose) {
        boolean tracking = purpose == Goal.Purpose.HOLD || purpose == Goal.Purpose.FOLLOW;
        List<Goal> goals = placeGoals(task.step.destination(), bodies.size(), tracking, speed, force, purpose, ctx, task.instruction(), bodies);
        if (goals == null) throw new OpFailure("I can't tell where that is.");
        assignGoals(bodies, goals, ctx, task.step.destination().relation() == SpatialRelation.AROUND);
        expectArrival(task, bodies, ctx, speed);
        task.continuous = tracking && task.step.destination().mode() != AnchorMode.FIXED;
    }

    private static void arrange(Task task, List<MagicBody> bodies, Ctx ctx, double speed, double force) {
        Instruction ins = task.instruction();
        String shape = ins.shape == null ? "line" : ins.shape;
        CasterFrame f = ctx.frame();
        List<Vec> current = new ArrayList<>();
        for (MagicBody b : bodies) current.add(base(b, f));

        if (shape.equals("cluster")) {
            double spacing = "apart".equals(ins.spacing) ? 2.6 : 1.02;
            Vec centre = GeometryPlanner.centroid(current);
            List<Goal> goals = fixedFormation(centre, GeometryPlanner.formation("cluster", bodies.size(), spacing), f, speed, force, Goal.Purpose.MOVE);
            assignGoals(bodies, goals, ctx, false);
            expectArrival(task, bodies, ctx, speed);
            task.outcome = "apart".equals(ins.spacing) ? "Spread apart." : "Brought together.";
            return;
        }
        Vec anchor = task.step.destination() != null ? anchorPoint(task.step.destination(), ctx, shape) : GeometryPlanner.centroid(current);
        // never build through the caster's own body: try the spot, then step the plan out in front of them
        int fx = (int) Math.floor(f.feet().x()), fy = (int) Math.floor(f.feet().y()), fz = (int) Math.floor(f.feet().z());
        java.util.function.Predicate<int[]> casterCells = c -> c[0] == fx && c[2] == fz && (c[1] == fy || c[1] == fy + 1);
        GeometryPlanner.Plan plan = GeometryPlanner.cells(shape, bodies.size(), anchor, f, ctx.world(), casterCells);
        for (int step = 2; !plan.ok() && step <= 4 && !shape.equals("ring"); step++) {
            Vec shifted = f.feet().add(f.cardinalForward().scale(step)).withY(anchor.y());
            plan = GeometryPlanner.cells(shape, bodies.size(), shifted, f, ctx.world(), casterCells);
        }
        if (!plan.ok()) throw new OpFailure(plan.error());
        List<Vec> targets = new ArrayList<>();
        for (int[] c : plan.cells()) targets.add(MagicBody.centerOf(c));
        int[] assignment = GeometryPlanner.assign(current, targets, f, shape.equals("ring"));
        for (int i = 0; i < bodies.size(); i++) {
            MagicBody b = bodies.get(i);
            int[] cell = plan.cells().get(assignment[i]);
            b.setGoal(Goal.fixed(MagicBody.centerOf(cell), speed, force, Goal.Purpose.ARRANGE));
            b.plannedCell = cell;
        }
        expectArrival(task, bodies, ctx, speed);
    }

    private static void rotate(Task task, List<MagicBody> bodies, Ctx ctx) {
        Instruction ins = task.instruction();
        double base = ctx.t().spinDegreesPerTick();
        boolean updated = false;
        for (MagicBody b : bodies) {
            b.alignToGrid = false;
            if (ins.manner.relative()) {
                double current = Math.abs(b.spinTarget) > 1e-6 ? b.spinTarget : base;
                updated |= Math.abs(b.spinTarget) > 1e-6;
                b.spinTarget = current * ins.manner.speed();
            } else {
                updated |= Math.abs(b.spinTarget) > 1e-6;
                b.spinTarget = base * ins.manner.speed();   // replaces, never stacks, an existing rotation
            }
            b.spinTarget = clamp(b.spinTarget, -ctx.t().maxSpinDegreesPerTick(), ctx.t().maxSpinDegreesPerTick());
        }
        complete(task, updated ? "Rotation adjusted." : "Rotating.");
    }

    private static void still(Task task, List<MagicBody> bodies) {
        String of = task.instruction().ofOperation;
        boolean rotation = of == null || of.equals("rotate");
        boolean translation = of == null || !of.equals("rotate");
        for (MagicBody b : bodies) {
            if (rotation && Math.abs(b.spinTarget) > 1e-6) {
                b.pausedSpin = b.spinTarget;
                b.spinTarget = 0;
            }
            if (translation) {
                if (b.goal != null && b.goal.purpose() != Goal.Purpose.HOLD) b.pausedGoal = b.goal;
                b.setGoal(Goal.fixed(b.pos, 0.6, 1.2, Goal.Purpose.HOLD));
                b.vel = b.vel.scale(0.3);
                b.steady = true;
            }
        }
        complete(task, of == null ? "Still." : "Stopped " + gerund(of) + ".");
    }

    private static void resume(Task task, List<MagicBody> bodies) {
        int resumed = 0;
        for (MagicBody b : bodies) {
            if (b.pausedGoal != null) {
                b.setGoal(b.pausedGoal);
                b.pausedGoal = null;
                b.steady = false;
                resumed++;
            }
            if (Math.abs(b.pausedSpin) > 1e-6 && (task.instruction().ofOperation == null || task.instruction().ofOperation.equals("rotate"))) {
                b.spinTarget = b.pausedSpin;
                b.pausedSpin = 0;
                resumed++;
            }
        }
        if (resumed == 0) complete(task, "There's nothing paused to continue.");
        else complete(task, "Continuing.");
    }

    /** Converts to permanent blocks only after each body has aligned and settled in its cell (spec §14). */
    private static void bind(Task task, List<MagicBody> bodies, Ctx ctx) {
        Set<String> used = new HashSet<>();
        int pending = 0;
        for (MagicBody b : bodies) {
            int[] cell = b.plannedCell != null ? b.plannedCell : MagicBody.cellOf(base(b, ctx.frame()));
            cell = uniqueCell(cell, used, b, ctx);
            String problem = cell == null ? "no free block space nearby" : ctx.world().placementProblem(cell, b, ctx.magic().casterId);
            if (problem != null) {
                b.bindState = MagicBody.BindState.FAILED;
                b.bindFailure = problem;
                task.problems.add(problem);
                continue;
            }
            used.add(key(cell));
            b.bindCell = cell;
            b.spinTarget = 0;
            b.alignToGrid = true;
            b.setGoal(Goal.fixed(MagicBody.centerOf(cell), 0.55, 0.8, Goal.Purpose.BIND));
            b.bindState = MagicBody.BindState.PENDING;
            pending++;
        }
        if (pending == 0) throw new OpFailure("Unable to bind here: " + task.problems.get(0) + ".");
        task.deadline = task.startedTick + 260;
    }

    private static int[] uniqueCell(int[] cell, Set<String> used, MagicBody b, Ctx ctx) {
        if (!used.contains(key(cell))) return cell;
        int[][] around = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 2, 0}};
        for (int[] d : around) {
            int[] c = {cell[0] + d[0], cell[1] + d[1], cell[2] + d[2]};
            if (!used.contains(key(c)) && !ctx.world().solid(c[0], c[1], c[2])) return c;
        }
        return null;
    }

    // ------------------------------------------------------------------ completion

    static void checkCompletion(Task task, Ctx ctx) {
        String op = task.op();
        List<MagicBody> live = new ArrayList<>();
        int gone = 0, superseded = 0;
        for (String id : task.bodyIds) {
            Optional<MagicBody> ob = ctx.world().body(id);
            if (ob.isEmpty() || !ob.get().alive()) {
                gone++;
                continue;
            }
            MagicBody b = ob.get();
            Integer v = task.goalVersions.get(id);
            if (!op.equals("create") && !op.equals("bind") && v != null && v != b.goalVersion) {
                superseded++;
                continue;
            }
            live.add(b);
        }
        long now = ctx.magic().now;
        int total = task.bodyIds.size();

        switch (op) {
            case "create" -> {
                boolean formed = live.stream().allMatch(b -> b.formTicks >= b.formTotal);
                if (formed || now > task.deadline)
                    complete(task, cap(count(total)) + " " + noun(task.instruction().target.material(), total) + " formed.");
            }
            case "bind" -> {
                long bound = task.bodyIds.stream().map(id -> ctx.world().body(id)).filter(o -> o.isEmpty() || o.get().terminal == MagicBody.Terminal.BOUND).count();
                long failed = live.stream().filter(b -> b.bindState == MagicBody.BindState.FAILED).count() + task.problems.size();
                boolean waiting = live.stream().anyMatch(b -> b.bindState == MagicBody.BindState.PENDING);
                if (!waiting || now > task.deadline) {
                    String reason = live.stream().filter(b -> b.bindFailure != null).map(b -> b.bindFailure).findFirst()
                            .orElse(task.problems.isEmpty() ? null : task.problems.get(0));
                    if (waiting) reason = "Target obstructed";
                    if (failed == 0 && !waiting) complete(task, (bound == 1 ? cap(noun(materialOf(task), 1)) : cap(count((int) bound)) + " " + noun(materialOf(task), (int) bound)) + " bound in place.");
                    else if (bound == 0) fail(task, "Unable to bind here: " + reason + ".");
                    else complete(task, bound + " of " + total + " bound; unable to bind the rest: " + reason + ".");
                }
            }
            default -> {
                if (!MOVEMENT.contains(op)) return;
                if (live.isEmpty()) {
                    if (superseded > 0) interrupt(task);
                    else fail(task, "The objects are gone.");
                    return;
                }
                boolean all = live.stream().allMatch(b -> b.arrived(ctx.frame(), ctx.t().arriveDistance()) && !b.busyAppearing());
                if (all) complete(task, doneLine(task, live.size() + superseded + gone));
                else if (now > task.deadline) complete(task, doneLine(task, total) + " Target obstructed.");
            }
        }
    }

    private static String doneLine(Task task, int n) {
        Instruction ins = task.instruction();
        if (task.outcome != null) return task.outcome;
        String what = n == 1 ? cap(noun(materialOf(task), 1)) : cap(count(n)) + " " + noun(materialOf(task), n);
        return switch (ins.operation) {
            case "raise" -> what + " raised.";
            case "lower" -> what + " lowered.";
            case "pull" -> what + " drawn closer.";
            case "push" -> what + " pushed.";
            case "hold" -> "Holding " + count(n) + " " + noun(materialOf(task), n) + ".";
            case "follow" -> what + " following you.";
            case "arrange" -> "Arranged into a " + (ins.shape == null ? "line" : ins.shape) + ".";
            default -> what + " moved.";
        };
    }

    private static String materialOf(Task task) {
        for (TargetHandle h : task.step.targets()) if (h.material() != null) return h.material();
        return "stone";
    }

    private static void expectArrival(Task task, List<MagicBody> bodies, Ctx ctx, double speed) {
        double far = 0;
        for (MagicBody b : bodies) {
            Vec t = b.goal == null ? null : b.goal.target(ctx.frame());
            if (t != null) far = Math.max(far, t.distanceTo(b.pos));
        }
        double perTick = Math.max(0.05, ctx.t().maxSpeed() * speed);
        task.deadline = task.startedTick + 60 + ctx.t().detachTicks() + (long) (far / perTick * 2.5);
    }

    private static void complete(Task task, String line) {
        task.state = Task.State.COMPLETED;
        task.outcome = line;
    }

    private static void interrupt(Task task) {
        task.state = Task.State.INTERRUPTED;
        task.outcome = null; // the newer instruction speaks for itself
    }

    private static void fail(Task task, String why) {
        task.state = Task.State.FAILED;
        task.outcome = why;
    }

    // ------------------------------------------------------------------ places & goals

    /** Goal positions for n objects at a resolved place. Returns null if the place has no usable anchor. */
    private static List<Goal> placeGoals(ResolvedPlace d, int n, boolean tracking, double speed, double force, Goal.Purpose purpose,
                                         Ctx ctx, Instruction ins, List<MagicBody> bodies) {
        if (d == null) return null;
        CasterFrame f = ctx.frame();
        SpatialRelation rel = d.relation();
        String formation = rel == SpatialRelation.AROUND ? "ring" : n <= 5 ? "line" : "cluster";
        double spacing = 1.3;
        List<Vec> offs = GeometryPlanner.formation(formation, n, spacing);
        if (rel == SpatialRelation.AROUND) offs = ring(n, 2.4);

        if (d.mode() == AnchorMode.FOLLOW_CASTER) {
            Vec centre = selfOffset(rel, ctx);
            List<Goal> out = new ArrayList<>();
            for (Vec o : offs) {
                Vec local = rel == SpatialRelation.AROUND ? centre.add(o.x(), 0, o.z()) : centre.add(o.x(), o.y(), o.z());
                out.add(tracking ? Goal.caster(local, speed, force, purpose)
                        : Goal.fixed(clampToRange(f.local(local), ctx), speed, force, purpose));
            }
            return out;
        }
        if (d.mode() == AnchorMode.FOLLOW_GAZE) {
            List<Goal> out = new ArrayList<>();
            Vec r = f.cardinalRight();
            for (Vec o : offs) out.add(new Goal(Goal.Anchor.GAZE, null, r.scale(o.x()).add(0, 0.9 + o.y(), 0), speed, force, purpose));
            return out;
        }
        Vec centre = anchorPoint(d, ctx, null);
        return fixedFormation(clampToRange(centre, ctx), offs, f, speed, force, purpose);
    }

    /** Where, relative to the caster, "above me", "behind me", ... are. Always clear of the caster's body. */
    private static Vec selfOffset(SpatialRelation rel, Ctx ctx) {
        double a = ctx.s().defaults().approachDistance();
        return switch (rel) {
            case ABOVE, ONTO -> new Vec(0, 3.1, 0.7);
            case BELOW -> new Vec(0, 0.6, a);
            case BEHIND -> new Vec(0, 1.4, -(a + 0.6));
            case FRONT -> new Vec(0, 1.4, a + 0.6);
            case BESIDE -> new Vec(1.9, 1.3, 0.3);
            case AROUND -> new Vec(0, 1.2, 0);
            case AWAYFROM -> new Vec(0, 1.4, a + 4);
            default -> new Vec(0, 1.3, a + 0.4);  // near / to / toward me
        };
    }

    /** A world point for a fixed place ("there", "here", "across the creek", "above that"). */
    private static Vec anchorPoint(ResolvedPlace d, Ctx ctx, String shape) {
        CasterFrame f = ctx.frame();
        Vec p = CasterMagic.toVec(d.snapshot());
        if (d.mode() == AnchorMode.FOLLOW_CASTER) {
            if (shape != null && d.relation() == SpatialRelation.AROUND) return f.feet().add(0, 0.5, 0);
            // building relative to the caster: at ground level, one step further out than a hovering hold
            if (shape != null) return f.local(selfOffset(d.relation(), ctx).withY(0.5)).add(f.forward().scale(d.relation() == SpatialRelation.FRONT ? 1.0 : 0));
            return f.local(selfOffset(d.relation(), ctx));
        }
        if (d.relation() == SpatialRelation.HERE) return f.feet().add(f.forward().scale(1.8)).add(0, 1.4, 0);
        Vec towardCaster = f.feet().sub(p).horizontal().normalize();
        return switch (d.relation()) {
            case ABOVE -> p.add(0, 2.0, 0);
            case BELOW -> p.add(0, -1.0, 0);
            case BESIDE -> p.add(f.cardinalRight().scale(1.5)).add(0, 0.9, 0);
            case FRONT -> p.add(towardCaster.scale(1.5)).add(0, 0.9, 0);
            case BEHIND -> p.add(towardCaster.scale(-1.5)).add(0, 0.9, 0);
            default -> p.add(0, 0.9, 0); // there, onto, to, across, at
        };
    }

    private static List<Goal> fixedFormation(Vec centre, List<Vec> offs, CasterFrame f, double speed, double force, Goal.Purpose p) {
        Vec r = f.cardinalRight(), fw = f.cardinalForward();
        List<Goal> out = new ArrayList<>();
        for (Vec o : offs) out.add(Goal.fixed(centre.add(r.scale(o.x())).add(0, o.y(), 0).add(fw.scale(o.z())), speed, force, p));
        return out;
    }

    private static List<Vec> ring(int n, double minRadius) {
        List<Vec> out = new ArrayList<>();
        double r = Math.max(minRadius, n * 1.3 / (2 * Math.PI));
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            out.add(new Vec(Math.cos(a) * r, 0, Math.sin(a) * r));
        }
        return out;
    }

    private static void assignGoals(List<MagicBody> bodies, List<Goal> goals, Ctx ctx, boolean ring) {
        List<Vec> from = new ArrayList<>(), to = new ArrayList<>();
        for (MagicBody b : bodies) from.add(base(b, ctx.frame()));
        for (Goal g : goals) to.add(g.target(ctx.frame()));
        int[] a = GeometryPlanner.assign(from, to, ctx.frame(), ring);
        for (int i = 0; i < bodies.size(); i++) bodies.get(i).setGoal(goals.get(a[i] >= 0 ? a[i] : i % goals.size()));
    }

    /** Relative move from wherever the body is heading now; tracking goals keep tracking (offset changes). */
    private static void shiftGoal(MagicBody b, Ctx ctx, Vec delta, double speed, double force) {
        Goal g = b.goal;
        if (g != null && g.anchor() == Goal.Anchor.CASTER) {
            CasterFrame f = ctx.frame();
            Vec localDelta = new Vec(delta.dot(f.right()), delta.y(), delta.dot(f.forward()));
            b.setGoal(new Goal(Goal.Anchor.CASTER, null, g.offset().add(localDelta), speed, force, Goal.Purpose.HOLD));
        } else if (g != null && g.anchor() == Goal.Anchor.GAZE) {
            b.setGoal(new Goal(Goal.Anchor.GAZE, null, g.offset().add(delta), speed, force, Goal.Purpose.MOVE));
        } else {
            b.setGoal(Goal.fixed(clampToRange(base(b, ctx.frame()).add(delta), ctx), speed, force, Goal.Purpose.MOVE));
        }
    }

    /** Where the body is heading (its goal) or, if idle, where it is. */
    static Vec base(MagicBody b, CasterFrame f) {
        if (b.goal != null && b.goal.purpose() != Goal.Purpose.SETTLE) {
            Vec t = b.goal.target(f);
            if (t != null) return t;
        }
        return b.pos;
    }

    private static Vec clampToRange(Vec p, Ctx ctx) {
        Vec feet = ctx.frame().feet();
        Vec d = p.sub(feet);
        double max = ctx.t().maxMoveDistance();
        return d.length() > max ? feet.add(d.scale(max / d.length())) : p;
    }

    // ------------------------------------------------------------------ text helpers

    static TargetHandle handle(MagicBody b) {
        return new TargetHandle(TargetHandle.Kind.MAGIC_OBJECT, b.id, b.material, new Position(b.pos.x(), b.pos.y(), b.pos.z()),
                true, null, prettyBlock(b.blockKey));
    }

    static String prettyBlock(String key) {
        String k = key == null ? "block" : key;
        int c = k.indexOf(':');
        return (c >= 0 ? k.substring(c + 1) : k).replace('_', ' ');
    }

    private static final String[] WORDS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve"};

    static String count(int n) {
        return n >= 0 && n < WORDS.length ? WORDS[n] : Integer.toString(n);
    }

    static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String noun(String material, int n) {
        if ("stone".equals(material)) return n == 1 ? "stone" : "stones";
        String m = material == null ? "block" : material;
        return m + (n == 1 ? " block" : " blocks");
    }

    private static String gerund(String op) {
        return switch (op) {
            case "rotate" -> "rotating";
            case "move" -> "moving";
            case "raise" -> "rising";
            case "follow" -> "following";
            default -> op.toLowerCase(Locale.ROOT);
        };
    }

    private static String key(int[] c) {
        return c[0] + "," + c[1] + "," + c[2];
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static final class OpFailure extends RuntimeException {
        OpFailure(String m) {
            super(m);
        }
    }

    /** Whether a later "and" step must wait for an earlier one (see {@link CasterMagic} class docs). */
    static boolean mustWait(Resolution.ResolvedStep prev, Resolution.ResolvedStep cur,
                            dev.magicmod.magic.core.language.OperationRegistry ops) {
        Set<String> a = new HashSet<>();
        for (TargetHandle h : prev.targets()) a.add(h.id());
        boolean shares = false;
        for (TargetHandle h : cur.targets()) if (a.contains(h.id())) shares = true;
        if (!shares) return false;
        var pd = ops.require(prev.instruction().operation);
        var cd = ops.require(cur.instruction().operation);
        if (pd.createsMatter()) return true;
        if (Set.of("bind", "release", "dispel").contains(cd.id())) return true;
        return pd.conflictsWith(cd);
    }

    static boolean supported(Ast.Instruction ins) {
        return SUPPORTED.contains(ins.operation);
    }
}
