package dev.magicmod.magic;

import dev.magicmod.magic.core.affinity.Affinity;
import dev.magicmod.magic.core.affinity.AffinityRegistry;
import dev.magicmod.magic.core.engine.CastReport;
import dev.magicmod.magic.core.engine.Caster;
import dev.magicmod.magic.core.engine.DryRunExecutor;
import dev.magicmod.magic.core.engine.MagicInterpreter;
import dev.magicmod.magic.core.language.Ast;
import dev.magicmod.magic.core.language.Ast.Instruction;
import dev.magicmod.magic.core.language.OperationRegistry;
import dev.magicmod.magic.core.language.ParseResult;
import dev.magicmod.magic.core.resolve.Resolution;
import dev.magicmod.magic.core.resolve.WorkingMemory;
import dev.magicmod.magic.core.session.CastingSession;
import dev.magicmod.magic.core.session.CastingSession.Kind;
import dev.magicmod.magic.core.session.CastingSession.Utterance;
import dev.magicmod.magic.core.session.SessionConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Self-contained test runner for the language engine (no JUnit dependency, so it runs anywhere a JDK does).
 * Run with {@code ./gradlew languageTest}. Exits non-zero on any failure.
 */
public final class LanguageSelfTest {
    private static final MagicInterpreter M = MagicInterpreter.standard();
    private static final List<String> failures = new ArrayList<>();
    private static int passed;

    public static void main(String[] args) {
        synonyms();
        grammarExamples();
        unfamiliarCombinations();
        defaults();
        safeFailures();
        workingMemoryConversation();
        ambiguity();
        affinityValidation();
        conflicts();
        limits();
        milestoneCreekBridge();
        session();
        affinityAssignment();
        vocabularyIntegrity();
        grammarUpdate1();
        System.out.println("-- physical execution (simulated world) --");
        PhysicsSelfTest.run();

        System.out.println();
        System.out.println("Language self-test: " + passed + " passed, " + failures.size() + " failed.");
        for (String f : failures) System.out.println("  FAIL " + f);
        if (!failures.isEmpty()) System.exit(1);
    }

    // ------------------------------------------------------------------ tests

    static void synonyms() {
        String a = sig("Raise this stone.");
        check("synonym: lift/rock", a.equals(sig("Lift this rock.")), sig("Lift this rock."));
        check("synonym: let…rise", a.equals(sig("Let this stone rise.")), sig("Let this stone rise."));
        check("synonym: bring…upward", a.equals(sig("Bring this rock upward.")), sig("Bring this rock upward."));
        check("synonym: move…up", a.equals(sig("Move this boulder up")), sig("Move this boulder up"));
        check("synonym: elevate", a.equals(sig("please elevate this cobblestone")), sig("please elevate this cobblestone"));
        check("synonym: spin=rotate=turn", sig("spin it").equals(sig("rotate it")) && sig("turn it").equals(sig("rotate it")), sig("spin it"));
        check("bring it closer == pull it", op("Bring it closer").equals("pull") && op("drag it nearer").equals("pull"), op("Bring it closer"));
        check("bind together == join", op("Bind them together").equals("join") && op("fuse them").equals("join"), op("Bind them together"));
        check("hold still == be still", op("Hold it still").equals("still") && op("be still").equals("still"), op("Hold it still"));
    }

    static void grammarExamples() {
        Ast.Program p = prog("Raise three stones around me, rotate them slowly, and form a wall in front of me.");
        check("spec example has 3 steps", p.steps().size() == 3, p.describe());
        Instruction s1 = p.steps().get(0).instruction(), s2 = p.steps().get(1).instruction(), s3 = p.steps().get(2).instruction();
        check("step1 raise 3 stone", s1.operation.equals("raise") && s1.target.quantity().count() == 3 && s1.target.material().equals("stone"), s1.describe());
        check("step1 selects around caster", s1.selection != null && s1.selection.relation() == Ast.SpatialRelation.AROUND
                && s1.selection.anchor().ref() == Ast.RefKind.SELF && s1.destination == null, s1.describe());
        check("step2 rotate them slowly", s2.operation.equals("rotate") && s2.target.ref() == Ast.RefKind.THEM && s2.manner.speed() < 1, s2.describe());
        check("step3 form → arrange wall before caster", s3.operation.equals("arrange") && "wall".equals(s3.shape)
                && s3.destination.relation() == Ast.SpatialRelation.FRONT, s3.describe());

        Ast.Program then = prog("Raise the stone, then shatter it.");
        check("then → sequential", then.steps().get(1).relation() == Ast.Relation.THEN
                && then.steps().get(1).instruction().operation.equals("shatter"), then.describe());
        Ast.Program wh = prog("Raise the stone while rotating it.");
        check("while → simultaneous, -ing verb", wh.steps().get(1).relation() == Ast.Relation.WHILE
                && wh.steps().get(1).instruction().operation.equals("rotate"), wh.describe());
        Ast.Program five = prog("Create five stones and arrange them in a line.");
        check("create five + arrange line", five.steps().get(0).instruction().target.quantity().count() == 5
                && "line".equals(five.steps().get(1).instruction().shape), five.describe());
        Instruction hold = prog("Hold the stone above me until I release it.").steps().get(0).instruction();
        check("hold above me until release", hold.operation.equals("hold") && hold.destination.relation() == Ast.SpatialRelation.ABOVE
                && hold.until != null && hold.until.event().operation.equals("release"), hold.describe());
        Instruction dist = prog("raise it three blocks higher").steps().get(0).instruction();
        check("distance in blocks", dist.distance == 3.0 && dist.operation.equals("raise"), dist.describe());
        check("sentence boundary = then", prog("Raise this stone. Spin it.").steps().get(1).relation() == Ast.Relation.THEN, "");
    }

    /** Combinations no test or code path was written for individually — proves compositionality. */
    static void unfamiliarCombinations() {
        String[][] cases = {
                {"Gently push those stones away from me", "push"},
                {"Slowly lower them onto there", "lower"},
                {"Shatter three stones beside me", "shatter"},
                {"Create two stones beneath that", "create"},
                {"Quickly spin it while lifting it", "rotate"},
                {"Compress the sand", "compress"},
                {"Violently scatter the gravel around me", "disperse"},
                {"Carefully arrange them into a ring around me", "arrange"},
                {"Summon a pillar of stone in front of me", "create"},
                {"Let the clay sink", "lower"},
                {"Send it where I look", "move"},
                {"Conjure a dome of earth above me then bind it in place", "create"},
                {"Split this boulder", "divide"},
                {"Make a platform of stone here", "create"},
                {"Hold them steady above me", "hold"},
        };
        for (String[] c : cases) {
            ParseResult r = M.parse(c[0]);
            check("compositional: " + c[0], r.ok() && r.program().steps().get(0).instruction().operation.equals(c[1]),
                    r.ok() ? r.program().describe() : r.messages().toString());
        }
        Instruction scatter = prog("Violently scatter the gravel around me").steps().get(0).instruction();
        Instruction steady = prog("Hold them steady above me").steps().get(0).instruction();
        check("hold steady + destination stays a positioned hold", steady.operation.equals("hold") && steady.steady
                && steady.destination != null, steady.describe());
        Instruction onto = prog("Slowly lower them onto there").steps().get(0).instruction();
        check("onto there → fixed 'there' anchor", onto.destination.anchor().ref() == Ast.RefKind.THERE, onto.describe());
        check("violent manner raises force", scatter.manner.force() > 2, scatter.describe());
        Instruction ring = prog("Carefully arrange them into a ring around me").steps().get(0).instruction();
        check("arrange ring around me is a destination", "ring".equals(ring.shape) && ring.destination != null
                && ring.destination.relation() == Ast.SpatialRelation.AROUND, ring.describe());
    }

    static void defaults() {
        Instruction rise = prog("Rise.").steps().get(0).instruction();
        check("Rise. → 1 block default", rise.operation.equals("raise") && rise.distance == 1.0 && !rise.defaultsApplied.isEmpty(), rise.describe());
        Instruction cs = prog("Create stone.").steps().get(0).instruction();
        check("Create stone. → 1 block", cs.target.quantity().count() == 1, cs.describe());
        Instruction spin = prog("Spin.").steps().get(0).instruction();
        check("Spin. → moderate speed default", spin.operation.equals("rotate") && !spin.defaultsApplied.isEmpty(), spin.describe());
        Instruction come = prog("Come to me.").steps().get(0).instruction();
        check("Come to me. → move to caster", come.operation.equals("move") && come.target == null
                && come.destination.anchor().ref() == Ast.RefKind.SELF, come.describe());
        Instruction follow = prog("Follow me.").steps().get(0).instruction();
        check("Follow me. → follow caster", follow.operation.equals("follow") && follow.target == null
                && follow.destination.anchor().ref() == Ast.RefKind.SELF, follow.describe());
        Instruction earth = prog("Raise the earth.").steps().get(0).instruction();
        check("mass noun selects default count", earth.target.quantity().count() == 3, earth.describe());
    }

    static void safeFailures() {
        rejectedContaining("Raise the stone flibbertigibbet", "flibbertigibbet");
        rejectedContaining("Raise the stone if it is dark", "Conditional");
        rejectedContaining("Raise the stone unless I fall", "Conditional");
        rejectedContaining("stone", "action");
        rejectedContaining("Raise stone shatter", "two actions");
        rejectedContaining("Raise the stone and the dirt", "and");
        rejectedContaining("Move it", "where");
        rejectedContaining("Create", "what");
        rejectedContaining("Raise it down", "contradicts");
        rejectedContaining("Hold it above", "reference point");
        rejectedContaining("", "Nothing");
    }

    static void workingMemoryConversation() {
        FakeWorld w = new FakeWorld().block(0, 63, 3, "stone").block(2, 63, 3, "stone").lookAt(0, 63, 3);
        WorkingMemory mem = new WorkingMemory();
        Caster c = earthCaster(w, mem);

        cast("Raise this stone.", c, CastReport.Outcome.CAST);
        check("memory: one controlled after raise", mem.controlled().size() == 1 && mem.focus().size() == 1, "");
        CastReport closer = cast("Bring it closer.", c, CastReport.Outcome.CAST);
        check("memory: 'it' = same stone", closer.resolution().steps().get(0).targets().get(0).id().equals("0,63,3"), closer.debug());
        w.lookAt(2, 63, 3);
        CastReport too = cast("Raise that one too.", c, CastReport.Outcome.CAST);
        check("memory: 'that one too' raises only the new stone", too.resolution().steps().get(0).targets().size() == 1
                && too.resolution().steps().get(0).targets().get(0).id().equals("2,63,3"), too.debug());
        check("memory: group now has 2", mem.focus().size() == 2 && mem.controlled().size() == 2, "focus=" + mem.focus());
        CastReport bind = cast("Bind them together.", c, CastReport.Outcome.CAST);
        check("memory: bind together → join both", bind.parse().program().steps().get(0).instruction().operation.equals("join")
                && bind.resolution().steps().get(0).targets().size() == 2, bind.debug());
        CastReport follow = cast("Follow me.", c, CastReport.Outcome.CAST);
        check("memory: follow applies to group, tracks caster", follow.resolution().steps().get(0).targets().size() == 2
                && follow.resolution().steps().get(0).destination().mode() == Resolution.AnchorMode.FOLLOW_CASTER, follow.debug());
        cast("Release all.", c, CastReport.Outcome.CAST);
        check("memory: release all clears control", mem.controlled().isEmpty(), "controlled=" + mem.controlled());

        // per-player isolation
        WorkingMemory other = new WorkingMemory();
        Caster c2 = earthCaster(w, other);
        cast("Raise this stone.", c, CastReport.Outcome.CAST);
        check("memory: players don't share context", other.controlled().isEmpty() && other.focus().isEmpty(), "");
        cast("Shatter it.", c2, CastReport.Outcome.REJECTED);

        // chained outputs within one utterance
        WorkingMemory m3 = new WorkingMemory();
        CastReport chain = cast("Create five stones and arrange them in a line.", earthCaster(w, m3), CastReport.Outcome.CAST);
        check("chain: 'them' = the five created", chain.resolution().steps().get(1).targets().size() == 5, chain.debug());

        // fixed vs tracking positions (spec 6.2)
        WorkingMemory m4 = new WorkingMemory();
        Caster c4 = earthCaster(w.lookAt(0, 63, 3), m4);
        cast("Raise this stone", c4, CastReport.Outcome.CAST);
        check("here = fixed", mode(cast("Hold it here", c4, CastReport.Outcome.CAST)) == Resolution.AnchorMode.FIXED, "");
        check("above me = follows caster", mode(cast("Hold it above me", c4, CastReport.Outcome.CAST)) == Resolution.AnchorMode.FOLLOW_CASTER, "");
        check("there = fixed", mode(cast("Move it there", c4, CastReport.Outcome.CAST)) == Resolution.AnchorMode.FIXED, "");
        check("where I look = follows gaze", mode(cast("Move it where I look", c4, CastReport.Outcome.CAST)) == Resolution.AnchorMode.FOLLOW_GAZE, "");

        // Forget clears references, not control
        mem.clearReferences();
        check("forget keeps control", !mem.controlled().isEmpty() && mem.focus().isEmpty(), "");
    }

    static void ambiguity() {
        FakeWorld w = new FakeWorld().block(0, 63, 3, "stone").block(1, 63, 3, "stone").lookAt(0, 63, 3);
        WorkingMemory mem = new WorkingMemory();
        Caster c = earthCaster(w, mem);
        cast("Raise two stones", c, CastReport.Outcome.CAST);
        CastReport it = cast("Destroy it", c, CastReport.Outcome.CLARIFY);
        check("'it' with a group asks for clarification", it.feedback().contains("ambiguous"), it.feedback());
        w.lookAt(1, 63, 3);
        w.blocks.put("9,63,9", dev.magicmod.magic.core.resolve.TargetHandle.block("9,63,9", "earth",
                new dev.magicmod.magic.core.resolve.Position(9.5, 63.5, 9.5), "dirt"));
        w.lookAt(9, 63, 9);
        CastReport wrong = cast("Raise this stone", c, CastReport.Outcome.CLARIFY);
        check("gaze/material mismatch asks", wrong.feedback().contains("not stone"), wrong.feedback());
        CastReport none = cast("Raise it", earthCaster(w, new WorkingMemory()), CastReport.Outcome.REJECTED);
        check("'it' with no history rejected", none.feedback().contains("doesn't refer"), none.feedback());
    }

    static void affinityValidation() {
        FakeWorld w = new FakeWorld().block(0, 63, 3, "water").block(1, 63, 3, "water").block(2, 63, 3, "water")
                .block(4, 63, 3, "stone").lookAt(0, 63, 3);
        Caster c = earthCaster(w, new WorkingMemory());
        CastReport water = cast("Raise the water", c, CastReport.Outcome.REJECTED);
        check("earth can't move water", water.feedback().contains("water"), water.feedback());
        CastReport freeze = cast("Freeze the water", c, CastReport.Outcome.REJECTED);
        check("earth can't freeze", freeze.feedback().contains("freeze"), freeze.feedback());
        w.chest(5, 63, 3).lookAt(5, 63, 3);
        CastReport chest = cast("Raise this", c, CastReport.Outcome.REJECTED);
        check("containers excluded", chest.feedback().contains("containers"), chest.feedback());
    }

    static void conflicts() {
        FakeWorld w = new FakeWorld().block(0, 63, 3, "stone").lookAt(0, 63, 3);
        CastReport r = cast("Raise this stone while lowering it", earthCaster(w, new WorkingMemory()), CastReport.Outcome.REJECTED);
        check("raise WHILE lower same target rejected", r.feedback().contains("same time"), r.feedback());
        CastReport ok = cast("Raise this stone while spinning it", earthCaster(w, new WorkingMemory()), CastReport.Outcome.CAST);
        check("raise WHILE rotate compatible", ok.outcome() == CastReport.Outcome.CAST, ok.feedback());
    }

    static void limits() {
        FakeWorld w = new FakeWorld().lookAtPoint(0, 64, 4);
        CastReport r = cast("create twenty five stones", earthCaster(w, new WorkingMemory()), CastReport.Outcome.REJECTED);
        check("creation limit enforced", r.feedback().contains("limit"), r.feedback());
        CastReport few = cast("raise five stones", earthCaster(w.block(0, 63, 4, "stone"), new WorkingMemory()), CastReport.Outcome.REJECTED);
        check("not enough material found", few.feedback().contains("only find"), few.feedback());
    }

    /** Spec section 21 — the first major milestone, end to end through session + interpreter. */
    static void milestoneCreekBridge() {
        FakeWorld w = new FakeWorld();
        for (int x = -1; x <= 2; x++) w.block(x, 63, 3, "earth");
        w.block(0, 62, 3, "stone");
        w.lookAt(0, 63, 3);
        WorkingMemory mem = new WorkingMemory();
        Caster c = earthCaster(w, mem);
        CastingSession s = new CastingSession(SessionConfig.standard());

        check("milestone: awaken", s.onUtterance(Utterance.typed("Hear my will.")).kind() == Kind.AWAKENED, "");
        CastReport raise = castVia(s, "Raise the earth.", c);
        check("milestone: several earth blocks rise", raise.outcome() == CastReport.Outcome.CAST
                && raise.resolution().steps().get(0).targets().size() == 3, raise.debug());
        w.lookAtPoint(0.5, 62.0, 8.5); // across the creek
        CastReport spread = castVia(s, "Spread them across the creek.", c);
        var sp = spread.resolution() == null ? null : spread.resolution().steps().get(0);
        check("milestone: spread across → line, fixed place", spread.outcome() == CastReport.Outcome.CAST
                && "line".equals(sp.instruction().shape) && sp.destination().mode() == Resolution.AnchorMode.FIXED
                && sp.targets().size() == 3, spread.debug());
        CastReport lower = castVia(s, "Lower them gently.", c);
        check("milestone: lower gently", lower.outcome() == CastReport.Outcome.CAST
                && lower.parse().program().steps().get(0).instruction().manner.force() < 1, lower.debug());
        CastReport bind = castVia(s, "Bind them in place.", c);
        check("milestone: bind in place → permanent, released from control", bind.outcome() == CastReport.Outcome.CAST
                && bind.parse().program().steps().get(0).instruction().operation.equals("bind")
                && bind.parse().program().steps().get(0).instruction().inPlace
                && mem.controlled().isEmpty(), bind.debug());
    }

    static void session() {
        CastingSession s = new CastingSession(SessionConfig.standard());
        check("dormant ignores casting words", s.onUtterance(Utterance.typed("raise this stone")).kind() == Kind.IGNORED, "");
        check("dormant ignores conversation", s.onUtterance(Utterance.typed("I will hear about it later")).kind() == Kind.IGNORED, "");
        check("partial never executes", s.onUtterance(new Utterance("hear my will", 0.99, false)).kind() == Kind.PARTIAL, "");
        check("low-confidence awakening rejected", s.onUtterance(new Utterance("hear my will", 0.2, true)).kind() == Kind.LOW_CONFIDENCE
                && s.state() == CastingSession.State.DORMANT, "");
        check("homophone 'here my will' awakens", s.onUtterance(Utterance.typed("Here my will")).kind() == Kind.AWAKENED, "");
        var low = s.onUtterance(new Utterance("shatter it", 0.3, true));
        check("low-confidence instruction never casts", low.kind() == Kind.LOW_CONFIDENCE, "");
        var ins = s.onUtterance(Utterance.typed("Raise three stones around me, rotate them slowly"));
        check("instruction forwarded with punctuation", ins.kind() == Kind.INSTRUCTION && ins.instruction().contains(","), String.valueOf(ins.instruction()));
        check("forget", s.onUtterance(Utterance.typed("Forget.")).kind() == Kind.FORGET, "");
        check("silence → dormant", s.onUtterance(Utterance.typed("Silence.")).kind() == Kind.SILENCED && s.state() == CastingSession.State.DORMANT, "");
        var oneBreath = s.onUtterance(Utterance.typed("Hear my will, raise the earth"));
        check("awaken + instruction in one breath", oneBreath.kind() == Kind.INSTRUCTION && oneBreath.instruction().equals("raise the earth"),
                String.valueOf(oneBreath.instruction()));
        check("emergency cancel → dormant", s.cancel().kind() == Kind.CANCELLED && s.state() == CastingSession.State.DORMANT, "");
    }

    static void affinityAssignment() {
        AffinityRegistry reg = AffinityRegistry.standard();
        Random r = new Random(42);
        boolean allEarth = true;
        for (int i = 0; i < 2000; i++) {
            List<Affinity> a = reg.assign(r, AffinityRegistry.AssignmentWeights.standard());
            if (a.size() != 1 || !a.get(0).id().equals("earth")) allEarth = false;
        }
        check("only implemented affinities assigned, no duplicates", allEarth, "");
    }

    /** Every operation word in the vocabulary must exist in the registry, so no word is silently meaningless. */
    static void vocabularyIntegrity() {
        OperationRegistry ops = M.operations();
        int n = M.parser().lexicon().size();
        check("vocabulary loaded (" + n + " entries)", n > 300, "size=" + n);
        String[] verbs = {"create", "summon", "raise", "lift", "lower", "move", "bring", "push", "pull", "rotate", "spin", "follow",
                "shape", "flatten", "stretch", "compress", "expand", "arrange", "divide", "split", "fracture", "break", "shatter",
                "disperse", "bind", "join", "merge", "connect", "attach", "heat", "cool", "freeze", "melt", "grow", "extend",
                "bloom", "regenerate", "hold", "suspend", "stop", "contain", "redirect", "sustain", "draw", "gather", "absorb",
                "transfer", "release", "destroy", "dissolve", "extinguish", "dispel"};
        List<String> missing = new ArrayList<>();
        for (String v : verbs) {
            var e = M.parser().lexicon().lookup(v);
            if (e.stream().noneMatch(x -> x.wordClass() == dev.magicmod.magic.core.language.WordClass.OPERATION
                    && ops.get(x.canonical()).isPresent())) missing.add(v);
        }
        check("all spec §5.1 verbs recognised", missing.isEmpty(), "missing=" + missing);
    }

    /** Grammar added in 0.1.0 (Manifestation). */
    static void grammarUpdate1() {
        Instruction stop = prog("Stop rotating.").steps().get(0).instruction();
        check("0.1.0: 'stop rotating' → still of rotate", stop.operation.equals("still") && "rotate".equals(stop.ofOperation), stop.describe());
        Instruction left = prog("Move this stone to the left.").steps().get(0).instruction();
        check("0.1.0: 'to the left' is a direction", left.operation.equals("move") && left.direction == Ast.Direction.LEFT && left.distance != null, left.describe());
        Instruction letFollow = prog("Let the stones follow me.").steps().get(0).instruction();
        check("0.1.0: 'let the stones follow me'", letFollow.operation.equals("follow") && letFollow.target.material().equals("stone")
                && letFollow.destination.anchor().ref() == Ast.RefKind.SELF, letFollow.describe());
        Instruction faster = prog("Rotate them faster.").steps().get(0).instruction();
        check("0.1.0: 'faster' is a relative manner", faster.manner.relative() && faster.manner.speed() > 1, faster.describe());
        Instruction one = prog("Release one of them.").steps().get(0).instruction();
        check("0.1.0: 'one of them'", one.target.ref() == Ast.RefKind.THEM && one.target.quantity().count() == 1, one.describe());
        Instruction closest = prog("Move the closest one forward.").steps().get(0).instruction();
        check("0.1.0: 'the closest one'", "closest".equals(closest.target.superlative()), closest.describe());
        Instruction more = prog("Raise three more stones.").steps().get(0).instruction();
        check("0.1.0: 'three more stones' is additive", more.target.additive() && more.target.quantity().count() == 3, more.describe());
        Instruction holdAround = prog("Hold three stones around me.").steps().get(0).instruction();
        check("0.1.0: 'hold … around me' is a destination", holdAround.destination != null && holdAround.selection == null, holdAround.describe());
        Instruction raiseAround = prog("Raise three stones around me.").steps().get(0).instruction();
        check("0.1.0: 'raise … around me' is a selection", raiseAround.selection != null && raiseAround.destination == null, raiseAround.describe());
        Instruction stack = prog("Stack them into a pillar.").steps().get(0).instruction();
        check("0.1.0: 'stack' → arrange pillar", stack.operation.equals("arrange") && "pillar".equals(stack.shape), stack.describe());
        Instruction apart = prog("Spread them apart.").steps().get(0).instruction();
        check("0.1.0: 'spread them apart' → loose cluster", apart.operation.equals("arrange") && "apart".equals(apart.spacing), apart.describe());
        Instruction together = prog("Bring them together.").steps().get(0).instruction();
        check("0.1.0: 'bring them together' → close cluster", together.operation.equals("arrange") && "together".equals(together.spacing), together.describe());
        Instruction keep = prog("Keep them behind me.").steps().get(0).instruction();
        check("0.1.0: 'keep them behind me' → hold behind", keep.operation.equals("hold") && keep.destination.relation() == Ast.SpatialRelation.BEHIND, keep.describe());
        Instruction lift = prog("Lift this rock three blocks.").steps().get(0).instruction();
        check("0.1.0: 'lift this rock three blocks'", lift.operation.equals("raise") && lift.distance == 3.0, lift.describe());
        Instruction push = prog("Push the stone five blocks.").steps().get(0).instruction();
        check("0.1.0: 'push the stone five blocks'", push.operation.equals("push") && push.distance == 5.0, push.describe());
        Instruction pullTo = prog("Pull the stone toward me.").steps().get(0).instruction();
        check("0.1.0: 'pull the stone toward me' (direction implied by pull)", pullTo.operation.equals("pull") && pullTo.destination == null && pullTo.direction == null, pullTo.describe());
    }

    // ------------------------------------------------------------------ helpers

    static Caster earthCaster(FakeWorld w, WorkingMemory mem) {
        return new Caster("tester", List.of(AffinityRegistry.standard().get("earth").orElseThrow()), mem, w);
    }

    static CastReport cast(String text, Caster c, CastReport.Outcome expected) {
        CastReport r = M.interpret(text, c, new DryRunExecutor(M.operations()));
        check("cast '" + text + "' → " + expected, r.outcome() == expected, r.debug());
        return r;
    }

    static CastReport castVia(CastingSession s, String text, Caster c) {
        var resp = s.onUtterance(Utterance.typed(text));
        if (resp.kind() != Kind.INSTRUCTION) {
            check("session forwards '" + text + "'", false, resp.kind().toString());
            return M.interpret("", c, new DryRunExecutor(M.operations()));
        }
        return M.interpret(resp.instruction(), c, new DryRunExecutor(M.operations()));
    }

    static Resolution.AnchorMode mode(CastReport r) {
        return r.resolution().steps().get(0).destination().mode();
    }

    static Ast.Program prog(String text) {
        ParseResult r = M.parse(text);
        if (!r.ok()) {
            check("parses: " + text, false, r.messages().toString());
            return new Ast.Program(List.of());
        }
        return r.program();
    }

    static String sig(String text) {
        Ast.Program p = prog(text);
        return p.steps().isEmpty() ? "<none>" : p.steps().get(0).instruction().signature();
    }

    static String op(String text) {
        Ast.Program p = prog(text);
        return p.steps().isEmpty() ? "<none>" : p.steps().get(0).instruction().operation;
    }

    static void rejectedContaining(String text, String fragment) {
        ParseResult r = M.parse(text);
        check("rejects '" + text + "'", !r.ok() && r.messages().get(0).contains(fragment), r.ok() ? r.program().describe() : r.messages().toString());
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failures.add(name + (detail == null || detail.isEmpty() ? "" : "\n       " + detail.replace("\n", "\n       ")));
            System.out.println("  FAIL " + name);
        }
    }
}
