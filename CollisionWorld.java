package dev.magicmod.magic.core.physics;

/**
 * Minimal world queries the physics needs. Implementations must be cheap and must NOT load chunks:
 * an unloaded position should report {@code solid = true} so bodies never fall into unloaded terrain.
 */
public interface CollisionWorld {
    /** Has a collision shape that blocks a magical object. */
    boolean solid(int x, int y, int z);

    /** Stops a descending object when lowering "until it rests" (solid ground or a liquid surface). */
    default boolean supportsLowering(int x, int y, int z) {
        return solid(x, y, z) || liquid(x, y, z);
    }

    default boolean liquid(int x, int y, int z) {
        return false;
    }
}
