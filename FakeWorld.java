package dev.magicmod.magic;

import dev.magicmod.magic.core.resolve.Position;
import dev.magicmod.magic.core.resolve.TargetHandle;
import dev.magicmod.magic.core.resolve.WorldView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Minimal in-memory world for language-engine tests. No Minecraft classes involved. */
final class FakeWorld implements WorldView {
    final Map<String, TargetHandle> blocks = new LinkedHashMap<>();
    Position caster = new Position(0.5, 64, 0.5);
    TargetHandle gaze;
    Position gazePoint;

    FakeWorld block(int x, int y, int z, String material) {
        String id = x + "," + y + "," + z;
        blocks.put(id, TargetHandle.block(id, material, new Position(x + 0.5, y + 0.5, z + 0.5), material));
        return this;
    }

    FakeWorld chest(int x, int y, int z) {
        String id = x + "," + y + "," + z;
        blocks.put(id, TargetHandle.unmanipulable(TargetHandle.Kind.BLOCK, id, new Position(x + 0.5, y + 0.5, z + 0.5),
                "chest", "containers are excluded until safe handling exists"));
        return this;
    }

    FakeWorld lookAt(int x, int y, int z) {
        gaze = blocks.get(x + "," + y + "," + z);
        gazePoint = new Position(x + 0.5, y + 1.0, z + 0.5);
        return this;
    }

    FakeWorld lookAtPoint(double x, double y, double z) {
        gaze = null;
        gazePoint = new Position(x, y, z);
        return this;
    }

    @Override
    public Position casterPosition() {
        return caster;
    }

    @Override
    public Position casterFront() {
        return caster.offset(0, 1, 2);
    }

    @Override
    public Optional<TargetHandle> gazeTarget() {
        return Optional.ofNullable(gaze);
    }

    @Override
    public Optional<Position> gazePoint() {
        return Optional.ofNullable(gazePoint);
    }

    @Override
    public List<TargetHandle> findMaterial(String material, Position center, double radius, int max) {
        List<TargetHandle> out = new ArrayList<>();
        for (TargetHandle h : blocks.values())
            if (material.equals(h.material()) && h.manipulable() && h.position().distanceTo(center) <= radius) out.add(h);
        out.sort(Comparator.comparingDouble(h -> h.position().distanceTo(center)));
        return out.size() > max ? out.subList(0, max) : out;
    }
}
