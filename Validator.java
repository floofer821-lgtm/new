package dev.magicmod.magic.core.affinity;

import dev.magicmod.magic.core.language.Ast;
import dev.magicmod.magic.core.language.OperationRegistry;
import dev.magicmod.magic.core.language.OperationRegistry.OperationDef;
import dev.magicmod.magic.core.resolve.Resolution;
import dev.magicmod.magic.core.resolve.Resolution.ResolvedStep;
import dev.magicmod.magic.core.resolve.TargetHandle;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Stages 8–9: affinity permission, material compatibility, and simultaneous-operation conflicts (spec 5.3).
 */
public final class Validator {
    private final OperationRegistry ops;

    public Validator(OperationRegistry ops) {
        this.ops = ops;
    }

    public record Result(boolean ok, List<String> errors, List<String> notes) {}

    public Result validate(Resolution res, List<Affinity> affinities) {
        List<String> errors = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        if (affinities.isEmpty()) errors.add("You have no magical affinity.");

        ResolvedStep prev = null;
        for (ResolvedStep rs : res.steps()) {
            String op = rs.instruction().operation;
            int n = rs.step().index() + 1;

            // An operation is allowed if ONE affinity permits both the operation and every material involved.
            boolean opAllowed = false;
            for (Affinity a : affinities) {
                if (!a.permitsOperation(op)) continue;
                opAllowed = true;
                for (TargetHandle t : rs.targets()) {
                    if (t.material() == null) {
                        errors.add("Step " + n + ": " + a.displayName() + " magic can't act on " + t.displayName() + ".");
                    } else if (!a.permitsMaterial(t.material())) {
                        errors.add("Step " + n + ": " + a.displayName() + " magic can't affect " + t.material() + ".");
                    }
                }
                break;
            }
            if (!opAllowed) {
                errors.add("Step " + n + ": your affinity can't \"" + op + "\""
                        + (affinities.isEmpty() ? "" : " (" + names(affinities) + ")") + ".");
            }

            // simultaneous conflicts
            if (prev != null && rs.step().relation() != Ast.Relation.THEN) {
                OperationDef a = ops.require(prev.instruction().operation);
                OperationDef b = ops.require(op);
                if (sharesTarget(prev, rs) && a.conflictsWith(b)) {
                    if (rs.step().relation() == Ast.Relation.WHILE) {
                        errors.add("Step " + n + ": \"" + a.id() + "\" and \"" + b.id()
                                + "\" can't act on the same thing at the same time — use \"then\".");
                    } else {
                        notes.add("Steps " + (n - 1) + " and " + n + " both control the same motion, so they will run in order.");
                    }
                }
            }
            prev = rs;
        }
        return new Result(errors.isEmpty(), errors, notes);
    }

    private static boolean sharesTarget(ResolvedStep a, ResolvedStep b) {
        Set<String> ids = new HashSet<>();
        for (TargetHandle t : a.targets()) ids.add(t.id());
        for (TargetHandle t : b.targets()) if (ids.contains(t.id())) return true;
        return false;
    }

    private static String names(List<Affinity> as) {
        StringBuilder sb = new StringBuilder();
        for (Affinity a : as) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(a.displayName());
        }
        return sb.toString();
    }
}
