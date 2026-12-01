package dev.magicmod.magic.mc;

import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.resolve.Position;
import dev.magicmod.magic.core.resolve.TargetHandle;
import dev.magicmod.magic.core.resolve.WorldView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * {@link WorldView} over a live server world, captured at the moment an instruction is received (spec §6.1).
 * Read-only. Gaze hits floating magical objects as well as blocks, so "raise this stone" while looking at a
 * held stone moves that stone instead of digging up another.
 */
public final class MinecraftWorldView implements WorldView {
    private final ServerPlayer player;
    private final Level level;
    private final Optional<TargetHandle> gaze;
    private final Optional<Position> gazePoint;

    public MinecraftWorldView(ServerPlayer player, double range) {
        this.player = player;
        this.level = player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        HitResult hit = player.pick(range, 1.0f, false);
        double blockDist = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().distanceTo(eye) : Double.MAX_VALUE;

        // magical objects in front of the block hit take priority
        MagicBlockEntity best = null;
        Vec3 bestPoint = null;
        double bestDist = blockDist;
        AABB sweep = new AABB(eye, end).inflate(1.0);
        for (MagicBlockEntity e : level.getEntitiesOfClass(MagicBlockEntity.class, sweep)) {
            if (e.body() == null || !e.body().alive()) continue;
            Optional<Vec3> clip = e.getBoundingBox().inflate(0.05).clip(eye, end);
            if (clip.isPresent() && clip.get().distanceTo(eye) < bestDist) {
                best = e;
                bestPoint = clip.get();
                bestDist = clip.get().distanceTo(eye);
            }
        }
        if (best != null) {
            MagicBody b = best.body();
            this.gaze = Optional.of(new TargetHandle(TargetHandle.Kind.MAGIC_OBJECT, b.id, b.material,
                    new Position(b.pos.x(), b.pos.y(), b.pos.z()), true, null, "magical " + MagicMaterials.path(best.blockState()).replace('_', ' ')));
            this.gazePoint = Optional.of(new Position(bestPoint.x, bestPoint.y, bestPoint.z));
        } else if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult bhr) {
            BlockPos pos = bhr.getBlockPos();
            this.gaze = Optional.of(handle(pos, level.getBlockState(pos)));
            Vec3 l = bhr.getLocation();
            this.gazePoint = Optional.of(new Position(l.x, l.y, l.z));
        } else {
            this.gaze = Optional.empty();
            this.gazePoint = Optional.empty();
        }
    }

    @Override
    public Position casterPosition() {
        Vec3 p = player.position();
        return new Position(p.x, p.y, p.z);
    }

    @Override
    public Position casterFront() {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        return new Position(eye.x + look.x * 2.5, eye.y - 0.3, eye.z + look.z * 2.5);
    }

    @Override
    public Optional<TargetHandle> gazeTarget() {
        return gaze;
    }

    @Override
    public Optional<Position> gazePoint() {
        return gazePoint;
    }

    @Override
    public List<TargetHandle> findMaterial(String material, Position center, double radius, int max) {
        int r = (int) Math.ceil(Math.min(radius, 16));
        BlockPos c = BlockPos.containing(center.x(), center.y(), center.z());
        List<TargetHandle> out = new ArrayList<>();
        // Bounded cube scan: at most (2r+1)^3 checks with r <= 16, once per instruction — never per tick.
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            if (!level.isLoaded(p)) continue;
            BlockState s = level.getBlockState(p);
            if (!material.equals(MagicMaterials.materialOf(s))) continue;
            TargetHandle h = handle(p.immutable(), s);
            if (h.manipulable() && h.position().distanceTo(center) <= radius) out.add(h);
        }
        out.sort(Comparator.comparingDouble(h -> h.position().distanceTo(center)));
        return out.size() > max ? out.subList(0, max) : out;
    }

    private TargetHandle handle(BlockPos pos, BlockState state) {
        String id = pos.getX() + "," + pos.getY() + "," + pos.getZ();
        Position p = new Position(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        String name = MagicMaterials.path(state).replace('_', ' ');
        String why = MagicMaterials.whyImmovable(level, pos, state);
        String material = MagicMaterials.materialOf(state);
        if (why != null && material == null) return new TargetHandle(TargetHandle.Kind.BLOCK, id, null, p, !state.isAir() && !state.hasBlockEntity(), why, name);
        if (why != null) return TargetHandle.unmanipulable(TargetHandle.Kind.BLOCK, id, p, name, why);
        return TargetHandle.block(id, material, p, name);
    }
}
