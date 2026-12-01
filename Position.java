package dev.magicmod.magic.core.resolve;

import java.util.Collection;
import java.util.Locale;

/** A world position, independent of Minecraft classes so the core engine stays testable. */
public record Position(double x, double y, double z) {
    public double distanceTo(Position o) {
        double dx = x - o.x, dy = y - o.y, dz = z - o.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public Position offset(double dx, double dy, double dz) {
        return new Position(x + dx, y + dy, z + dz);
    }

    public static Position centroid(Collection<Position> ps) {
        double x = 0, y = 0, z = 0;
        for (Position p : ps) {
            x += p.x;
            y += p.y;
            z += p.z;
        }
        int n = Math.max(1, ps.size());
        return new Position(x / n, y / n, z / n);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "(%.1f, %.1f, %.1f)", x, y, z);
    }
}
