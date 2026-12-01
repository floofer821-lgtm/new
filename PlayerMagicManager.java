package dev.magicmod.magic.mc;

import dev.magicmod.magic.core.affinity.Affinity;
import dev.magicmod.magic.core.affinity.AffinityRegistry;
import dev.magicmod.magic.core.animation.AnimationSelector;
import dev.magicmod.magic.core.engine.MagicInterpreter;
import dev.magicmod.magic.core.execution.CasterMagic;
import dev.magicmod.magic.core.language.Lexicon;
import dev.magicmod.magic.core.language.OperationRegistry;
import dev.magicmod.magic.core.physics.CasterFrame;
import dev.magicmod.magic.core.physics.Vec;
import dev.magicmod.magic.core.session.CastingSession;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side per-player magic: session, working memory, controlled objects and scheduler ({@link CasterMagic}).
 * Ticks every caster once per server tick and handles lifecycle events (spec Update 1 §22):
 * death → magic collapses (existing matter falls, created crumbles); logout / dimension change → existing matter is
 * set down gently, created crumbles; server stop → created matter is never saved, existing matter is saved and settles
 * back into the world on the next load.
 */
public final class PlayerMagicManager {
    private static final AffinityRegistry AFFINITIES = AffinityRegistry.standard();
    private static volatile MagicInterpreter interpreter;
    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    public static final class State {
        public final CasterMagic magic;
        public CastingSession session = new CastingSession(MagicConfig.sessionConfig());
        public boolean debug;
        public boolean dryRun;
        CasterFrame frame;
        AnimationSelector.Pose pose = AnimationSelector.Pose.IDLE;
        long lastReleaseTick = -1000;

        State(UUID id) {
            this.magic = new CasterMagic(id.toString());
        }

        public AnimationSelector.Pose pose() {
            return pose;
        }
    }

    private PlayerMagicManager() {}

    public static MagicInterpreter interpreter() {
        MagicInterpreter i = interpreter;
        if (i == null) {
            synchronized (PlayerMagicManager.class) {
                if (interpreter == null) interpreter = new MagicInterpreter(Lexicon.defaultEnglish(), OperationRegistry.standard(),
                        MagicConfig.languageDefaults(), MagicConfig.limits());
                i = interpreter;
            }
        }
        return i;
    }

    static void rebuild() {
        interpreter = null;
        STATES.values().forEach(s -> s.session = new CastingSession(MagicConfig.sessionConfig()));
    }

    public static State state(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), State::new);
    }

    /** Preview: every player is an Earth mage (roadmap: "Earth affinity for testing"). */
    public static List<Affinity> affinities(ServerPlayer player) {
        return List.of(AFFINITIES.get("earth").orElseThrow());
    }

    /** The caster frame computed this tick, if the controller is online in that level. */
    static CasterFrame frameOf(String controller, ServerLevel level) {
        try {
            UUID id = UUID.fromString(controller);
            State s = STATES.get(id);
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            if (s == null || p == null || p.level() != level || !p.isAlive()) return null;
            return s.frame != null ? s.frame : frame(p);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static boolean owns(String controller, String bodyId) {
        try {
            State s = STATES.get(UUID.fromString(controller));
            return s != null && s.magic.owns(bodyId);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static CasterFrame frame(ServerPlayer p) {
        Vec3 feet = p.position();
        HitResult hit = p.pick(MagicConfig.limits().maxRange(), 1.0f, false);
        Vec gaze = hit.getType() == HitResult.Type.MISS ? null : new Vec(hit.getLocation().x, hit.getLocation().y, hit.getLocation().z);
        return new CasterFrame(new Vec(feet.x, feet.y, feet.z), p.getYRot(), gaze, p.getEyeHeight());
    }

    // ------------------------------------------------------------------ events

    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        var settings = MagicConfig.execution();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            State s = STATES.get(p.getUUID());
            if (s == null) continue;
            s.frame = frame(p);
            MinecraftMatterWorld world = MinecraftMatterWorld.of(p.serverLevel());
            s.magic.tick(s.frame, world, settings);
            var bodies = s.magic.bodies(world);
            if (bodies.isEmpty() && s.pose.gesture() != AnimationSelector.Gesture.IDLE && s.pose.gesture() != AnimationSelector.Gesture.RELEASE)
                s.lastReleaseTick = s.magic.now();
            s.pose = AnimationSelector.select(s.magic.activeTasks(), bodies, s.frame, s.magic.now() - s.lastReleaseTick);
            for (String line : s.magic.drainFeedback()) p.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }
    }

    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        State s = STATES.remove(event.getEntity().getUUID());
        if (s != null && event.getEntity() instanceof ServerPlayer p)
            s.magic.collapseAll(MinecraftMatterWorld.of(p.serverLevel()), MagicConfig.tuning(), true);
    }

    static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        State s = STATES.get(p.getUUID());
        if (s != null) {
            s.magic.collapseAll(MinecraftMatterWorld.of(p.serverLevel()), MagicConfig.tuning(), false);
            s.session.cancel();
        }
    }

    static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        State s = STATES.get(p.getUUID());
        ServerLevel from = p.getServer() == null ? null : p.getServer().getLevel(event.getFrom());
        if (s != null && from != null) s.magic.collapseAll(MinecraftMatterWorld.of(from), MagicConfig.tuning(), true);
    }

    static void onServerStopping(ServerStoppingEvent event) {
        STATES.clear();
        MinecraftMatterWorld.clearAll();
        interpreter = null;
    }

}
