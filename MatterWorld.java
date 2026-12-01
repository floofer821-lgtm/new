package dev.magicmod.magic.core.execution;

import dev.magicmod.magic.core.physics.CollisionWorld;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.physics.Vec;
import dev.magicmod.magic.core.resolve.TargetHandle;

import java.util.Optional;

/**
 * Everything the execution engine may do to the world. Implemented over a live Minecraft level in
 * {@code dev.magicmod.magic.mc}, and by an in-memory fake in tests — so scheduling, duplication-safety and
 * binding rules are verified without a game.
 *
 * Implementations must make {@link #detach} and {@link #placeBlock} transactional: on any failure the world
 * is left exactly as it was.
 */
public interface MatterWorld extends CollisionWorld {

    /** Removes an ordinary block and creates a magical body in exactly its place. Never both, never neither. */
    Outcome<MagicBody> detach(TargetHandle block, String casterId);

    /** Manifests temporary matter (spec §12). It can never become a resource unless bound. */
    Outcome<MagicBody> create(String material, Vec center, String casterId);

    Optional<MagicBody> body(String id);

    /** @return null if the body may become a block at this cell, otherwise a short player-facing reason */
    String placementProblem(int[] cell, MagicBody body, String casterId);

    /** Writes the body's block into the world at the cell. Returns false (and changes nothing) on failure. */
    boolean placeBlock(MagicBody body, int[] cell);

    /** Safe recovery for EXISTING matter that cannot be placed: becomes an ordinary dropped item. */
    void dropAsItem(MagicBody body);

    /** Removes the body's representation (entity). Called after it has become a block, an item, or dust. */
    void discard(MagicBody body);

    /** Particles and sounds. Purely cosmetic; never affects simulation. */
    void effect(MagicBody body, Effect effect, double intensity);

    enum Effect { DETACH, FORM, MOVE, BIND, SETTLE, DISSIPATE, RELEASE, IMPACT, DROP, BIND_FAILED }

    record Outcome<T>(T value, String error) {
        public static <T> Outcome<T> ok(T v) {
            return new Outcome<>(v, null);
        }

        public static <T> Outcome<T> fail(String e) {
            return new Outcome<>(null, e);
        }

        public boolean ok() {
            return error == null;
        }
    }
}
