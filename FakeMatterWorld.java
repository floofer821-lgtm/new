package dev.magicmod.magic;

import dev.magicmod.magic.core.execution.MatterWorld;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.physics.Vec;
import dev.magicmod.magic.core.resolve.Position;
import dev.magicmod.magic.core.resolve.TargetHandle;
import dev.magicmod.magic.core.resolve.WorldView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * In-memory block world for physical-engine tests: blocks, liquids, entity-occupied cells, protected cells,
 * magical bodies, drops and an effect log. Implements both what the interpreter reads ({@link WorldView}) and
 * what the executor changes ({@link MatterWorld}).
 */
final class FakeMatterWorld implements MatterWorld, WorldView {
    final Map<String, String> blocks = new HashMap<>();        // "x,y,z" → block key
    final Set<String> water = new HashSet<>();
    final Set<String> occupied = new HashSet<>();               // cells with a mob/player inside
    final Set<String> protectedCells = new HashSet<>();
    final Map<String, MagicBody> bodies = new LinkedHashMap<>();
    final Map<String, Integer> placements = new HashMap<>();   // body id → times placed (must be ≤ 1)
    final List<String> drops = new ArrayList<>();
    final List<String> effects = new ArrayList<>();
    boolean failNextPlacement;

    Vec feet = new Vec(0.5, 64, 0.5);
    double yaw = 0;                    // facing +Z
    int[] gazeCell;
    String gazeBody;
    Vec gazePoint;

    FakeMatterWorld floor(int y, int radius, String block) {
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++) blocks.put(x + "," + y + "," + z, block);
        return this;
    }

    FakeMatterWorld set(int x, int y, int z, String block) {
        if (block == null) blocks.remove(x + "," + y + "," + z);
        else blocks.put(x + "," + y + "," + z, block);
        return this;
    }

    FakeMatterWorld lookAt(int x, int y, int z) {
        gazeCell = new int[]{x, y, z};
        gazeBody = null;
        gazePoint = new Vec(x + 0.5, y + 1.0, z + 0.5);
        return this;
    }

    FakeMatterWorld lookAtBody(MagicBody b) {
        gazeBody = b.id;
        gazeCell = null;
        gazePoint = b.pos;
        return this;
    }

    FakeMatterWorld lookAtPoint(double x, double y, double z) {
        gazeBody = null;
        gazeCell = null;
        gazePoint = new Vec(x, y, z);
        return this;
    }

    static String material(String blockKey) {
        return switch (blockKey) {
            case "minecraft:stone", "minecraft:cobblestone", "minecraft:deepslate" -> "stone";
            case "minecraft:dirt", "minecraft:grass_block" -> "earth";
            case "minecraft:sand" -> "sand";
            case "minecraft:chest" -> null;
            default -> null;
        };
    }

    static String blockFor(String material) {
        return switch (material) {
            case "earth" -> "minecraft:dirt";
            case "sand" -> "minecraft:sand";
            case "gravel" -> "minecraft:gravel";
            case "clay" -> "minecraft:clay";
            default -> "minecraft:" + material;
        };
    }

    long count(String blockKey) {
        return blocks.values().stream().filter(blockKey::equals).count();
    }

    List<MagicBody> alive() {
        return bodies.values().stream().filter(MagicBody::alive).toList();
    }

    // ------------------------------------------------------------------ WorldView (what the interpreter sees)

    @Override
    public Position casterPosition() {
        return new Position(feet.x(), feet.y(), feet.z());
    }

    @Override
    public Position casterFront() {
        return new Position(feet.x(), feet.y() + 1, feet.z() + 2);
    }

    @Override
    public Optional<TargetHandle> gazeTarget() {
        if (gazeBody != null) {
            MagicBody b = bodies.get(gazeBody);
            if (b == null || !b.alive()) return Optional.empty();
            return Optional.of(new TargetHandle(TargetHandle.Kind.MAGIC_OBJECT, b.id, b.material,
                    new Position(b.pos.x(), b.pos.y(), b.pos.z()), true, null, "magical " + b.material));
        }
        if (gazeCell == null) return Optional.empty();
        return Optional.ofNullable(handle(gazeCell[0], gazeCell[1], gazeCell[2]));
    }

    @Override
    public Optional<Position> gazePoint() {
        return gazePoint == null ? Optional.empty() : Optional.of(new Position(gazePoint.x(), gazePoint.y(), gazePoint.z()));
    }

    @Override
    public List<TargetHandle> findMaterial(String material, Position center, double radius, int max) {
        List<TargetHandle> out = new ArrayList<>();
        for (String k : blocks.keySet()) {
            String[] p = k.split(",");
            TargetHandle h = handle(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            if (h != null && material.equals(h.material()) && h.position().distanceTo(center) <= radius) out.add(h);
        }
        out.sort(Comparator.comparingDouble(h -> h.position().distanceTo(center)));
        return out.size() > max ? out.subList(0, max) : out;
    }

    private TargetHandle handle(int x, int y, int z) {
        String key = x + "," + y + "," + z;
        String b = blocks.get(key);
        if (b == null) return null;
        Position p = new Position(x + 0.5, y + 0.5, z + 0.5);
        if (b.equals("minecraft:chest"))
            return TargetHandle.unmanipulable(TargetHandle.Kind.BLOCK, key, p, "chest", "blocks with stored contents are excluded");
        return TargetHandle.block(key, material(b), p, b.substring(b.indexOf(':') + 1));
    }

    // ------------------------------------------------------------------ MatterWorld (what the executor changes)

    @Override
    public boolean solid(int x, int y, int z) {
        return blocks.containsKey(x + "," + y + "," + z);
    }

    @Override
    public boolean liquid(int x, int y, int z) {
        return water.contains(x + "," + y + "," + z);
    }

    @Override
    public Outcome<MagicBody> detach(TargetHandle block, String casterId) {
        String b = blocks.get(block.id());
        if (b == null) return Outcome.fail("That block is gone.");
        if (material(b) == null) return Outcome.fail("That can't be moved.");
        String[] p = block.id().split(",");
        int[] cell = {Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
        MagicBody body = new MagicBody(UUID.randomUUID().toString(), MagicBody.Origin.EXISTING, material(b), b,
                b.substring(b.indexOf(':') + 1), cell, casterId, MagicBody.centerOf(cell));
        blocks.remove(block.id());          // transactional in this fake: both happen together
        bodies.put(body.id, body);
        return Outcome.ok(body);
    }

    @Override
    public Outcome<MagicBody> create(String material, Vec center, String casterId) {
        MagicBody body = new MagicBody(UUID.randomUUID().toString(), MagicBody.Origin.CREATED, material, blockFor(material),
                material, null, casterId, center);
        bodies.put(body.id, body);
        return Outcome.ok(body);
    }

    @Override
    public Optional<MagicBody> body(String id) {
        return Optional.ofNullable(bodies.get(id));
    }

    @Override
    public String placementProblem(int[] cell, MagicBody body, String casterId) {
        String k = cell[0] + "," + cell[1] + "," + cell[2];
        if (blocks.containsKey(k)) return "the space is already filled";
        if (protectedCells.contains(k)) return "that ground is protected";
        if (occupied.contains(k)) return "something is in the way";
        return null;
    }

    @Override
    public boolean placeBlock(MagicBody body, int[] cell) {
        if (failNextPlacement) {
            failNextPlacement = false;
            return false;
        }
        blocks.put(cell[0] + "," + cell[1] + "," + cell[2], body.blockKey);
        water.remove(cell[0] + "," + cell[1] + "," + cell[2]);
        placements.merge(body.id, 1, Integer::sum);
        return true;
    }

    @Override
    public void dropAsItem(MagicBody body) {
        drops.add(body.blockKey);
    }

    @Override
    public void discard(MagicBody body) {
        bodies.remove(body.id);
    }

    @Override
    public void effect(MagicBody body, Effect effect, double intensity) {
        effects.add(effect.name());
    }
}
