package dev.magicmod.magic.mc;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entity registrations. */
public final class MagicEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MagicMod.MOD_ID);

    /**
     * A block-shaped magical object. Updates every tick (updateInterval 1) so clients can interpolate smoothly;
     * tracking range 10 chunks. Cannot be summoned by command, is fire-immune.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<MagicBlockEntity>> MAGIC_BLOCK = ENTITIES.register("magic_block",
            () -> EntityType.Builder.<MagicBlockEntity>of(MagicBlockEntity::new, MobCategory.MISC)
                    .sized(0.98f, 0.98f)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .noSummon()
                    .build("magic_block"));

    private MagicEntities() {}
}
