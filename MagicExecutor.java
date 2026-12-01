package dev.magicmod.magic.core.engine;

import dev.magicmod.magic.core.resolve.Resolution;
import dev.magicmod.magic.core.resolve.WorkingMemory;

import java.util.List;

/**
 * Stage 12. Receives only programs that passed every earlier stage. Implementations:
 * {@link DryRunExecutor} (describes, changes nothing in the world) and
 * {@link dev.magicmod.magic.core.execution.PhysicalExecutor} (schedules real operations).
 *
 * Accepting a program is NOT completing it: physical operations start and finish over later ticks and
 * report through the caster's feedback queue.
 */
public interface MagicExecutor {
    Result execute(Resolution resolution, WorkingMemory memory);

    /**
     * @param accepted false if the executor refused the whole program (nothing happened)
     * @param feedback one concise line for the player
     * @param lines    detail lines for debug output
     */
    record Result(boolean accepted, String feedback, List<String> lines) {
        public static Result rejected(String why) {
            return new Result(false, why, List.of());
        }
    }
}
