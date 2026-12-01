package dev.magicmod.magic.core.execution;

import dev.magicmod.magic.core.engine.MagicExecutor;
import dev.magicmod.magic.core.language.Ast;
import dev.magicmod.magic.core.language.OperationRegistry;
import dev.magicmod.magic.core.resolve.Resolution;
import dev.magicmod.magic.core.resolve.Resolution.ResolvedStep;
import dev.magicmod.magic.core.resolve.Resolver;
import dev.magicmod.magic.core.resolve.WorkingMemory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Accepts a validated program for physical execution: checks it can be performed at all (supported operations,
 * frequency, distance and task limits), then schedules one {@link Task} per step with dependencies.
 * Accepting is atomic — if any step is impossible, nothing is scheduled.
 * Execution itself happens over later ticks in {@link CasterMagic#tick}.
 */
public final class PhysicalExecutor implements MagicExecutor {
    private final CasterMagic magic;
    private final OperationRegistry ops;
    private final ExecutionSettings settings;

    public PhysicalExecutor(CasterMagic magic, OperationRegistry ops, ExecutionSettings settings) {
        this.magic = magic;
        this.ops = ops;
        this.settings = settings;
    }

    @Override
    public Result execute(Resolution resolution, WorkingMemory memory) {
        List<ResolvedStep> steps = resolution.steps();
        for (ResolvedStep rs : steps) {
            Ast.Instruction ins = rs.instruction();
            if (!Operations.supported(ins))
                return Result.rejected("\"" + ins.operation + "\" is understood, but magic can't do that physically yet. Nothing was done.");
            if (ins.distance != null && ins.distance > settings.tuning().maxMoveDistance())
                return Result.rejected("That's farther than magic can carry anything (" + (int) settings.tuning().maxMoveDistance() + " blocks).");
            if (ins.operation.equals("create") && rs.targets().size() > settings.maxCreatePerInstruction())
                return Result.rejected("Creating " + rs.targets().size() + " blocks at once exceeds the limit of " + settings.maxCreatePerInstruction() + ".");
            if (ins.until != null)
                return Result.rejected("\"until\" conditions aren't physically supported yet — use \"release it\" when you're done.");
        }
        if (magic.now - magic.lastInstructionTick < settings.minTicksBetweenInstructions())
            return Result.rejected("Too fast — let the last instruction take hold first.");
        if (magic.tasks.size() + steps.size() > settings.maxActiveTasks())
            return Result.rejected("Too many operations are already active.");

        magic.lastInstructionTick = magic.now;
        Task.Program program = new Task.Program(++magic.programCounter, null);
        List<Task> created = new ArrayList<>();
        Task prev = null;
        for (ResolvedStep rs : steps) {
            Task t = new Task(++magic.taskCounter, program, rs);
            if (prev != null) {
                switch (rs.step().relation()) {
                    case THEN -> t.dependsOn.add(prev);
                    case WHILE -> t.dependsOn.addAll(prev.dependsOn);
                    default -> { // AND
                        if (Operations.mustWait(prev.step, rs, ops)) t.dependsOn.add(prev);
                        else t.dependsOn.addAll(prev.dependsOn);
                    }
                }
            }
            created.add(t);
            prev = t;
        }
        // working memory reflects the program immediately; handles are remapped as bodies materialise
        for (ResolvedStep rs : steps) Resolver.applyToScratch(ops.require(rs.instruction().operation), rs.targets(), rs.focusAfter(), memory);
        magic.tasks.addAll(created);

        List<String> lines = new ArrayList<>();
        for (Task t : created) lines.add("scheduled " + t.describe());
        String feedback = steps.size() == 1 ? "Understood." : "Understood — " + steps.size() + " steps.";
        return new Result(true, feedback, lines);
    }

    public static String describeOps() {
        return String.join(", ", Operations.SUPPORTED.stream().sorted().map(s -> s.toLowerCase(Locale.ROOT)).toList());
    }
}
