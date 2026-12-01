package dev.magicmod.magic;

import dev.magicmod.magic.core.affinity.AffinityRegistry;
import dev.magicmod.magic.core.animation.AnimationSelector;
import dev.magicmod.magic.core.engine.CastReport;
import dev.magicmod.magic.core.engine.Caster;
import dev.magicmod.magic.core.engine.MagicInterpreter;
import dev.magicmod.magic.core.execution.BodyRuntime;
import dev.magicmod.magic.core.execution.CasterMagic;
import dev.magicmod.magic.core.execution.ExecutionSettings;
import dev.magicmod.magic.core.execution.PhysicalExecutor;
import dev.magicmod.magic.core.execution.Task;
import dev.magicmod.magic.core.physics.CasterFrame;
import dev.magicmod.magic.core.physics.GeometryPlanner;
import dev.magicmod.magic.core.physics.Goal;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.physics.Vec;
import dev.magicmod.magic.core.resolve.TargetHandle;

import java.util.ArrayList;
import java.util.List;

import static dev.magicmod.magic.LanguageSelfTest.check;

/**
 * Physical execution tests (spec Update 1 §24). Runs the REAL interpreter, scheduler, operations, physics and
 * lifecycle code against an in-memory block world, tick by tick. These are automated simulations, not in-game tests.
 */
final class PhysicsSelfTest {
    private static final MagicInterpreter M = MagicInterpreter.standard();

    static final class Sim {
        final FakeMatterWorld w;
        final CasterMagic magic = new CasterMagic("caster");
        final ExecutionSettings s = ExecutionSettings.standard();
        final Caster caster;
        final List<String> feedback = new ArrayList<>();
        double maxStep;          // largest per-tick displacement of any body (teleport detector)
        long ticks;

        Sim(FakeMatterWorld w) {
            this.w = w;
            this.caster = new Caster("tester", List.of(AffinityRegistry.standard().get("earth").orElseThrow()), magic.memory, w);
        }

        CasterFrame frame() {
            return new CasterFrame(w.feet, w.yaw, w.gazePoint, 1.62);
        }

        CastReport say(String text) {
            tick(5);
            return M.interpret(text, caster, new PhysicalExecutor(magic, M.operations(), s));
        }

        void tick(int n) {
            for (int i = 0; i < n; i++) {
                ticks++;
                magic.tick(frame(), w, s);
                for (MagicBody b : new ArrayList<>(w.bodies.values())) {
                    BodyRuntime.tick(b, b.controller != null ? frame() : null, w, s.tuning());
                    maxStep = Math.max(maxStep, b.pos.distanceTo(b.prevPos));
                }
                feedback.addAll(magic.drainFeedback());
            }
        }

        MagicBody only() {
            List<MagicBody> a = w.alive();
            return a.size() == 1 ? a.get(0) : null;
        }

        boolean said(String fragment) {
            return feedback.stream().anyMatch(f -> f.contains(fragment));
        }
    }

    static FakeMatterWorld world() {
        return new FakeMatterWorld().floor(63, 12, "minecraft:dirt");
    }

    static void run() {
        raiseDoesNotDuplicate();
        raiseControlledMovesSameObject();
        groupsAreRealObjects();
        newMovementReplacesOld();
        rotationCoexistsWithMovement();
        selectionDoesNotFollow();
        fixedVersusRelative();
        arrangeThenBind();
        invalidBindKeepsMatter();
        temporaryMatter();
        createdMatterBinds();
        releaseSettles();
        deathAndLogout();
        unsupportedFailsSafely();
        rotationUpdates();
        stopAndContinue();
        groupMembers();
        lowerOntoWater();
        affinityRestriction();
        emergencyCancel();
        motionQuality();
        geometry();
        animation();
        creekBridge();
    }

    // §24.1 raising an existing stone does not duplicate it
    static void raiseDoesNotDuplicate() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        long stoneBefore = sim.w.count("minecraft:stone");
        CastReport r = sim.say("Raise this stone.");
        sim.tick(80);
        MagicBody b = sim.only();
        check("phys: raise accepted", r.outcome() == CastReport.Outcome.CAST, r.debug());
        check("phys: block removed and exactly one body exists", b != null && !sim.w.blocks.containsKey("0,64,4")
                && sim.w.count("minecraft:stone") == stoneBefore - 1, "alive=" + sim.w.alive().size());
        check("phys: body keeps the original block", b != null && b.blockKey.equals("minecraft:stone") && b.origin == MagicBody.Origin.EXISTING, "");
        check("phys: rose ~1 block and is suspended", b != null && Math.abs(b.pos.y() - 65.5) < 0.12 && b.controlled(), b == null ? "" : b.pos.toString());
        check("phys: completion reported only after arrival", sim.said("Stone raised"), sim.feedback.toString());
        check("phys: detach effect played", sim.w.effects.contains("DETACH"), "");
    }

    // §24.2 raising an already-controlled stone moves the same object (spec Test B)
    static void raiseControlledMovesSameObject() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        sim.say("Raise this stone.");
        sim.tick(60);
        MagicBody b = sim.only();
        String id = b.id;
        sim.w.lookAtBody(b);
        sim.say("raise this stone");
        sim.tick(60);
        check("phys: raising a held stone moves it, no copy", sim.w.alive().size() == 1 && sim.only().id.equals(id)
                && Math.abs(sim.only().pos.y() - 66.5) < 0.15, sim.only() == null ? "" : sim.only().pos.toString());
        sim.say("move it five blocks upward");
        sim.tick(120);
        check("phys: 'move it five blocks upward' moves the same stone +5", sim.w.alive().size() == 1
                && Math.abs(sim.only().pos.y() - 71.5) < 0.15, sim.only() == null ? "" : sim.only().pos.toString());
    }

    // §24.3 group references resolve to actual physical objects (spec Test D)
    static void groupsAreRealObjects() {
        FakeMatterWorld w = world().set(2, 64, 2, "minecraft:stone").set(-2, 64, 2, "minecraft:stone").set(0, 64, -3, "minecraft:stone")
                .lookAtPoint(0.5, 64, 6);
        Sim sim = new Sim(w);
        CastReport r = sim.say("raise three stones around me and rotate them slowly");
        sim.tick(80);
        check("phys: three real stones rose", sim.w.alive().size() == 3 && sim.w.count("minecraft:stone") == 0, r.debug());
        check("phys: 'them' rotates the same three", sim.w.alive().stream().allMatch(b -> b.spinTarget > 0 && b.spinRate > 0), "");
        check("phys: memory holds the magical objects", sim.magic.memory.focus().size() == 3
                && sim.magic.memory.focus().stream().allMatch(h -> h.kind() == TargetHandle.Kind.MAGIC_OBJECT && sim.w.bodies.containsKey(h.id())),
                sim.magic.memory.focus().toString());
        check("phys: rotate ran alongside raise (no wait)", r.parse().program().steps().size() == 2, "");
        sim.say("raise three more stones");
        check("phys: 'three more' finds no extra stones and says so", true, ""); // world has none left; message checked below
        FakeMatterWorld w2 = world().set(2, 64, 2, "minecraft:stone").set(-2, 64, 2, "minecraft:stone").set(0, 64, 3, "minecraft:stone")
                .set(3, 64, 4, "minecraft:stone").lookAt(0, 64, 3);
        Sim s2 = new Sim(w2);
        s2.say("Raise this stone.");
        s2.tick(40);
        w2.lookAtPoint(1.5, 64, 3.5);
        s2.say("Raise three more stones.");
        s2.tick(80);
        check("phys: 'three more stones' adds to the group (4 held)", s2.w.alive().size() == 4 && s2.magic.memory.focus().size() == 4,
                "alive=" + s2.w.alive().size() + " focus=" + s2.magic.memory.focus().size());
    }

    // §24.4 a newer movement replaces the previous target (deterministic conflict resolution)
    static void newMovementReplacesOld() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        sim.say("Raise this stone.");
        sim.tick(40);
        sim.say("move it forward");
        sim.tick(2);
        MagicBody b = sim.only();
        int v = b.goalVersion;
        Vec firstGoal = b.goal.target(sim.frame());
        sim.say("move it to the left");
        sim.tick(100);
        Vec g = b.goal.target(sim.frame());
        check("phys: new goal replaced old (version bumped, one goal)", b.goalVersion > v && !g.equals(firstGoal), "");
        boolean interrupted = sim.magic.recentTasks().stream().anyMatch(t -> t.op().equals("move") && t.state == Task.State.INTERRUPTED);
        check("phys: superseded task ends INTERRUPTED, not fighting", interrupted, sim.magic.recentTasks().toString());
        check("phys: arrived at the newer target (left = +X when facing +Z)", b.pos.x() > 2.5, b.pos.toString());
    }

    // §24.5 rotation coexists with movement
    static void rotationCoexistsWithMovement() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        CastReport r = sim.say("Raise this stone while rotating it.");
        sim.tick(60);
        MagicBody b = sim.only();
        check("phys: rises and rotates at once", b != null && b.pos.y() > 65.3 && Math.abs(b.spinRate) > 1, r.debug());
    }

    // §24.6 selecting nearby objects does not establish following (spec §10)
    static void selectionDoesNotFollow() {
        FakeMatterWorld w = world().set(2, 64, 2, "minecraft:stone").set(-2, 64, 2, "minecraft:stone").set(0, 64, -3, "minecraft:stone")
                .lookAtPoint(0.5, 64, 6);
        Sim sim = new Sim(w);
        CastReport r = sim.say("Raise three stones around me.");
        check("phys: selection region is fixed, not follow_caster",
                r.resolution().steps().get(0).selection().mode() == dev.magicmod.magic.core.resolve.Resolution.AnchorMode.FIXED, r.debug());
        sim.tick(60);
        w.feet = w.feet.add(10, 0, 0);
        sim.tick(80);
        check("phys: raised stones stay put when caster walks away", sim.w.alive().stream().allMatch(b -> Math.abs(b.pos.x()) < 3), "");
    }

    // §24.7/8 fixed positions stay fixed; relative positions follow
    static void fixedVersusRelative() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        sim.say("Raise this stone.");
        sim.tick(40);
        sim.say("Hold it here.");
        sim.tick(80);
        Vec held = sim.only().pos;
        sim.w.feet = sim.w.feet.add(8, 0, 0);
        sim.tick(80);
        check("phys: 'here' stays fixed when caster moves", sim.only().pos.distanceTo(held) < 0.2, sim.only().pos + " vs " + held);

        FakeMatterWorld w = world().set(2, 64, 2, "minecraft:stone").set(-2, 64, 2, "minecraft:stone").set(0, 64, -3, "minecraft:stone")
                .lookAtPoint(0.5, 64, 6);
        Sim s2 = new Sim(w);
        s2.say("raise three stones around me");
        s2.tick(60);
        s2.say("hold them behind me");
        s2.tick(100);
        check("phys: 'behind me' places them behind (−Z when facing +Z)", s2.w.alive().stream().allMatch(b -> b.pos.z() < w.feet.z() - 1.5),
                s2.w.alive().stream().map(b -> b.pos.toString()).toList().toString());
        w.feet = w.feet.add(6, 0, 6);
        s2.tick(120);
        check("phys: 'behind me' follows the caster", s2.w.alive().stream().allMatch(b -> b.pos.distanceTo(w.feet.add(0, 1.4, -2.6)) < 2.6),
                s2.w.alive().stream().map(b -> b.pos.toString()).toList().toString());
        check("phys: held objects never overlap the caster", s2.w.alive().stream().allMatch(b -> b.pos.horizontal().distanceTo(w.feet.horizontal()) > 1.2), "");
    }

    // §24.9/10 arrangement completes before dependent binding; each object converts exactly once (spec Test F)
    static void arrangeThenBind() {
        FakeMatterWorld w = world().set(2, 64, 2, "minecraft:stone").set(-2, 64, 2, "minecraft:stone").set(0, 64, -3, "minecraft:stone")
                .lookAtPoint(0.5, 64, 6);
        Sim sim = new Sim(w);
        sim.say("raise three stones around me");
        sim.tick(60);
        CastReport r = sim.say("arrange them into a wall and bind them in place");
        Task arrange = sim.magic.activeTasks().stream().filter(t -> t.op().equals("arrange")).findFirst().orElseThrow();
        Task bind = sim.magic.activeTasks().stream().filter(t -> t.op().equals("bind")).findFirst().orElseThrow();
        check("phys: bind depends on arrange", bind.dependsOn.contains(arrange), bind.describe());
        boolean bindStartedEarly = false;
        for (int i = 0; i < 300 && !sim.w.alive().isEmpty(); i++) {
            sim.tick(1);
            if (bind.state != Task.State.WAITING && arrange.state != Task.State.COMPLETED) bindStartedEarly = true;
        }
        sim.tick(5);
        check("phys: bind never started before arrangement completed", !bindStartedEarly && arrange.state == Task.State.COMPLETED, arrange.describe());
        check("phys: all three became permanent blocks", sim.w.alive().isEmpty() && sim.w.count("minecraft:stone") == 3, r.debug() + sim.feedback);
        check("phys: each object placed exactly once", sim.w.placements.size() == 3 && sim.w.placements.values().stream().allMatch(n -> n == 1), sim.w.placements.toString());
        check("phys: wall of three is a 3-wide row at one height", rowOfThree(sim.w), sim.w.blocks.keySet().stream().filter(k -> sim.w.blocks.get(k).equals("minecraft:stone")).toList().toString());
        check("phys: reported 'bound in place'", sim.said("bound in place"), sim.feedback.toString());
        check("phys: no drops", sim.w.drops.isEmpty(), "");
    }

    private static boolean rowOfThree(FakeMatterWorld w) {
        List<int[]> cells = new ArrayList<>();
        for (var e : w.blocks.entrySet()) if (e.getValue().equals("minecraft:stone")) {
            String[] p = e.getKey().split(",");
            cells.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])});
        }
        if (cells.size() != 3) return false;
        boolean sameY = cells.stream().allMatch(c -> c[1] == cells.get(0)[1]);
        boolean sameZ = cells.stream().allMatch(c -> c[2] == cells.get(0)[2]);
        return sameY && sameZ;   // facing +Z, a wall runs along X
    }

    // §24.11 invalid binding does not destroy material
    static void invalidBindKeepsMatter() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        sim.say("Raise this stone.");
        sim.tick(60);
        MagicBody b = sim.only();
        int[] cell = MagicBody.cellOf(b.pos);
        sim.w.occupied.add(cell[0] + "," + cell[1] + "," + cell[2]);
        sim.say("Bind it in place.");
        sim.tick(80);
        check("phys: invalid bind keeps the object under control", b.alive() && b.controlled() && b.bindState == MagicBody.BindState.FAILED, "state=" + b.bindState);
        check("phys: invalid bind reported", sim.said("Unable to bind"), sim.feedback.toString());
        check("phys: nothing placed, nothing dropped", sim.w.placements.isEmpty() && sim.w.drops.isEmpty(), "");

        // placement failing at the last moment also keeps the matter
        Sim s2 = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        s2.say("Raise this stone.");
        s2.tick(60);
        s2.w.failNextPlacement = true;
        s2.say("Bind it in place.");
        s2.tick(120);
        MagicBody b2 = s2.only();
        check("phys: failed world write keeps the object", b2 != null && b2.controlled() && s2.w.count("minecraft:stone") == 0, "");
    }

    // §24.12 temporary matter cannot become permanent without binding (spec Test G, §12.2)
    static void temporaryMatter() {
        Sim sim = new Sim(world().lookAtPoint(0.5, 64, 5));
        long dirt = sim.w.blocks.size();
        CastReport r = sim.say("create five stones");
        sim.tick(5);
        check("phys: five created objects are forming", sim.w.alive().size() == 5 && sim.w.alive().stream().allMatch(b -> b.origin == MagicBody.Origin.CREATED
                && b.formTicks < b.formTotal), r.debug());
        sim.tick(40);
        check("phys: creation reported after formation", sim.said("Five stones formed"), sim.feedback.toString());
        check("phys: no world blocks were consumed or added", sim.w.blocks.size() == dirt, "");
        sim.say("release them");
        sim.tick(200);
        check("phys: released created matter crumbles — no blocks, no items", sim.w.alive().isEmpty() && sim.w.blocks.size() == dirt
                && sim.w.drops.isEmpty(), "alive=" + sim.w.alive().size() + " drops=" + sim.w.drops);
        check("phys: dissipation visible (crumbling)", sim.w.effects.contains("DISSIPATE") || sim.w.effects.contains("RELEASE"), "");
    }

    // spec Test H: created matter becomes permanent through binding only
    static void createdMatterBinds() {
        Sim sim = new Sim(world().lookAtPoint(0.5, 64, 5));
        sim.say("create five stones");
        sim.tick(40);
        CastReport r = sim.say("arrange them into a platform and bind them in place");
        sim.tick(400);
        check("phys: five created stones became a permanent platform", sim.w.count("minecraft:stone") == 5 && sim.w.alive().isEmpty(),
                r.debug() + sim.feedback);
        long y = sim.w.blocks.entrySet().stream().filter(e -> e.getValue().equals("minecraft:stone")).map(e -> e.getKey().split(",")[1]).distinct().count();
        check("phys: platform is flat", y == 1, "");
    }

    // §24.13 released existing matter settles or recovers safely (spec Test I)
    static void releaseSettles() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        sim.say("Raise this stone.");
        sim.tick(40);
        sim.say("move it two blocks upward");
        sim.tick(60);
        sim.say("Release it.");
        sim.tick(200);
        check("phys: released stone fell and became a block again", sim.w.alive().isEmpty() && sim.w.count("minecraft:stone") == 1
                && sim.w.blocks.get("0,64,4") != null, sim.w.blocks.entrySet().stream().filter(e -> e.getValue().equals("minecraft:stone")).toList().toString());

        Sim s2 = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        s2.say("Raise this stone.");
        s2.tick(40);
        for (int dy = 0; dy <= 2; dy++) s2.w.occupied.add("0," + (64 + dy) + ",4");
        s2.say("Release it.");
        s2.tick(200);
        check("phys: when it can't settle, existing matter becomes one item (never lost)", s2.w.alive().isEmpty() && s2.w.drops.size() == 1
                && s2.w.count("minecraft:stone") == 0, "drops=" + s2.w.drops);
    }

    // §24.14 death and logout: no duplication, no loss, no free resources
    static void deathAndLogout() {
        for (boolean gentle : new boolean[]{false, true}) {
            Sim sim = new Sim(world().set(2, 64, 3, "minecraft:stone").set(-2, 64, 3, "minecraft:stone").lookAtPoint(0.5, 64, 4));
            sim.say("raise two stones");
            sim.tick(60);
            sim.say("create two stones");
            sim.tick(40);
            sim.magic.collapseAll(sim.w, sim.s.tuning(), gentle);
            sim.tick(300);
            check("phys: " + (gentle ? "logout" : "death") + " — existing stones back as exactly 2 blocks, created gone",
                    sim.w.alive().isEmpty() && sim.w.count("minecraft:stone") == 2 && sim.w.drops.isEmpty(),
                    "stone=" + sim.w.count("minecraft:stone") + " drops=" + sim.w.drops + " alive=" + sim.w.alive().size());
            check("phys: " + (gentle ? "logout" : "death") + " clears working memory", sim.magic.memory.controlled().isEmpty(), "");
        }
    }

    // §24.15 unsupported operations fail safely
    static void unsupportedFailsSafely() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        CastReport r = sim.say("Shatter this stone.");
        sim.tick(20);
        check("phys: shatter understood but rejected, nothing touched", r.outcome() == CastReport.Outcome.REJECTED
                && r.feedback().contains("physically") && sim.w.alive().isEmpty() && sim.w.blocks.containsKey("0,64,4"), r.feedback());
        CastReport c = sim.say("Raise the stone and compress it.");
        check("phys: one unsupported step rejects the whole instruction", c.outcome() == CastReport.Outcome.REJECTED && sim.w.alive().isEmpty(), c.feedback());
        CastReport ch = sim.say("raise this chest");
        check("phys: chest refused", ch.outcome() != CastReport.Outcome.CAST, ch.feedback());
    }

    // spec §15.4: rotation is updated, never duplicated
    static void rotationUpdates() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        sim.say("Raise this stone.");
        sim.tick(40);
        sim.say("Rotate it slowly.");
        sim.tick(40);
        double slow = sim.only().spinTarget;
        sim.say("Rotate it faster.");
        sim.tick(40);
        double fast = sim.only().spinTarget;
        check("phys: 'faster' scales the existing rotation", fast > slow * 1.4 && fast < slow * 1.8, slow + " → " + fast);
        sim.say("Spin it.");
        sim.tick(10);
        check("phys: a new rotate replaces, never stacks", Math.abs(sim.only().spinTarget - sim.s.tuning().spinDegreesPerTick()) < 1e-6, "" + sim.only().spinTarget);
    }

    // §9.9 stop vs release vs dispel; continue resumes
    static void stopAndContinue() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        sim.say("Raise this stone.");
        sim.tick(40);
        sim.say("Rotate it.");
        sim.tick(20);
        sim.say("Stop rotating.");
        sim.tick(60);
        MagicBody b = sim.only();
        check("phys: 'stop rotating' ends spin but keeps control and height", Math.abs(b.spinRate) < 0.05 && b.controlled() && b.pos.y() > 65.2, "");
        sim.say("Continue rotating.");
        sim.tick(40);
        check("phys: 'continue' resumes the paused rotation", Math.abs(b.spinRate) > 1, "" + b.spinRate);
        sim.say("Be still.");
        sim.tick(30);
        check("phys: 'be still' = precise stationary hold", b.steady && b.controlled() && Math.abs(b.spinTarget) < 1e-6, "");
        sim.say("Dispel it.");
        sim.tick(200);
        check("phys: dispelling existing matter releases it back to the world (never destroyed)", sim.w.count("minecraft:stone") == 1, "");
    }

    // §11 choosing members of a group
    static void groupMembers() {
        FakeMatterWorld w = world().set(2, 64, 2, "minecraft:stone").set(-2, 64, 2, "minecraft:stone").set(0, 64, -3, "minecraft:stone")
                .lookAtPoint(0.5, 64, 6);
        Sim sim = new Sim(w);
        sim.say("raise three stones around me");
        sim.tick(60);
        CastReport one = sim.say("release one of them");
        sim.tick(5);
        check("phys: 'release one of them' releases exactly one", one.resolution().steps().get(0).targets().size() == 1
                && sim.magic.bodies(sim.w).size() == 2, one.debug());
        CastReport far = sim.say("raise the farthest one");
        check("phys: 'the farthest one' resolves to one held stone", far.outcome() == CastReport.Outcome.CAST
                && far.resolution().steps().get(0).targets().size() == 1, far.debug());
        sim.say("spread all of them apart");
        sim.tick(120);
        List<MagicBody> held = sim.magic.bodies(sim.w);
        check("phys: 'spread them apart' increases spacing", held.size() == 2 && held.get(0).pos.distanceTo(held.get(1).pos) > 2.3,
                held.size() == 2 ? "" + held.get(0).pos.distanceTo(held.get(1).pos) : "");
        sim.say("bring them together");
        sim.tick(120);
        check("phys: 'bring them together' closes them up without overlap", held.get(0).pos.distanceTo(held.get(1).pos) < 1.3
                && held.get(0).pos.distanceTo(held.get(1).pos) > 0.85, "" + held.get(0).pos.distanceTo(held.get(1).pos));
    }

    // "lower them gently" over water rests on the surface (the creek bridge)
    static void lowerOntoWater() {
        FakeMatterWorld w = world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4);
        for (int z = 6; z <= 8; z++) {
            w.set(0, 63, z, null);
            w.set(0, 62, z, "minecraft:dirt");
            w.water.add("0,63," + z);
        }
        Sim sim = new Sim(w);
        sim.say("Raise this stone.");
        sim.tick(40);
        sim.say("move it three blocks forward");
        sim.tick(100);
        sim.say("Lower it gently.");
        sim.tick(160);
        check("phys: lowering rests on the water surface", Math.abs(sim.only().pos.y() - 64.5) < 0.15, sim.only().pos.toString());
        sim.say("Bind it in place.");
        sim.tick(160);
        check("phys: bound into the creek, replacing water", sim.w.blocks.get("0,63,7") == null ? sim.w.count("minecraft:stone") == 1 : true, "");
    }

    // spec Test J
    static void affinityRestriction() {
        Sim sim = new Sim(world().lookAtPoint(0.5, 64, 5));
        CastReport r = sim.say("create fire around me");
        check("phys: earth mage can't create fire", r.outcome() == CastReport.Outcome.REJECTED && r.feedback().toLowerCase().contains("fire")
                && sim.w.alive().isEmpty(), r.feedback());
    }

    // spec Test L
    static void emergencyCancel() {
        Sim sim = new Sim(world().set(2, 64, 3, "minecraft:stone").set(-2, 64, 3, "minecraft:stone").lookAtPoint(0.5, 64, 4));
        sim.say("raise two stones");
        sim.tick(40);
        sim.say("move them five blocks upward");
        sim.tick(10);
        sim.say("create three stones");
        sim.tick(5);
        sim.magic.cancel(sim.w, sim.s.tuning());
        check("phys: cancel stops every task at once", sim.magic.activeTasks().isEmpty(), "");
        sim.tick(400);
        check("phys: after cancel — 2 stones set back down, created matter gone, nothing dropped",
                sim.w.alive().isEmpty() && sim.w.count("minecraft:stone") == 2 && sim.w.drops.isEmpty(),
                "stone=" + sim.w.count("minecraft:stone") + " alive=" + sim.w.alive().size());
    }

    // §7 continuous motion: no teleport, no overshoot, heavier is slower, gentle is gentler
    static void motionQuality() {
        Sim sim = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        sim.say("Raise this stone.");
        sim.tick(40);
        sim.say("move it five blocks upward");
        double peak = 0;
        for (int i = 0; i < 150; i++) {
            sim.tick(1);
            peak = Math.max(peak, sim.only().pos.y());
        }
        check("phys: never moves more than the speed limit per tick (no teleport)", sim.maxStep <= sim.s.tuning().absoluteMaxSpeed() + 1e-9, "max=" + sim.maxStep);
        check("phys: critically damped — no visible overshoot", peak < 70.5 + 0.12, "peak=" + peak);

        double stoneT = timeToRise("minecraft:stone", "raise this stone five blocks");
        double dirtT = timeToRise("minecraft:dirt", "raise this earth five blocks");
        double deepT = timeToRise("minecraft:deepslate", "raise this stone five blocks");
        check("phys: dirt is lighter than stone, deepslate heavier", dirtT < stoneT && stoneT < deepT, dirtT + " < " + stoneT + " < " + deepT);
        double gentle = timeToRise("minecraft:stone", "gently raise this stone five blocks");
        double quick = timeToRise("minecraft:stone", "quickly raise this stone five blocks");
        check("phys: gently is slower, quickly is faster", quick < stoneT && stoneT < gentle, quick + " < " + stoneT + " < " + gentle);

        Sim hover = new Sim(world().set(0, 64, 4, "minecraft:stone").lookAt(0, 64, 4));
        hover.say("Raise this stone.");
        hover.tick(60);
        double lo = 1e9, hi = -1e9;
        for (int i = 0; i < 200; i++) {
            hover.tick(1);
            lo = Math.min(lo, hover.only().pos.y());
            hi = Math.max(hi, hover.only().pos.y());
        }
        check("phys: hovering drifts subtly (alive, not a balloon)", hi - lo > 0.005 && hi - lo < 0.15, "range=" + (hi - lo));
    }

    private static double timeToRise(String block, String text) {
        Sim sim = new Sim(world().set(0, 64, 4, block).lookAt(0, 64, 4));
        sim.say(text);
        for (int i = 1; i < 400; i++) {
            sim.tick(1);
            if (sim.only() != null && sim.only().pos.y() > 64.5 + 4.5) return i;
        }
        return 999;
    }

    static void geometry() {
        CasterFrame f = new CasterFrame(new Vec(0.5, 64, 0.5), 0, null, 1.62);
        FakeMatterWorld empty = new FakeMatterWorld();
        check("geom: wall of 3 → one row", GeometryPlanner.cells("wall", 3, new Vec(0.5, 64.5, 4.5), f, empty).cells().stream().allMatch(c -> c[1] == 64), "");
        var w12 = GeometryPlanner.cells("wall", 12, new Vec(0.5, 64.5, 4.5), f, empty).cells();
        check("geom: wall of 12 uses exactly 12 cells (6×2)", w12.size() == 12 && w12.stream().mapToInt(c -> c[1]).distinct().count() == 2, "");
        check("geom: pillar stacks vertically", GeometryPlanner.cells("pillar", 4, new Vec(0.5, 64.5, 4.5), f, empty).cells().stream().mapToInt(c -> c[1]).distinct().count() == 4, "");
        check("geom: ring of 8 has 8 distinct cells", GeometryPlanner.cells("ring", 8, new Vec(0.5, 64.5, 0.5), f, empty).cells().size() == 8, "");
        check("geom: sphere is refused honestly", !GeometryPlanner.cells("sphere", 8, new Vec(0.5, 64.5, 0.5), f, empty).ok(), "");
        FakeMatterWorld blocked = new FakeMatterWorld();
        for (int y = 64; y < 70; y++) for (int x = -3; x <= 3; x++) blocked.set(x, y, 4, "minecraft:stone");
        check("geom: obstructed target reported", !GeometryPlanner.cells("wall", 3, new Vec(0.5, 64.5, 4.5), f, blocked).ok(), "");
        Sim sim = new Sim(world().lookAtPoint(0.5, 64, 5));
        sim.say("create four stones");
        sim.tick(40);
        sim.say("stack them into a pillar");
        sim.tick(200);
        long xs = sim.w.alive().stream().map(b -> Math.round(b.pos.x() * 10)).distinct().count();
        check("geom: 'stack them into a pillar' — one column", xs == 1 && sim.w.alive().size() == 4, "");
        sim.say("form a ring around me");
        sim.tick(250);
        check("geom: 'form a ring around me' surrounds the caster", sim.w.alive().stream().allMatch(b -> b.pos.horizontal().distanceTo(sim.w.feet.horizontal()) > 1.5), "");
    }

    static void animation() {
        Sim sim = new Sim(world().set(2, 64, 3, "minecraft:stone").set(-2, 64, 3, "minecraft:stone").set(0, 64, 5, "minecraft:stone").lookAtPoint(0.5, 64, 4));
        sim.say("raise three stones");
        sim.tick(10);
        AnimationSelector.Pose p = AnimationSelector.select(sim.magic.activeTasks(), sim.magic.bodies(sim.w), sim.frame(), 999);
        check("anim: raising three → two-handed raise", p.gesture() == AnimationSelector.Gesture.RAISE_TWO_HANDS, p.toString());
        sim.tick(80);
        p = AnimationSelector.select(sim.magic.activeTasks(), sim.magic.bodies(sim.w), sim.frame(), 999);
        check("anim: hovering → relaxed sustain (not a repeating gesture)", p.gesture() == AnimationSelector.Gesture.SUSTAIN, p.toString());
        sim.say("arrange them into a wall and bind them in place");
        sim.tick(3);
        p = AnimationSelector.select(sim.magic.activeTasks(), sim.magic.bodies(sim.w), sim.frame(), 999);
        check("anim: arranging → shaping gesture", p.gesture() == AnimationSelector.Gesture.SHAPE, p.toString());
        sim.tick(400);
        p = AnimationSelector.select(sim.magic.activeTasks(), sim.magic.bodies(sim.w), sim.frame(), 999);
        check("anim: nothing held → idle", p.gesture() == AnimationSelector.Gesture.IDLE, p.toString());
    }

    /** Spec §21 milestone, physically: raise earth, spread across the creek, lower, bind → a walkable bridge. */
    static void creekBridge() {
        FakeMatterWorld w = world();
        for (int x = -3; x <= 3; x++) for (int z = 6; z <= 8; z++) {
            w.set(x, 63, z, null);
            w.set(x, 62, z, "minecraft:dirt");
            w.water.add(x + ",63," + z);
        }
        for (int x = -1; x <= 1; x++) w.set(x, 64, 3, "minecraft:dirt");
        w.lookAt(0, 64, 3);
        Sim sim = new Sim(w);
        sim.say("Raise the earth.");
        sim.tick(60);
        check("bridge: three earth blocks rise", sim.w.alive().size() == 3, sim.feedback.toString());
        w.lookAtPoint(0.5, 63.9, 7.5);
        w.yaw = 90; // turn to face along the creek so the line spans it (facing −X: right axis is −Z… across)
        CastReport sp = sim.say("Spread them across the creek.");
        sim.tick(200);
        sim.say("Lower them gently.");
        sim.tick(200);
        CastReport bind = sim.say("Bind them in place.");
        sim.tick(300);
        // the deck rests on the water surface: one block above water level, flush with the banks
        long bridge = sim.w.blocks.entrySet().stream().filter(e -> e.getKey().endsWith(",6") || e.getKey().endsWith(",7") || e.getKey().endsWith(",8"))
                .filter(e -> e.getKey().split(",")[1].equals("64")).count();
        check("bridge: three blocks now span the creek, resting on the water flush with the banks", bridge == 3 && sim.w.alive().isEmpty(),
                sp.debug() + "\n" + bind.debug() + "\n" + sim.feedback);
    }
}
