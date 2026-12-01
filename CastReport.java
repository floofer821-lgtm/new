package dev.magicmod.magic.core.engine;

import dev.magicmod.magic.core.affinity.Validator;
import dev.magicmod.magic.core.language.ParseResult;
import dev.magicmod.magic.core.resolve.Resolution;

import java.util.List;
import java.util.Locale;

/**
 * Full trace of one instruction through the pipeline — the data behind the debug overlay (spec 16.3).
 */
public record CastReport(String text, Outcome outcome, String feedback, ParseResult parse, Resolution resolution,
                         Validator.Result validation, double estimatedCost, List<String> executed) {

    /** CAST = understood, validated and ACCEPTED by the executor. Physical completion is reported later. */
    public enum Outcome { CAST, CLARIFY, REJECTED }

    public String debug() {
        StringBuilder sb = new StringBuilder();
        sb.append("Heard: \"").append(text).append("\"\n");
        if (parse != null) {
            sb.append("Tokens: ").append(parse.tokenDebug()).append('\n');
            if (parse.ok()) sb.append("Instructions:\n").append(parse.program().describe());
        }
        if (resolution != null && resolution.ok()) {
            for (var rs : resolution.steps()) {
                sb.append("  step ").append(rs.step().index() + 1).append(" targets: ").append(rs.targets());
                if (rs.selection() != null) sb.append(" from ").append(rs.selection());
                if (rs.destination() != null) sb.append(" → ").append(rs.destination());
                sb.append('\n');
            }
        }
        if (validation != null && !validation.notes().isEmpty()) sb.append("Notes: ").append(validation.notes()).append('\n');
        if (outcome == Outcome.CAST) sb.append(String.format(Locale.ROOT, "Estimated energy: %.1f (not charged before 0.1.4)%n", estimatedCost));
        sb.append("Outcome: ").append(outcome).append(" — ").append(feedback).append('\n');
        if (executed != null) for (String e : executed) sb.append("  ").append(e).append('\n');
        return sb.toString();
    }
}
