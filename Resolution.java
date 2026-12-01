package dev.magicmod.magic.core.resolve;

import dev.magicmod.magic.core.language.Ast;

import java.util.List;
import java.util.Locale;

/** Output of stage 7 (target and reference resolution). */
public record Resolution(Status status, List<ResolvedStep> steps, List<String> messages) {

    public enum Status {
        OK,
        /** Understood, but the intended target is ambiguous — ask the player. */
        CLARIFY,
        /** Understood, but cannot be applied (nothing to act on, too many objects...). */
        REJECTED
    }

    public boolean ok() {
        return status == Status.OK;
    }

    /** How a destination tracks the world over time (spec 6.2). */
    public enum AnchorMode {
        /** Captured once: "here", "there", "across the creek". */
        FIXED,
        /** Follows the caster: "above me", "follow me". */
        FOLLOW_CASTER,
        /** Follows where the caster looks: "where I look". */
        FOLLOW_GAZE,
        /** Follows other controlled objects: "beside it". */
        FOLLOW_TARGETS
    }

    public record ResolvedPlace(Ast.SpatialRelation relation, AnchorMode mode, Position snapshot, String description) {
        @Override
        public String toString() {
            return relation.name().toLowerCase(Locale.ROOT) + " " + description + " [" + mode.name().toLowerCase(Locale.ROOT)
                    + " @" + snapshot + "]";
        }
    }

    /**
     * @param targets    what this step acts on
     * @param focusAfter what "it"/"them" refer to afterwards (differs from targets for "that one too")
     */
    public record ResolvedStep(Ast.Step step, List<TargetHandle> targets, List<TargetHandle> focusAfter, boolean createsNew,
                               ResolvedPlace destination, ResolvedPlace selection) {
        public Ast.Instruction instruction() {
            return step.instruction();
        }
    }
}
