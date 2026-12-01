package dev.magicmod.magic.core.execution;

import java.util.List;

import dev.magicmod.magic.core.physics.MagicBody;

/**
 * Hook for the future energy system (spec §21): checked before an operation starts and every tick while
 * effects are sustained. Mana is not consumed in 0.1.0 so physics can be tested freely, but the checks run
 * through this interface — unlimited energy is a replaceable policy, not a hardcoded assumption.
 */
public interface EnergyPolicy {
    /** @return null to allow, or a reason to refuse starting the task */
    String beforeStart(Task task, double estimatedCost);

    /** @return null to keep sustaining, or a reason to collapse the caster's magic */
    String sustain(CasterMagic caster, List<MagicBody> sustained);

    EnergyPolicy NOT_CHARGED = new EnergyPolicy() {
        @Override
        public String beforeStart(Task task, double estimatedCost) {
            return null;
        }

        @Override
        public String sustain(CasterMagic caster, List<MagicBody> sustained) {
            return null;
        }
    };
}
