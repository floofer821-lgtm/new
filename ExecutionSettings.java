package dev.magicmod.magic.core.execution;

import dev.magicmod.magic.core.language.LanguageDefaults;
import dev.magicmod.magic.core.physics.MotionTuning;

/**
 * Safety limits and tuning for physical execution (spec §21). Provisional testing values; all configurable.
 *
 * @param minTicksBetweenInstructions operation-frequency limit per caster
 * @param maxActiveTasks              maximum simultaneous scheduled operations per caster
 * @param maxCreatePerInstruction     blocks one creation instruction may manifest
 * @param maxControlDistance          beyond this distance from the caster, control is lost (object settles)
 * @param createdMatterLifetimeTicks  unbound created matter crumbles after this long even while controlled (0 = never)
 */
public record ExecutionSettings(MotionTuning tuning, LanguageDefaults defaults, int minTicksBetweenInstructions,
                                int maxActiveTasks, int maxCreatePerInstruction, double maxControlDistance,
                                long createdMatterLifetimeTicks) {
    public static ExecutionSettings standard() {
        return new ExecutionSettings(MotionTuning.standard(), LanguageDefaults.standard(), 4, 32, 16, 64.0, 20L * 60 * 10);
    }
}
