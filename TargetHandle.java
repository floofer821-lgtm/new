package dev.magicmod.magic.core.resolve;

/**
 * Reference to something magic can act on. The id is stable for the lifetime of the thing
 * (block position key, entity UUID, or magical-object UUID) and is what working memory stores.
 *
 * @param material  canonical material id ("stone", "earth"...) or null for creatures / unknown
 * @param manipulable false for containers, block entities, protected blocks, etc.
 * @param reason    why it is not manipulable (shown to the player)
 */
public record TargetHandle(Kind kind, String id, String material, Position position, boolean manipulable, String reason,
                           String displayName) {
    public enum Kind { BLOCK, ENTITY, MAGIC_OBJECT, PENDING_CREATION }

    public static TargetHandle block(String id, String material, Position pos, String displayName) {
        return new TargetHandle(Kind.BLOCK, id, material, pos, true, null, displayName);
    }

    public static TargetHandle unmanipulable(Kind kind, String id, Position pos, String displayName, String reason) {
        return new TargetHandle(kind, id, null, pos, false, reason, displayName);
    }

    @Override
    public String toString() {
        return displayName + "#" + id;
    }
}
