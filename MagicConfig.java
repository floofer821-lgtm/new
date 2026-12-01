package dev.magicmod.magic.mc;

import dev.magicmod.magic.core.execution.ExecutionSettings;
import dev.magicmod.magic.core.language.LanguageDefaults;
import dev.magicmod.magic.core.physics.MotionTuning;
import dev.magicmod.magic.core.resolve.Limits;
import dev.magicmod.magic.core.session.SessionConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/**
 * Common config (config/magic-common.toml). Every provisional number lives here so it can be tuned without code.
 * Values are read through the static helpers, which fall back to documented defaults if the config is not loaded yet.
 */
public final class MagicConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    // ---- session
    public static final ModConfigSpec.ConfigValue<String> AWAKENING_PHRASE = B
            .comment("Phrase that awakens magical listening. \"here my will\" is also accepted as a common mis-hearing.")
            .define("session.awakeningPhrase", "hear my will");
    public static final ModConfigSpec.DoubleValue MIN_CONFIDENCE = B
            .comment("Speech below this recognition confidence is rejected (never cast).")
            .defineInRange("session.minConfidence", 0.55, 0.0, 1.0);

    // ---- language defaults
    public static final ModConfigSpec.DoubleValue RAISE_HEIGHT = B.comment("\"Rise.\" with no destination lifts this many blocks.")
            .defineInRange("defaults.raiseHeightBlocks", 1.0, 0.1, 16.0);
    public static final ModConfigSpec.IntValue MASS_NOUN_COUNT = B.comment("\"Raise the earth.\" selects this many blocks.")
            .defineInRange("defaults.massNounSelectionCount", 3, 1, 16);
    public static final ModConfigSpec.IntValue SEVERAL = B.comment("How many \"several\" means.")
            .defineInRange("defaults.severalCount", 3, 2, 16);
    public static final ModConfigSpec.IntValue SHAPE_COUNT = B.comment("Blocks used when only a shape is named (\"create a wall of stone\").")
            .defineInRange("defaults.shapeDefaultCount", 6, 1, 32);
    public static final ModConfigSpec.DoubleValue MOVE_DEFAULT = B.comment("\"Move it forward.\" with no distance moves this many blocks.")
            .defineInRange("defaults.moveDefaultBlocks", 3.0, 0.5, 32.0);
    public static final ModConfigSpec.DoubleValue PUSH_DEFAULT = B.comment("\"Push it away.\" with no distance moves this many blocks.")
            .defineInRange("defaults.pushDefaultBlocks", 4.0, 0.5, 32.0);
    public static final ModConfigSpec.DoubleValue APPROACH = B.comment("How close pulled/following objects come to the caster (blocks).")
            .defineInRange("defaults.approachDistance", 2.0, 1.2, 8.0);

    // ---- limits (spec Update 1 §21 provisional testing values)
    public static final ModConfigSpec.IntValue MAX_TARGETS = B.comment("Maximum objects one instruction may affect.")
            .defineInRange("limits.maxTargetsPerInstruction", 16, 1, 256);
    public static final ModConfigSpec.IntValue MAX_CONTROLLED = B.comment("Maximum objects one player may control at once.")
            .defineInRange("limits.maxControlledObjects", 32, 1, 512);
    public static final ModConfigSpec.IntValue MAX_CREATE = B.comment("Maximum blocks one creation instruction may manifest.")
            .defineInRange("limits.maxCreatePerInstruction", 16, 1, 128);
    public static final ModConfigSpec.DoubleValue SELECTION_RADIUS = B.comment("Radius searched when selecting material (\"three stones\"). Bounded scan, once per instruction.")
            .defineInRange("limits.selectionRadius", 16.0, 1.0, 16.0);
    public static final ModConfigSpec.DoubleValue MAX_RANGE = B.comment("Maximum gaze-targeting distance in blocks.")
            .defineInRange("limits.maxRange", 48.0, 4.0, 128.0);
    public static final ModConfigSpec.DoubleValue MAX_MOVE = B.comment("Maximum movement distance from the caster in blocks.")
            .defineInRange("limits.maxMoveDistance", 64.0, 4.0, 256.0);
    public static final ModConfigSpec.DoubleValue CONTROL_DISTANCE = B.comment("Objects farther than this from their caster are set down.")
            .defineInRange("limits.maxControlDistance", 64.0, 8.0, 256.0);
    public static final ModConfigSpec.IntValue INSTRUCTION_INTERVAL = B.comment("Minimum ticks between instructions per player (operation frequency).")
            .defineInRange("limits.minTicksBetweenInstructions", 4, 0, 200);
    public static final ModConfigSpec.IntValue MAX_TASKS = B.comment("Maximum simultaneous scheduled operations per player.")
            .defineInRange("limits.maxActiveOperations", 32, 1, 256);
    public static final ModConfigSpec.IntValue CREATED_LIFETIME = B.comment("Unbound created matter crumbles after this many seconds, even while held (0 = never).")
            .defineInRange("limits.createdMatterLifetimeSeconds", 600, 0, 86400);

    // ---- physics
    public static final ModConfigSpec.DoubleValue STIFFNESS = B.comment("Spring strength pulling objects to their target. Higher = snappier.")
            .defineInRange("physics.stiffness", 0.045, 0.005, 0.5);
    public static final ModConfigSpec.DoubleValue MAX_SPEED = B.comment("Base maximum speed (blocks/tick) for stone at normal manner.")
            .defineInRange("physics.maxSpeed", 0.35, 0.05, 2.0);
    public static final ModConfigSpec.DoubleValue ABS_MAX_SPEED = B.comment("Absolute speed cap (blocks/tick), after 'quickly'/'violently'.")
            .defineInRange("physics.absoluteMaxSpeed", 1.2, 0.1, 4.0);
    public static final ModConfigSpec.DoubleValue MAX_ACCEL = B.comment("Base maximum acceleration (blocks/tick²).")
            .defineInRange("physics.maxAcceleration", 0.06, 0.005, 1.0);
    public static final ModConfigSpec.DoubleValue DRIFT = B.comment("Hover drift amplitude in blocks (0 = perfectly still).")
            .defineInRange("physics.hoverDrift", 0.035, 0.0, 0.3);
    public static final ModConfigSpec.DoubleValue SPIN = B.comment("Default rotation speed, degrees per tick (4.5 = 90°/s).")
            .defineInRange("physics.defaultSpinDegreesPerTick", 4.5, 0.5, 30.0);

    // ---- effects & damage
    public static final ModConfigSpec.BooleanValue PARTICLES = B.comment("Dust and debris particles.")
            .define("effects.particles", true);
    public static final ModConfigSpec.IntValue MAX_PARTICLES_PER_TICK = B.comment("Particle budget per dimension per tick.")
            .defineInRange("effects.maxParticlesPerTick", 120, 0, 2000);
    public static final ModConfigSpec.BooleanValue IMPACT_DAMAGE = B.comment("Fast-moving magical objects damage creatures they hit.")
            .define("damage.impactDamage", true);
    public static final ModConfigSpec.DoubleValue IMPACT_DAMAGE_SCALE = B.comment("Damage = mass × speed(blocks/tick) × this.")
            .defineInRange("damage.impactScale", 10.0, 0.0, 100.0);
    public static final ModConfigSpec.DoubleValue MAX_IMPACT_DAMAGE = B.comment("Maximum damage from one impact (hearts × 2).")
            .defineInRange("damage.maxImpactDamage", 8.0, 0.0, 100.0);

    public static final ModConfigSpec SPEC = B.build();

    private MagicConfig() {}

    private static <T> T get(ModConfigSpec.ConfigValue<T> v, T fallback) {
        try {
            return v.get();
        } catch (IllegalStateException notLoaded) {
            return fallback;
        }
    }

    static LanguageDefaults languageDefaults() {
        LanguageDefaults d = LanguageDefaults.standard();
        return new LanguageDefaults(get(RAISE_HEIGHT, d.raiseHeightBlocks()), d.lowerDefaultBlocks(), get(MASS_NOUN_COUNT, d.massNounSelectionCount()),
                get(SEVERAL, d.severalCount()), d.createDefaultCount(), get(SHAPE_COUNT, d.shapeDefaultCount()), get(APPROACH, d.approachDistance()),
                get(MOVE_DEFAULT, d.moveDefaultBlocks()), get(PUSH_DEFAULT, d.pushDefaultBlocks()), d.rotationDegreesPerSecond());
    }

    static Limits limits() {
        Limits l = Limits.standard();
        return new Limits(get(MAX_TARGETS, l.maxTargetsPerInstruction()), get(MAX_CONTROLLED, l.maxControlledObjects()),
                get(SELECTION_RADIUS, 16.0), get(MAX_RANGE, l.maxRange()), l.maxStepsPerUtterance());
    }

    private static volatile MotionTuning cachedTuning;
    private static volatile long cachedAt;

    /** Read by every magical object every tick, so cached and refreshed at most once per second (no per-tick rebuild). */
    static MotionTuning tuning() {
        long now = System.nanoTime();
        MotionTuning c = cachedTuning;
        if (c != null && now - cachedAt < 1_000_000_000L) return c;
        c = readTuning();
        cachedTuning = c;
        cachedAt = now;
        return c;
    }

    private static MotionTuning readTuning() {
        MotionTuning t = MotionTuning.standard();
        return new MotionTuning(get(STIFFNESS, t.stiffness()), t.dampingRatio(), get(MAX_SPEED, t.maxSpeed()), get(ABS_MAX_SPEED, t.absoluteMaxSpeed()),
                get(MAX_ACCEL, t.maxAccel()), t.gravity(), t.airDrag(), get(DRIFT, t.driftAmplitude()), t.rotationDriftDegrees(),
                t.arriveDistance(), t.bindTolerance(), get(SPIN, t.spinDegreesPerTick()), t.maxSpinDegreesPerTick(), t.maxTiltDegrees(),
                get(MAX_MOVE, t.maxMoveDistance()), t.detachTicks(), t.formTicks(), t.dissipateTicks(), t.impactSpeed(), t.separation());
    }

    static ExecutionSettings execution() {
        return new ExecutionSettings(tuning(), languageDefaults(), get(INSTRUCTION_INTERVAL, 4), get(MAX_TASKS, 32), get(MAX_CREATE, 16),
                get(CONTROL_DISTANCE, 64.0), 20L * get(CREATED_LIFETIME, 600));
    }

    static SessionConfig sessionConfig() {
        String phrase = get(AWAKENING_PHRASE, "hear my will").trim().toLowerCase(java.util.Locale.ROOT);
        return new SessionConfig(phrase.equals("hear my will") ? List.of(phrase, "here my will") : List.of(phrase),
                "silence", "forget", get(MIN_CONFIDENCE, 0.55));
    }
}
