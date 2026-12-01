package dev.magicmod.magic.mc;

import dev.magicmod.magic.core.execution.BodyRuntime;
import dev.magicmod.magic.core.physics.CasterFrame;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.physics.MotionTuning;
import dev.magicmod.magic.core.physics.Vec;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Minecraft representation of a {@link MagicBody}. The server simulates the body (pure core code) and mirrors
 * position, rotation, appearance and phase to clients; clients interpolate between updates so motion is smooth at
 * any frame rate. Renders the ORIGINAL block state, so textures, tints and resource packs apply.
 *
 * Saved to disk only for EXISTING world matter (so it can never be lost). On load it is "orphaned" and settles
 * back into the world. Created matter is never saved, so it can never survive a restart as a resource.
 */
public class MagicBlockEntity extends Entity {
    private static final EntityDataAccessor<BlockState> DATA_BLOCK = SynchedEntityData.defineId(MagicBlockEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Vector3f> DATA_ROT = SynchedEntityData.defineId(MagicBlockEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> DATA_SCALE = SynchedEntityData.defineId(MagicBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> DATA_PHASE = SynchedEntityData.defineId(MagicBlockEntity.class, EntityDataSerializers.BYTE);

    static final byte PHASE_DETACHING = 1, PHASE_FORMING = 2, PHASE_DISSIPATING = 4, PHASE_BINDING = 8, PHASE_STEADY = 16;

    // ---- server
    private MagicBody body;
    private boolean orphaned;
    private final Map<Integer, Long> lastHit = new HashMap<>();

    // ---- client interpolation
    private double lerpX, lerpY, lerpZ;
    private int lerpSteps;
    private final Vector3f clientRot = new Vector3f(), clientRotO = new Vector3f();
    private float clientScale = 1f, clientScaleO = 1f;
    private boolean clientInitialised;

    public MagicBlockEntity(EntityType<? extends MagicBlockEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Server: bind this entity to its simulated body. */
    void attach(MagicBody body, BlockState appearance) {
        this.body = body;
        this.entityData.set(DATA_BLOCK, appearance);
        setPos(body.pos.x(), body.pos.y() - 0.5, body.pos.z());
        syncVisuals();
    }

    public MagicBody body() {
        return body;
    }

    public BlockState blockState() {
        return this.entityData.get(DATA_BLOCK);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BLOCK, Blocks.STONE.defaultBlockState());
        builder.define(DATA_ROT, new Vector3f());
        builder.define(DATA_SCALE, 1f);
        builder.define(DATA_PHASE, (byte) 0);
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) clientTick();
        else serverTick((ServerLevel) level());
    }

    private void serverTick(ServerLevel level) {
        if (body == null) {        // malformed save data — nothing to recover
            discard();
            return;
        }
        MinecraftMatterWorld world = MinecraftMatterWorld.of(level);
        world.register(this);
        MotionTuning tuning = MagicConfig.tuning();

        if (orphaned) {
            orphaned = false;
            BodyRuntime.settleGently(body, world, tuning);
        }
        CasterFrame frame = null;
        if (body.controller != null) {
            frame = PlayerMagicManager.frameOf(body.controller, level);
            if (frame == null || !PlayerMagicManager.owns(body.controller, body.id)) {
                // controller gone (logout, other dimension, reload) — never leave magic hanging
                BodyRuntime.settleGently(body, world, tuning);
                frame = null;
            }
        }
        BodyRuntime.tick(body, frame, world, tuning);
        if (isRemoved() || !body.alive()) return;

        setPos(body.pos.x(), body.pos.y() - 0.5, body.pos.z());
        syncVisuals();
        world.ambient(this, body);
        impacts(level);
    }

    private void syncVisuals() {
        Vector3f r = new Vector3f((float) body.rot.x(), (float) body.rot.y(), (float) body.rot.z());
        if (!r.equals(this.entityData.get(DATA_ROT), 0.01f)) this.entityData.set(DATA_ROT, r);
        float scale = 1f;
        if (body.formTicks < body.formTotal) scale = body.formTotal == 0 ? 1f : (float) body.formTicks / body.formTotal;
        if (body.dissipating()) scale = Math.max(0f, body.dissipateTicks / (float) Math.max(1, MagicConfig.tuning().dissipateTicks()));
        if (Math.abs(scale - this.entityData.get(DATA_SCALE)) > 0.001f) this.entityData.set(DATA_SCALE, scale);
        byte phase = 0;
        if (body.detachTicks > 0) phase |= PHASE_DETACHING;
        if (body.formTicks < body.formTotal) phase |= PHASE_FORMING;
        if (body.dissipating()) phase |= PHASE_DISSIPATING;
        if (body.bindState == MagicBody.BindState.PENDING) phase |= PHASE_BINDING;
        if (body.steady) phase |= PHASE_STEADY;
        if (phase != this.entityData.get(DATA_PHASE)) this.entityData.set(DATA_PHASE, phase);
    }

    /** Fast heavy objects hurt what they hit — once per contact, scaled by mass and speed, bounded by config. */
    private void impacts(ServerLevel level) {
        double speed = Math.max(body.vel.length(), body.lastImpactSpeed);
        if (!MagicConfig.IMPACT_DAMAGE.get() || speed < MagicConfig.tuning().impactSpeed()) return;
        long now = level.getGameTime();
        UUID controller = body.controller == null ? null : UUID.fromString(body.controller);
        for (Entity e : level.getEntities(this, getBoundingBox().inflate(0.1), x -> x instanceof LivingEntity && x.isAlive())) {
            if (controller != null && e.getUUID().equals(controller)) continue;   // never your own stone
            if (e instanceof ServerPlayer && !level.getServer().isPvpAllowed()) continue;
            Long last = lastHit.get(e.getId());
            if (last != null && now - last < 10) continue;
            lastHit.put(e.getId(), now);
            float dmg = (float) Math.min(MagicConfig.MAX_IMPACT_DAMAGE.get(), body.profile.mass() * speed * MagicConfig.IMPACT_DAMAGE_SCALE.get());
            DamageSource src = level.damageSources().fallingBlock(this);
            e.hurt(src, dmg);
        }
        if (lastHit.size() > 32) lastHit.clear();
    }

    // ------------------------------------------------------------------ client

    private void clientTick() {
        if (lerpSteps > 0) {
            double nx = getX() + (lerpX - getX()) / lerpSteps;
            double ny = getY() + (lerpY - getY()) / lerpSteps;
            double nz = getZ() + (lerpZ - getZ()) / lerpSteps;
            lerpSteps--;
            setPos(nx, ny, nz);
        }
        Vector3f target = this.entityData.get(DATA_ROT);
        if (!clientInitialised) {       // no swing-in from zero on the first frame
            clientRot.set(target);
            clientScale = this.entityData.get(DATA_SCALE);
            clientInitialised = true;
        }
        clientRotO.set(clientRot);
        clientRot.set(target);
        clientScaleO = clientScale;
        clientScale = this.entityData.get(DATA_SCALE);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpSteps = Math.max(1, Math.min(steps, 3));
    }

    /** Interpolated (yaw, pitch, roll) for rendering at this frame. */
    public Vector3f renderRotation(float partialTick) {
        return new Vector3f(
                Mth.rotLerp(partialTick, clientRotO.x(), clientRot.x()),
                Mth.rotLerp(partialTick, clientRotO.y(), clientRot.y()),
                Mth.rotLerp(partialTick, clientRotO.z(), clientRot.z()));
    }

    /** 0..1 — grows while forming, shrinks while crumbling. Eased for a gathered, not popped, appearance. */
    public float renderScale(float partialTick) {
        float s = Mth.lerp(partialTick, clientScaleO, clientScale);
        byte phase = this.entityData.get(DATA_PHASE);
        if ((phase & PHASE_FORMING) != 0) return 0.12f + 0.88f * (1 - (1 - s) * (1 - s));
        if ((phase & PHASE_DISSIPATING) != 0) return 0.25f + 0.75f * s;
        return 1f;
    }

    /** Small tremble while a block loosens from the ground (spec §6, §17.1). */
    public Vec3 renderJitter(float partialTick) {
        byte phase = this.entityData.get(DATA_PHASE);
        if ((phase & PHASE_DETACHING) == 0) return Vec3.ZERO;
        float t = tickCount + partialTick;
        double a = 0.025;
        return new Vec3(Math.sin(t * 2.7) * a, Math.abs(Math.sin(t * 1.9)) * a * 0.6, Math.cos(t * 3.1) * a);
    }

    public boolean isForming() {
        return (this.entityData.get(DATA_PHASE) & PHASE_FORMING) != 0;
    }

    // ------------------------------------------------------------------ persistence

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (body == null) return;
        tag.put("BlockState", NbtUtils.writeBlockState(blockState()));
        tag.putString("BodyId", body.id);
        tag.putString("Origin", body.origin.name());
        tag.putString("Material", body.material);
        if (body.originCell != null) tag.putIntArray("OriginCell", body.originCell);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        BlockState state = NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK), tag.getCompound("BlockState"));
        if (state.isAir() || !tag.contains("BodyId")) return;       // body stays null → discarded on first tick
        MagicBody.Origin origin = "CREATED".equals(tag.getString("Origin")) ? MagicBody.Origin.CREATED : MagicBody.Origin.EXISTING;
        int[] cell = tag.contains("OriginCell") ? tag.getIntArray("OriginCell") : null;
        Vec centre = new Vec(getX(), getY() + 0.5, getZ());
        MagicBody b = new MagicBody(tag.getString("BodyId"), origin, tag.getString("Material"), MagicMaterials.key(state),
                MagicMaterials.path(state), cell, null, centre);
        b.controller = null;
        this.body = b;
        this.orphaned = true;
        this.entityData.set(DATA_BLOCK, state);
    }

    /** Only real world matter is written to disk; temporary matter can never outlive the session. */
    @Override
    public boolean shouldBeSaved() {
        return body != null && body.origin == MagicBody.Origin.EXISTING && body.alive() && super.shouldBeSaved();
    }

    // ------------------------------------------------------------------ inert to everything else

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }
}
