package dev.magicmod.magic.mc;

import dev.magicmod.magic.core.execution.MatterWorld;
import dev.magicmod.magic.core.physics.BodyPhysics;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.physics.Vec;
import dev.magicmod.magic.core.resolve.TargetHandle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * {@link MatterWorld} over a live server level: transactional detach/place, placement validation, item recovery,
 * and all particles and sounds (vanilla assets only, scaled by material and motion, capped per tick).
 */
public final class MinecraftMatterWorld implements MatterWorld {
    private static final Map<ServerLevel, MinecraftMatterWorld> BY_LEVEL = new java.util.WeakHashMap<>();
    /** Live magical objects by body id, across all levels (server thread only). */
    private static final Map<String, MagicBlockEntity> LIVE = new HashMap<>();

    private final ServerLevel level;
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private long particleTick = -1;
    private int particlesThisTick;

    private MinecraftMatterWorld(ServerLevel level) {
        this.level = level;
    }

    public static MinecraftMatterWorld of(ServerLevel level) {
        return BY_LEVEL.computeIfAbsent(level, MinecraftMatterWorld::new);
    }

    public ServerLevel level() {
        return level;
    }

    void register(MagicBlockEntity e) {
        if (e.body() != null) LIVE.put(e.body().id, e);
    }

    static void clearAll() {
        LIVE.clear();
        BY_LEVEL.clear();
    }

    // ------------------------------------------------------------------ collision

    @Override
    public boolean solid(int x, int y, int z) {
        probe.set(x, y, z);
        if (!level.isLoaded(probe)) return true;             // never fall into, or load, unloaded chunks
        BlockState s = level.getBlockState(probe);
        return !s.getCollisionShape(level, probe).isEmpty();
    }

    @Override
    public boolean liquid(int x, int y, int z) {
        probe.set(x, y, z);
        return level.isLoaded(probe) && !level.getFluidState(probe).isEmpty();
    }

    // ------------------------------------------------------------------ matter

    @Override
    public Outcome<MagicBody> detach(TargetHandle block, String casterId) {
        String[] p = block.id().split(",");
        BlockPos pos;
        try {
            pos = new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
        } catch (RuntimeException e) {
            return Outcome.fail("That isn't a block.");
        }
        if (!level.isLoaded(pos)) return Outcome.fail("That's too far away.");
        BlockState state = level.getBlockState(pos);
        String why = MagicMaterials.whyImmovable(level, pos, state);
        if (why != null) return Outcome.fail("It won't move: " + why + ".");
        ServerPlayer caster = player(casterId);
        if (caster != null) {
            if (!caster.mayBuild() || !level.mayInteract(caster, pos)) return Outcome.fail("That ground is protected.");
            BlockEvent.BreakEvent ev = new BlockEvent.BreakEvent(level, pos, state, caster);   // claim/protection mods
            NeoForge.EVENT_BUS.post(ev);
            if (ev.isCanceled()) return Outcome.fail("That ground is protected.");
        }

        Vec centre = new Vec(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        MagicBody body = new MagicBody(UUID.randomUUID().toString(), MagicBody.Origin.EXISTING, MagicMaterials.materialOf(state),
                MagicMaterials.key(state), MagicMaterials.path(state), new int[]{pos.getX(), pos.getY(), pos.getZ()}, casterId, centre);
        MagicBlockEntity e = new MagicBlockEntity(MagicEntities.MAGIC_BLOCK.get(), level);
        e.attach(body, state);

        // Transaction: remove the block, then add the entity; undo the removal if the entity can't be added.
        if (!level.removeBlock(pos, false)) return Outcome.fail("It wouldn't come loose.");
        if (!level.addFreshEntity(e)) {
            level.setBlock(pos, state, Block.UPDATE_ALL);
            return Outcome.fail("It wouldn't come loose.");
        }
        register(e);
        return Outcome.ok(body);
    }

    @Override
    public Outcome<MagicBody> create(String material, Vec center, String casterId) {
        BlockState state = MagicMaterials.createdState(material);
        Vec at = center;
        for (int i = 0; i < 4 && BodyPhysics.blocked(at, this); i++) at = at.add(0, 1, 0);   // find free air
        if (BodyPhysics.blocked(at, this)) return Outcome.fail("There's no room to form it there.");
        MagicBody body = new MagicBody(UUID.randomUUID().toString(), MagicBody.Origin.CREATED, material, MagicMaterials.key(state),
                MagicMaterials.path(state), null, casterId, at);
        MagicBlockEntity e = new MagicBlockEntity(MagicEntities.MAGIC_BLOCK.get(), level);
        e.attach(body, state);
        if (!level.addFreshEntity(e)) return Outcome.fail("It couldn't form here.");
        register(e);
        return Outcome.ok(body);
    }

    @Override
    public Optional<MagicBody> body(String id) {
        MagicBlockEntity e = LIVE.get(id);
        if (e == null) return Optional.empty();
        if (e.isRemoved()) {
            LIVE.remove(id);
            return Optional.empty();
        }
        return Optional.ofNullable(e.body());
    }

    @Override
    public String placementProblem(int[] cell, MagicBody body, String casterId) {
        BlockPos pos = new BlockPos(cell[0], cell[1], cell[2]);
        if (level.isOutsideBuildHeight(pos)) return "that's outside the world";
        if (!level.getWorldBorder().isWithinBounds(pos)) return "that's beyond the world border";
        if (!level.isLoaded(pos)) return "that's too far away";
        BlockState here = level.getBlockState(pos);
        if (!here.canBeReplaced()) return "the space is already filled";
        ServerPlayer caster = player(casterId);
        if (caster != null && (!caster.mayBuild() || !level.mayInteract(caster, pos))) return "that ground is protected";
        AABB box = new AABB(pos);
        boolean blocked = !level.getEntities((Entity) null, box, x -> !(x instanceof MagicBlockEntity) && !(x instanceof ItemEntity)
                && x.isAlive() && !x.isSpectator()).isEmpty();
        if (blocked) return "something is in the way";
        BlockState place = stateOf(body);
        if (!place.canSurvive(level, pos)) return "it can't stand there";
        return null;
    }

    @Override
    public boolean placeBlock(MagicBody body, int[] cell) {
        BlockPos pos = new BlockPos(cell[0], cell[1], cell[2]);
        return level.setBlock(pos, stateOf(body), Block.UPDATE_ALL);
    }

    @Override
    public void dropAsItem(MagicBody body) {
        BlockPos pos = BlockPos.containing(body.pos.x(), body.pos.y(), body.pos.z());
        Block.dropResources(stateOf(body), level, pos);   // ordinary loot, exactly as if mined
    }

    @Override
    public void discard(MagicBody body) {
        MagicBlockEntity e = LIVE.remove(body.id);
        if (e != null && !e.isRemoved()) e.discard();
    }

    private BlockState stateOf(MagicBody body) {
        MagicBlockEntity e = LIVE.get(body.id);
        return e != null ? e.blockState() : MagicMaterials.createdState(body.material);
    }

    private ServerPlayer player(String id) {
        if (id == null) return null;
        try {
            return level.getServer().getPlayerList().getPlayer(UUID.fromString(id));
        } catch (IllegalArgumentException notUuid) {
            return null;
        }
    }

    // ------------------------------------------------------------------ effects (spec §17, §19)

    @Override
    public void effect(MagicBody body, Effect effect, double intensity) {
        BlockState state = stateOf(body);
        SoundType sound = state.getSoundType();
        double x = body.pos.x(), y = body.pos.y(), z = body.pos.z();
        double debris = body.profile.debris();
        switch (effect) {
            case DETACH -> {
                particles(new BlockParticleOption(ParticleTypes.BLOCK, state), x, y - 0.3, z, (int) (10 * debris), 0.45, 0.2, 0.45, 0.05);
                particles(new BlockParticleOption(ParticleTypes.FALLING_DUST, state), x, y - 0.5, z, (int) (4 * debris), 0.5, 0.05, 0.5, 0);
                play(sound.getHitSound(), x, y, z, 0.9f, 0.55f);
                play(sound.getBreakSound(), x, y, z, 0.35f, 0.6f);
            }
            case FORM -> play(sound.getStepSound(), x, y, z, 0.5f, 0.7f);
            case MOVE -> play(sound.getStepSound(), x, y, z, (float) Math.min(0.6, 0.15 + intensity), 0.6f);
            case BIND -> {
                particles(new BlockParticleOption(ParticleTypes.BLOCK, state), x, y - 0.45, z, (int) (6 * debris), 0.4, 0.05, 0.4, 0.02);
                play(sound.getPlaceSound(), x, y, z, 0.8f, 0.8f);
            }
            case SETTLE -> play(sound.getPlaceSound(), x, y, z, 0.6f, 0.9f);
            case DISSIPATE -> {
                particles(new BlockParticleOption(ParticleTypes.BLOCK, state), x, y, z, 14, 0.3, 0.3, 0.3, 0.06);
                play(sound.getBreakSound(), x, y, z, 0.45f, 1.25f);
            }
            case IMPACT -> {
                particles(new BlockParticleOption(ParticleTypes.BLOCK, state), x, y, z, (int) Math.min(20, 8 * intensity * debris * 4), 0.4, 0.4, 0.4, 0.1);
                play(sound.getFallSound(), x, y, z, (float) Math.min(1.0, 0.3 + intensity), 0.8f);
            }
            case DROP -> play(sound.getBreakSound(), x, y, z, 0.7f, 1.0f);
            case BIND_FAILED -> play(sound.getHitSound(), x, y, z, 0.6f, 1.4f);
            case RELEASE -> { }
        }
    }

    /** Per-tick ambient: falling dust while held, debris trails when fast, mineral gathering while forming. */
    void ambient(MagicBlockEntity e, MagicBody body) {
        if (!MagicConfig.PARTICLES.get()) return;
        BlockState state = e.blockState();
        double x = body.pos.x(), y = body.pos.y(), z = body.pos.z();
        double debris = body.profile.debris();
        long t = body.age + (body.seed & 31);
        if (body.formTicks < body.formTotal) {
            // fragments gathering inward: spawn on a shrinking shell with velocity toward the centre
            double progress = body.formTotal == 0 ? 1 : body.formTicks / (double) body.formTotal;
            double r = 1.6 - 1.1 * progress;
            for (int i = 0; i < 3; i++) {
                double a = (t * 1.7 + i * 2.1), b = (t * 0.9 + i * 1.3);
                double dx = Math.cos(a) * Math.sin(b), dy = Math.cos(b), dz = Math.sin(a) * Math.sin(b);
                particle0(new BlockParticleOption(ParticleTypes.BLOCK, state), x + dx * r, y + dy * r, z + dz * r, -dx, -dy, -dz, 0.12);
            }
            if (body.formTicks % 6 == 0) play(state.getSoundType().getStepSound(), x, y, z, 0.25f, 0.6f + (float) progress * 0.4f);
            return;
        }
        if (body.dissipating()) {
            particles(new BlockParticleOption(ParticleTypes.BLOCK, state), x, y, z, 3, 0.3, 0.3, 0.3, 0.04);
            return;
        }
        if (body.detachTicks > 0) {
            if (body.detachTicks % 3 == 0)
                particles(new BlockParticleOption(ParticleTypes.FALLING_DUST, state), x, y - 0.5, z, (int) Math.max(1, 2 * debris), 0.45, 0.02, 0.45, 0);
            return;
        }
        double speed = body.vel.length();
        if (body.controlled() && speed < 0.05 && t % (body.steady ? 60 : 28) == 0) {
            particles(new BlockParticleOption(ParticleTypes.FALLING_DUST, state), x, y - 0.5, z, debris > 1 ? 2 : 1, 0.3, 0.02, 0.3, 0);
        } else if (speed > 0.12 && t % 3 == 0) {
            particles(new BlockParticleOption(ParticleTypes.BLOCK, state), x - body.vel.x() * 2, y - body.vel.y() * 2, z - body.vel.z() * 2,
                    (int) Math.max(1, debris * speed * 4), 0.2, 0.2, 0.2, 0.02);
        }
    }

    private boolean budget(int n) {
        long now = level.getGameTime();
        if (now != particleTick) {
            particleTick = now;
            particlesThisTick = 0;
        }
        if (particlesThisTick + n > MagicConfig.MAX_PARTICLES_PER_TICK.get()) return false;
        particlesThisTick += n;
        return true;
    }

    private void particles(net.minecraft.core.particles.ParticleOptions p, double x, double y, double z, int count,
                           double dx, double dy, double dz, double speed) {
        if (count <= 0 || !MagicConfig.PARTICLES.get() || !budget(count)) return;
        level.sendParticles(p, x, y, z, count, dx, dy, dz, speed);
    }

    /** One particle with an explicit direction (count 0 makes the offset a velocity). */
    private void particle0(net.minecraft.core.particles.ParticleOptions p, double x, double y, double z,
                           double vx, double vy, double vz, double speed) {
        if (!budget(1)) return;
        level.sendParticles(p, x, y, z, 0, vx, vy, vz, speed);
    }

    private void play(SoundEvent sound, double x, double y, double z, float volume, float pitch) {
        level.playSound(null, x, y, z, sound, SoundSource.BLOCKS, volume, pitch);
    }
}
