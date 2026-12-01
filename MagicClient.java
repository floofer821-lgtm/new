package dev.magicmod.magic.mc.client;

import dev.magicmod.magic.mc.MagicEntities;
import dev.magicmod.magic.mc.MagicMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client-only registrations. Loaded only on the physical client (Dist.CLIENT). */
@EventBusSubscriber(modid = MagicMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MagicClient {
    private MagicClient() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(MagicEntities.MAGIC_BLOCK.get(), MagicBlockRenderer::new);
    }
}
