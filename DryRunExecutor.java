package dev.magicmod.magic.core.engine;

import dev.magicmod.magic.core.language.OperationRegistry;
import dev.magicmod.magic.core.resolve.Resolution;
import dev.magicmod.magic.core.resolve.Resolution.ResolvedStep;
import dev.magicmod.magic.core.resolve.Resolver;
import dev.magicmod.magic.core.resolve.WorkingMemory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Executes nothing physically. Commits working-memory changes (control, focus) exactly as a real executor
 * would, so pronouns and groups can be tested across utterances before physical magic exists.
 */
public final class DryRunExecutor implements MagicExecutor {
    private final OperationRegistry ops;

    public DryRunExecutor(OperationRegistry ops) {
        this.ops = ops;
    }

    @Override
    public Result execute(Resolution resolution, WorkingMemory memory) {
        List<String> lines = new ArrayList<>();
        for (ResolvedStep rs : resolution.steps()) {
            var def = ops.require(rs.instruction().operation);
            Resolver.applyToScratch(def, rs.targets(), rs.focusAfter(), memory);
            StringBuilder sb = new StringBuilder();
            sb.append("[would ").append(def.id().toUpperCase(Locale.ROOT)).append("] ");
            sb.append(rs.targets().size()).append(rs.createsNew() ? " new " : " ").append(summarise(rs));
            if (rs.selection() != null) sb.append(" | selected ").append(rs.selection());
            if (rs.destination() != null) sb.append(" | to ").append(rs.destination());
            lines.add(sb.toString());
        }
        lines.add("Controlled now: " + memory.controlled().size() + " | focus (it/them): " + memory.focus().size());
        return new Result(true, "Understood (dry run — nothing moved).", lines);
    }

    private static String summarise(ResolvedStep rs) {
        if (rs.targets().isEmpty()) return "targets";
        String first = rs.targets().get(0).displayName();
        return rs.targets().size() == 1 ? first : first + " …";
    }
}
