package dev.magicmod.magic.core.resolve;

import dev.magicmod.magic.core.language.Ast;
import dev.magicmod.magic.core.language.Ast.Instruction;
import dev.magicmod.magic.core.language.Ast.QuantityKind;
import dev.magicmod.magic.core.language.Ast.RefKind;
import dev.magicmod.magic.core.language.Ast.SpatialPhrase;
import dev.magicmod.magic.core.language.Ast.SpatialRelation;
import dev.magicmod.magic.core.language.Ast.TargetPhrase;
import dev.magicmod.magic.core.language.OperationRegistry;
import dev.magicmod.magic.core.language.OperationRegistry.OperationDef;
import dev.magicmod.magic.core.resolve.Resolution.AnchorMode;
import dev.magicmod.magic.core.resolve.Resolution.ResolvedPlace;
import dev.magicmod.magic.core.resolve.Resolution.ResolvedStep;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/**
 * Stage 7: turns references ("this", "it", "them", "the earth", "above me") into concrete targets and places,
 * using the caster's working memory and the world as seen at the moment of speaking.
 *
 * Works on a scratch copy of memory so later steps in one utterance can refer to earlier outputs
 * ("Create five stones and arrange them in a line") without committing anything until execution.
 * Never guesses: ambiguous references produce {@link Resolution.Status#CLARIFY}.
 */
public final class Resolver {
    private final OperationRegistry ops;
    private final Limits limits;

    public Resolver(OperationRegistry ops, Limits limits) {
        this.ops = ops;
        this.limits = limits;
    }

    public Resolution resolve(Ast.Program program, WorkingMemory memory, WorldView world) {
        if (program.steps().size() > limits.maxStepsPerUtterance())
            return fail(Resolution.Status.REJECTED, "That is too many instructions at once (limit " + limits.maxStepsPerUtterance() + ").");
        WorkingMemory scratch = memory.copy();
        List<ResolvedStep> out = new ArrayList<>();
        int pending = 0;
        for (Ast.Step step : program.steps()) {
            Instruction ins = step.instruction();
            OperationDef def = ops.require(ins.operation);
            try {
                List<TargetHandle> targets;
                boolean createsNew = def.createsMatter();
                ResolvedPlace dest = ins.destination == null ? null : place(ins.destination, scratch, world);
                // a selection region is WHERE TO LOOK, captured once — never a continuously tracking place (spec §10)
                ResolvedPlace sel = ins.selection == null ? null : fixed(place(ins.selection, scratch, world));
                if (createsNew) {
                    targets = create(ins, dest, world, pending);
                    pending += targets.size();
                } else {
                    targets = targets(ins, def, scratch, world, sel);
                }
                for (TargetHandle t : targets) {
                    if (!t.manipulable()) throw new Fail(Resolution.Status.REJECTED, t.displayName() + " can't be moved by magic yet: " + t.reason() + ".");
                }
                if (targets.size() > limits.maxTargetsPerInstruction())
                    throw new Fail(Resolution.Status.REJECTED, "That would affect " + targets.size() + " things; the limit is "
                            + limits.maxTargetsPerInstruction() + ".");
                if (ins.until != null) {
                    // the event's references ("until I release it") are resolved against this step's output
                    validateUntil(ins.until.event());
                }
                List<TargetHandle> focusAfter = targets;
                if (ins.target != null && ins.target.additive()) {
                    LinkedHashMap<String, TargetHandle> merged = new LinkedHashMap<>();
                    for (TargetHandle h : scratch.focus()) merged.put(h.id(), h);
                    for (TargetHandle h : targets) merged.put(h.id(), h);
                    focusAfter = new ArrayList<>(merged.values());
                }
                out.add(new ResolvedStep(step, List.copyOf(targets), List.copyOf(focusAfter), createsNew, dest, sel));
                applyToScratch(def, targets, focusAfter, scratch);
            } catch (Fail f) {
                return fail(f.status, "Step " + (step.index() + 1) + " (" + ins.operation + "): " + f.getMessage());
            }
        }
        if (scratch.controlled().size() > limits.maxControlledObjects())
            return fail(Resolution.Status.REJECTED, "You can't control more than " + limits.maxControlledObjects() + " things at once.");
        return new Resolution(Resolution.Status.OK, List.copyOf(out), List.of());
    }

    /** Mirrors the executor's control bookkeeping so later steps see earlier steps' effects. */
    public static void applyToScratch(OperationDef def, List<TargetHandle> targets, List<TargetHandle> focusAfter, WorkingMemory m) {
        switch (def.id()) {
            case "release", "bind", "dispel", "destroy", "dissolve", "shatter", "disperse" -> m.uncontrol(targets);
            default -> {
                if (def.category() != OperationRegistry.Category.ENERGY) m.control(targets);
            }
        }
        m.setFocus(focusAfter);
    }

    private static ResolvedPlace fixed(ResolvedPlace p) {
        return p.mode() == AnchorMode.FIXED ? p : new ResolvedPlace(p.relation(), AnchorMode.FIXED, p.snapshot(), p.description());
    }

    private void validateUntil(Instruction event) {
        if (!event.operation.equals("release") && !event.operation.equals("dispel"))
            throw new Fail(Resolution.Status.REJECTED, "\"until\" currently supports \"until I release it\" only.");
    }

    // ------------------------------------------------------------------ targets

    private List<TargetHandle> create(Instruction ins, ResolvedPlace dest, WorldView world, int alreadyPending) {
        TargetPhrase t = ins.target;
        if (t.quantity().kind() != QuantityKind.EXACT)
            throw new Fail(Resolution.Status.REJECTED, "Say how much to create, e.g. \"create three stones\".");
        int n = t.quantity().count();
        if (n <= 0) throw new Fail(Resolution.Status.REJECTED, "Nothing to create.");
        if (n > limits.maxTargetsPerInstruction())
            throw new Fail(Resolution.Status.REJECTED, "Creating " + n + " objects exceeds the limit of " + limits.maxTargetsPerInstruction() + ".");
        Position at = dest != null ? dest.snapshot() : world.casterFront();
        List<TargetHandle> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(new TargetHandle(TargetHandle.Kind.PENDING_CREATION, "new-" + (alreadyPending + i + 1), t.material(), at, true, null,
                    "new " + t.material()));
        }
        return out;
    }

    private List<TargetHandle> targets(Instruction ins, OperationDef def, WorkingMemory scratch, WorldView world, ResolvedPlace sel) {
        TargetPhrase t = ins.target;
        if (t == null) return implicit(def, scratch, world);
        return switch (t.ref()) {
            case THIS, THAT -> gazeReference(t, scratch, world);
            case IT -> {
                List<TargetHandle> f = scratch.focus();
                if (f.isEmpty()) throw new Fail(Resolution.Status.REJECTED, "\"it\" doesn't refer to anything yet — look at something and say \"this\".");
                if (f.size() > 1 && t.superlative() != null) yield pick(f, t.superlative(), 1, world);
                if (f.size() > 1)
                    throw new Fail(Resolution.Status.CLARIFY, "\"it\" is ambiguous: " + f.size() + " things are in focus. Say \"them\", or look at one and say \"this\".");
                yield f;
            }
            case THEM -> {
                List<TargetHandle> f = scratch.focus();
                if (f.isEmpty()) throw new Fail(Resolution.Status.REJECTED, "\"them\" doesn't refer to anything yet.");
                // "one of them", "two of them", "the closest of them"
                if (t.quantity().kind() == QuantityKind.EXACT && t.quantity().count() < f.size())
                    yield pick(f, t.superlative() == null ? "closest" : t.superlative(), t.quantity().count(), world);
                if (t.superlative() != null) yield pick(f, t.superlative(), 1, world);
                yield f;
            }
            case EVERYTHING -> {
                List<TargetHandle> c = new ArrayList<>(scratch.controlled());
                if (c.isEmpty()) throw new Fail(Resolution.Status.REJECTED, "Nothing is under your control.");
                yield c;
            }
            case SELF -> throw new Fail(Resolution.Status.REJECTED, "Acting directly on yourself isn't possible with this magic yet.");
            case HERE, THERE, PLACE -> throw new Fail(Resolution.Status.REJECTED, "That names a place, not something to act on.");
            case NONE -> {
                if (!t.hasMaterial() && t.superlative() != null) {
                    // "move the closest one" — choose among what you already hold
                    List<TargetHandle> pool = !scratch.controlled().isEmpty() ? new ArrayList<>(scratch.controlled()) : scratch.focus();
                    if (pool.isEmpty()) throw new Fail(Resolution.Status.REJECTED, "You aren't holding anything to choose from.");
                    int n = t.quantity().kind() == QuantityKind.EXACT ? t.quantity().count() : 1;
                    yield pick(pool, t.superlative(), n, world);
                }
                if (!t.hasMaterial()) throw new Fail(Resolution.Status.REJECTED, "Act on what?");
                List<TargetHandle> held = heldOfMaterial(t, scratch);
                if (held != null) yield held;
                List<TargetHandle> found = select(t, sel, world);
                yield t.superlative() == null ? found : pick(found, t.superlative(), Math.max(1, t.quantity().count()), world);
            }
        };
    }

    /**
     * "Arrange the stones", "Let the stones follow me": a material named WITHOUT a count, while objects of that
     * material are already held, means those objects — not new ones from the ground. "more"/"another" opts out.
     */
    private static List<TargetHandle> heldOfMaterial(TargetPhrase t, WorkingMemory scratch) {
        if (!t.quantityDefaulted() || t.additive()) return null;
        List<TargetHandle> focus = new ArrayList<>(), held = new ArrayList<>();
        for (TargetHandle h : scratch.focus()) if (t.material().equals(h.material())) focus.add(h);
        for (TargetHandle h : scratch.controlled()) if (t.material().equals(h.material())) held.add(h);
        List<TargetHandle> pool = !focus.isEmpty() ? focus : held;
        if (pool.isEmpty()) return null;
        if (!t.plural() && !t.mass() && pool.size() > 1)
            throw new Fail(Resolution.Status.CLARIFY, "Which " + t.material() + "? You're holding " + pool.size() + " — say \"them\", or look at one and say \"this\".");
        return pool;
    }

    /** Orders candidates by a superlative relative to the caster and keeps the first n. */
    private static List<TargetHandle> pick(List<TargetHandle> pool, String superlative, int n, WorldView world) {
        Position me = world.casterPosition();
        java.util.Comparator<TargetHandle> byDistance = java.util.Comparator.comparingDouble(h -> h.position().distanceTo(me));
        java.util.Comparator<TargetHandle> byMass = java.util.Comparator.comparingDouble(
                h -> dev.magicmod.magic.core.physics.MaterialProfile.massOf(h.material()));
        java.util.Comparator<TargetHandle> order = switch (superlative) {
            case "farthest" -> byDistance.reversed();
            case "largest" -> byMass.reversed().thenComparing(byDistance);
            case "smallest" -> byMass.thenComparing(byDistance);
            default -> byDistance;
        };
        List<TargetHandle> sorted = new ArrayList<>(pool);
        sorted.sort(order);
        return new ArrayList<>(sorted.subList(0, Math.min(Math.max(1, n), sorted.size())));
    }

    private List<TargetHandle> implicit(OperationDef def, WorkingMemory scratch, WorldView world) {
        List<TargetHandle> f = scratch.focus();
        if (!f.isEmpty()) return f;
        List<TargetHandle> c = new ArrayList<>(scratch.controlled());
        if (c.size() == 1) return c;
        if (c.size() > 1)
            throw new Fail(Resolution.Status.CLARIFY, "Which one? " + c.size() + " things are under your control — say \"them\", \"all\", or look at one and say \"this\".");
        if (def.selectsFromWorld()) {
            Optional<TargetHandle> g = world.gazeTarget();
            if (g.isPresent()) return List.of(g.get());
        }
        throw new Fail(Resolution.Status.REJECTED, "There's nothing to act on — look at something and say \"this\".");
    }

    private List<TargetHandle> gazeReference(TargetPhrase t, WorkingMemory scratch, WorldView world) {
        if (t.plural() || (t.quantity().kind() == QuantityKind.EXACT && t.quantity().count() > 1)) {
            // "those stones", "these three rocks" — select around the gaze point
            if (!t.hasMaterial()) throw new Fail(Resolution.Status.REJECTED, "Which things? Name a material, e.g. \"those stones\".");
            return select(t, null, world);
        }
        TargetHandle g = world.gazeTarget().orElseThrow(() ->
                new Fail(Resolution.Status.REJECTED, "You're not looking at anything within reach."));
        if (t.hasMaterial() && g.material() != null && !t.material().equals(g.material()))
            throw new Fail(Resolution.Status.CLARIFY, "You're looking at " + g.displayName() + ", not " + t.material() + ".");
        if (t.hasMaterial() && g.material() == null && g.manipulable())
            throw new Fail(Resolution.Status.CLARIFY, "You're looking at " + g.displayName() + ", not " + t.material() + ".");
        return List.of(g);
    }

    private List<TargetHandle> select(TargetPhrase t, ResolvedPlace sel, WorldView world) {
        int wanted = switch (t.quantity().kind()) {
            case EXACT -> t.quantity().count();
            case ALL -> limits.maxTargetsPerInstruction();
            case UNSPECIFIED -> 1;
            default -> throw new Fail(Resolution.Status.REJECTED, "\"" + t.quantity() + "\" isn't supported when selecting from the world yet.");
        };
        if (wanted > limits.maxTargetsPerInstruction())
            throw new Fail(Resolution.Status.REJECTED, wanted + " is more than the limit of " + limits.maxTargetsPerInstruction() + " at once.");
        Position center = sel != null ? sel.snapshot() : world.gazePoint().orElse(world.casterPosition());
        List<TargetHandle> found = new ArrayList<>();
        Optional<TargetHandle> g = world.gazeTarget();
        if (sel == null && g.isPresent() && t.material().equals(g.get().material()) && g.get().manipulable()) found.add(g.get());
        Position feet = world.casterPosition();
        for (TargetHandle h : world.findMaterial(t.material(), center, limits.selectionRadius(), wanted + 4)) {
            if (found.size() >= wanted) break;
            // never pull the ground out from under the caster
            Position p = h.position();
            if (Math.abs(p.x() - feet.x()) < 1.0 && Math.abs(p.z() - feet.z()) < 1.0 && p.y() < feet.y() && p.y() > feet.y() - 2.1) continue;
            if (found.stream().noneMatch(x -> x.id().equals(h.id()))) found.add(h);
        }
        if (found.isEmpty())
            throw new Fail(Resolution.Status.REJECTED, "I can't find any " + t.material() + " there.");
        if (t.quantity().kind() == QuantityKind.EXACT && found.size() < wanted)
            throw new Fail(Resolution.Status.REJECTED, "I could only find " + found.size() + " " + t.material() + " (needed " + wanted + ").");
        return found;
    }

    // ------------------------------------------------------------------ places

    private ResolvedPlace place(SpatialPhrase sp, WorkingMemory scratch, WorldView world) {
        SpatialRelation rel = sp.relation();
        switch (rel) {
            case HERE:
                return new ResolvedPlace(rel, AnchorMode.FIXED, world.casterPosition(), "here");
            case THERE:
                return new ResolvedPlace(rel, AnchorMode.FIXED, world.gazePoint().orElseThrow(() ->
                        new Fail(Resolution.Status.REJECTED, "\"there\" needs you to look at a place within reach.")), "there");
            case GAZE:
                return new ResolvedPlace(rel, AnchorMode.FOLLOW_GAZE, world.gazePoint().orElse(world.casterFront()), "where you look");
            default:
                break;
        }
        TargetPhrase a = sp.anchor();
        return switch (a.ref()) {
            case HERE -> new ResolvedPlace(rel, AnchorMode.FIXED, world.casterPosition(), "here");
            case THERE -> new ResolvedPlace(rel, AnchorMode.FIXED, world.gazePoint().orElseThrow(() ->
                    new Fail(Resolution.Status.REJECTED, "\"there\" needs you to look at a place within reach.")), "there");
            case SELF -> new ResolvedPlace(rel, AnchorMode.FOLLOW_CASTER, world.casterPosition(), "you");
            case IT, THEM -> {
                List<TargetHandle> f = scratch.focus();
                if (f.isEmpty()) throw new Fail(Resolution.Status.REJECTED, "\"" + a.ref().name().toLowerCase() + "\" doesn't refer to anything yet.");
                List<Position> ps = new ArrayList<>();
                for (TargetHandle h : f) ps.add(h.position());
                yield new ResolvedPlace(rel, AnchorMode.FOLLOW_TARGETS, Position.centroid(ps), "the focused objects");
            }
            case EVERYTHING -> throw new Fail(Resolution.Status.REJECTED, "That place is too vague.");
            default -> {
                // "across the creek", "beneath that", "beside the stone": the place you are looking at
                Position p = world.gazePoint().orElseThrow(() -> new Fail(Resolution.Status.REJECTED,
                        "Look at the place you mean (" + describe(a) + ")."));
                yield new ResolvedPlace(rel, AnchorMode.FIXED, p, describe(a));
            }
        };
    }

    private static String describe(TargetPhrase a) {
        if (a.place() != null) return "the " + a.place();
        if (a.material() != null) return "the " + a.material();
        return a.ref().name().toLowerCase();
    }

    private static Resolution fail(Resolution.Status s, String msg) {
        return new Resolution(s, List.of(), List.of(msg));
    }

    private static final class Fail extends RuntimeException {
        final Resolution.Status status;

        Fail(Resolution.Status status, String msg) {
            super(msg);
            this.status = status;
        }
    }
}
