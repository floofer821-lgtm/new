package dev.magicmod.magic.mc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/**
 * Block ↔ magical material mapping. Data-driven through block tags so modpacks can extend it:
 * {@code #magic:material/stone}, {@code /earth}, {@code /sand}, {@code /gravel}, {@code /clay},
 * and {@code #magic:immovable} for blocks that must never be detached.
 */
public final class MagicMaterials {
    private static final Map<String, TagKey<Block>> TAGS = Map.of(
            "stone", tag("material/stone"),
            "earth", tag("material/earth"),
            "sand", tag("material/sand"),
            "gravel", tag("material/gravel"),
            "clay", tag("material/clay"));
    private static final TagKey<Block> IMMOVABLE = tag("immovable");

    private MagicMaterials() {}

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MagicMod.MOD_ID, path));
    }

    /** Canonical material of a block state, or null if magic does not recognise it. */
    public static String materialOf(BlockState state) {
        for (Map.Entry<String, TagKey<Block>> e : TAGS.entrySet()) if (state.is(e.getValue())) return e.getKey();
        String path = path(state);
        if (path.equals("water")) return "water";
        if (path.equals("lava")) return "fire";
        if (path.endsWith("_log") || path.endsWith("_wood")) return "wood";
        if (path.equals("ice") || path.equals("packed_ice") || path.equals("blue_ice")) return "ice";
        return null;
    }

    /**
     * Whether the block may be detached into a magical object: an ordinary full block, without stored contents,
     * breakable, and not explicitly protected by tag (spec Update 1 §6).
     * @return null if movable, otherwise a short reason
     */
    public static String whyImmovable(Level level, BlockPos pos, BlockState state) {
        if (state.isAir()) return "there is nothing there";
        if (state.hasBlockEntity()) return "blocks with stored contents are excluded until safe handling exists";
        if (state.is(IMMOVABLE)) return "it is bound too deeply to move";
        if (state.getDestroySpeed(level, pos) < 0) return "it is unbreakable";
        if (!state.isCollisionShapeFullBlock(level, pos)) return "only whole blocks can be lifted for now";
        if (materialOf(state) == null) return "magic does not recognise this material yet";
        return null;
    }

    /** Block placed when created matter of this material is bound. */
    public static BlockState createdState(String material) {
        return switch (material) {
            case "earth" -> Blocks.DIRT.defaultBlockState();
            case "sand" -> Blocks.SAND.defaultBlockState();
            case "gravel" -> Blocks.GRAVEL.defaultBlockState();
            case "clay" -> Blocks.CLAY.defaultBlockState();
            default -> Blocks.STONE.defaultBlockState();
        };
    }

    public static String key(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    public static String path(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }
}
