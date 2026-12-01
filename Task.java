package dev.magicmod.magic.core.execution;

import dev.magicmod.magic.core.language.Ast;
import dev.magicmod.magic.core.resolve.Resolution.ResolvedStep;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One scheduled operation (one step of a spoken program) moving through its lifecycle:
 * WAITING → RUNNING → COMPLETED | FAILED | INTERRUPTED | CANCELLED. (spec §4: understood ≠ accepted ≠ started ≠ completed)
 */
public final class Task {

    public enum State { WAITING, RUNNING, COMPLETED, FAILED, INTERRUPTED, CANCELLED }

    /** A spoken program: its steps share a map from resolved handles to the bodies they became. */
    public static final class Program {
        public final int id;
        public final String text;
        final Map<String, String> handleToBody = new LinkedHashMap<>();

        Program(int id, String text) {
            this.id = id;
            this.text = text;
        }
    }

    public final int id;
    public final Program program;
    public final ResolvedStep step;
    public final List<Task> dependsOn = new ArrayList<>();
    public State state = State.WAITING;
    public final List<String> bodyIds = new ArrayList<>();
    final Map<String, Integer> goalVersions = new LinkedHashMap<>();
    final List<String> problems = new ArrayList<>();
    public long startedTick = -1, finishedTick = -1, deadline;
    public String outcome;           // player-facing completion line
    boolean continuous;              // rotation/following: complete once established

    Task(int id, Program program, ResolvedStep step) {
        this.id = id;
        this.program = program;
        this.step = step;
    }

    public Ast.Instruction instruction() {
        return step.instruction();
    }

    public String op() {
        return step.instruction().operation;
    }

    public boolean finished() {
        return state != State.WAITING && state != State.RUNNING;
    }

    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append('#').append(id).append(' ').append(op().toUpperCase(Locale.ROOT)).append(' ').append(state.name().toLowerCase(Locale.ROOT));
        if (!dependsOn.isEmpty()) {
            sb.append(" after");
            for (Task d : dependsOn) sb.append(" #").append(d.id);
        }
        if (!bodyIds.isEmpty()) sb.append(" bodies=").append(bodyIds.size());
        if (outcome != null) sb.append(" — ").append(outcome);
        return sb.toString();
    }
}
