package dev.magicmod.magic.core.language;

/**
 * Configurable defaults applied when an instruction leaves something unsaid (spec 5.5).
 * Every default that is applied is recorded on the instruction so players can see it in the debug overlay.
 */
public record LanguageDefaults(
        double raiseHeightBlocks,     // "Rise." / "Raise this stone."
        double lowerDefaultBlocks,    // "Lower it." with no destination — negative means "until resting"
        int massNounSelectionCount,   // "Raise the earth." — how many blocks a mass noun selects
        int severalCount,             // "several stones"
        int createDefaultCount,       // "Create stone."
        int shapeDefaultCount,        // "Create a wall of stone." — blocks used when only a shape is named
        double approachDistance,      // "Come to me." / "Follow me." — how close objects stay
        double moveDefaultBlocks,     // "Move it forward." with no distance
        double pushDefaultBlocks,     // "Push it away." with no distance
        double rotationDegreesPerSecond // "Spin." at neutral speed
) {
    public static LanguageDefaults standard() {
        return new LanguageDefaults(1.0, -1.0, 3, 3, 1, 6, 2.0, 3.0, 4.0, 90.0);
    }
}
