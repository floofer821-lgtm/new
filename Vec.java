package dev.magicmod.magic.core.physics;

import java.util.Locale;

/** Small immutable 3-vector for the physics core (blocks / ticks). */
public record Vec(double x, double y, double z) {
    public static final Vec ZERO = new Vec(0, 0, 0);
    public static final Vec UP = new Vec(0, 1, 0);

    public Vec add(Vec o) {
        return new Vec(x + o.x, y + o.y, z + o.z);
    }

    public Vec add(double dx, double dy, double dz) {
        return new Vec(x + dx, y + dy, z + dz);
    }

    public Vec sub(Vec o) {
        return new Vec(x - o.x, y - o.y, z - o.z);
    }

    public Vec scale(double s) {
        return new Vec(x * s, y * s, z * s);
    }

    public double dot(Vec o) {
        return x * o.x + y * o.y + z * o.z;
    }

    public double length() {
        return Math.sqrt(x * x + y * y + z * z);
    }

    public double horizontalLength() {
        return Math.sqrt(x * x + z * z);
    }

    public double distanceTo(Vec o) {
        return sub(o).length();
    }

    public Vec normalize() {
        double l = length();
        return l < 1e-9 ? ZERO : scale(1 / l);
    }

    public Vec horizontal() {
        return new Vec(x, 0, z);
    }

    /** Scales the vector down so its length is at most {@code max}. */
    public Vec clampLength(double max) {
        double l = length();
        return l > max && l > 1e-9 ? scale(max / l) : this;
    }

    public Vec withY(double ny) {
        return new Vec(x, ny, z);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", x, y, z);
    }
}
