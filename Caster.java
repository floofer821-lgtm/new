package dev.magicmod.magic.core.engine;

import dev.magicmod.magic.core.affinity.Affinity;
import dev.magicmod.magic.core.resolve.WorkingMemory;
import dev.magicmod.magic.core.resolve.WorldView;

import java.util.List;

/** Everything the engine needs to know about one caster for one instruction. */
public record Caster(String name, List<Affinity> affinities, WorkingMemory memory, WorldView world) {}
