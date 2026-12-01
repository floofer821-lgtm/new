package dev.magicmod.magic.mc;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Entry point. 0.1.0 "Manifestation": registers the magical block entity, configuration, the {@code /magic} text
 * interface, per-player magic ticking and lifecycle handling. Client rendering is registered separately in
 * {@code dev.magicmod.magic.mc.client.MagicClient} (client-only class, never loaded on dedicated servers).
 */
@Mod(MagicMod.MOD_ID)
public final class MagicMod {
    public static final String MOD_ID = "magic";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MagicMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, MagicConfig.SPEC);
        MagicEntities.ENTITIES.register(modEventBus);

        NeoForge.EVENT_BUS.addListener(MagicCommands::register);
        NeoForge.EVENT_BUS.addListener(PlayerMagicManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(PlayerMagicManager::onLogout);
        NeoForge.EVENT_BUS.addListener(PlayerMagicManager::onDeath);
        NeoForge.EVENT_BUS.addListener(PlayerMagicManager::onDimensionChange);
        NeoForge.EVENT_BUS.addListener(PlayerMagicManager::onServerStopping);

        // Config values are not loaded during construction; the interpreter is built lazily on first use.
        LOGGER.info("Magic loaded — vocabulary OK ({} entries).", dev.magicmod.magic.core.language.Lexicon.defaultEnglish().size());
    }
}
