package dev.magicmod.magic.core.language;

import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Magical semantics of each fundamental operation. Vocabulary decides which words name an operation;
 * this registry decides what the operation <em>is</em>: what it needs, what it produces, which motion
 * "channels" it occupies (used to detect conflicts), and whether the current engine can execute it.
 *
 * Adding an operation here makes it available to every material/affinity that permits it.
 */
public final class OperationRegistry {

    /** Independent aspects of an object an operation controls. Two simultaneous ops on one channel conflict. */
    public enum Channel { EXISTENCE, TRANSLATION, ROTATION, FORM, STATE, CONTROL, STRUCTURE }

    public enum Category { CREATION, MOVEMENT, SHAPING, SEPARATION, CONNECTION, TRANSFORMATION, GROWTH, CONTROL, ENERGY, DESTRUCTION }

    public record OperationDef(String id, Category category, Set<Channel> channels,
                               boolean needsTarget, boolean createsMatter, boolean selectsFromWorld,
                               boolean sustained, double baseCost) {
        public boolean conflictsWith(OperationDef other) {
            for (Channel c : channels) if (other.channels.contains(c)) return true;
            return false;
        }
    }

    private final Map<String, OperationDef> ops = new LinkedHashMap<>();

    public static OperationRegistry standard() {
        OperationRegistry r = new OperationRegistry();
        var T = EnumSet.of(Channel.TRANSLATION);
        var R = EnumSet.of(Channel.ROTATION);
        var F = EnumSet.of(Channel.FORM);
        var S = EnumSet.of(Channel.STATE);
        // id, category, channels, needsTarget, createsMatter, selectsFromWorld, sustained, baseCost
        r.add("create", Category.CREATION, EnumSet.of(Channel.EXISTENCE), false, true, false, true, 4.0);
        r.add("form", Category.CREATION, F, false, false, false, false, 2.0); // canonicalised away
        r.add("raise", Category.MOVEMENT, T, true, false, true, true, 1.0);
        r.add("lower", Category.MOVEMENT, T, true, false, true, true, 0.6);
        r.add("move", Category.MOVEMENT, T, true, false, true, true, 1.0);
        r.add("bring", Category.MOVEMENT, T, true, false, true, true, 1.0); // canonicalised away
        r.add("come", Category.MOVEMENT, T, true, false, false, true, 1.0); // canonicalised away
        r.add("push", Category.MOVEMENT, T, true, false, true, false, 1.2);
        r.add("pull", Category.MOVEMENT, T, true, false, true, true, 1.2);
        r.add("rotate", Category.MOVEMENT, R, true, false, true, true, 0.5);
        r.add("follow", Category.MOVEMENT, T, true, false, false, true, 0.8);
        r.add("shape", Category.SHAPING, F, true, false, false, false, 1.5);
        r.add("flatten", Category.SHAPING, F, true, false, true, false, 1.5);
        r.add("stretch", Category.SHAPING, F, true, false, true, false, 1.5);
        r.add("compress", Category.SHAPING, F, true, false, true, false, 2.0);
        r.add("expand", Category.SHAPING, F, true, false, true, false, 2.0);
        r.add("arrange", Category.SHAPING, EnumSet.of(Channel.TRANSLATION, Channel.FORM), true, false, false, true, 1.0);
        r.add("stack", Category.SHAPING, EnumSet.of(Channel.TRANSLATION, Channel.FORM), true, false, false, true, 1.0); // canonicalised away
        r.add("spread", Category.SHAPING, EnumSet.of(Channel.TRANSLATION, Channel.FORM), true, false, false, true, 1.0); // canonicalised away
        r.add("divide", Category.SEPARATION, EnumSet.of(Channel.STRUCTURE), true, false, true, false, 1.5);
        r.add("fracture", Category.SEPARATION, EnumSet.of(Channel.STRUCTURE), true, false, true, false, 1.5);
        r.add("break", Category.SEPARATION, EnumSet.of(Channel.STRUCTURE), true, false, true, false, 1.5);
        r.add("shatter", Category.SEPARATION, EnumSet.of(Channel.STRUCTURE), true, false, true, false, 2.0);
        r.add("disperse", Category.SEPARATION, EnumSet.of(Channel.STRUCTURE, Channel.TRANSLATION), true, false, true, false, 1.5);
        r.add("bind", Category.CONNECTION, EnumSet.of(Channel.STRUCTURE, Channel.CONTROL), true, false, false, false, 3.0);
        r.add("join", Category.CONNECTION, EnumSet.of(Channel.STRUCTURE), true, false, false, true, 1.5);
        r.add("heat", Category.TRANSFORMATION, S, true, false, true, true, 2.0);
        r.add("cool", Category.TRANSFORMATION, S, true, false, true, true, 2.0);
        r.add("freeze", Category.TRANSFORMATION, S, true, false, true, false, 2.5);
        r.add("melt", Category.TRANSFORMATION, S, true, false, true, false, 2.5);
        r.add("transform", Category.TRANSFORMATION, S, true, false, true, false, 5.0);
        r.add("grow", Category.GROWTH, F, true, false, true, true, 2.0);
        r.add("bloom", Category.GROWTH, F, true, false, true, false, 1.0);
        r.add("regenerate", Category.GROWTH, S, true, false, true, true, 3.0);
        r.add("hold", Category.CONTROL, T, true, false, true, true, 0.4);
        r.add("still", Category.CONTROL, EnumSet.of(Channel.TRANSLATION, Channel.ROTATION), true, false, false, true, 0.3);
        r.add("contain", Category.CONTROL, EnumSet.of(Channel.CONTROL), true, false, false, true, 1.5);
        r.add("redirect", Category.CONTROL, T, true, false, false, false, 1.5);
        r.add("resume", Category.CONTROL, EnumSet.noneOf(Channel.class), true, false, false, false, 0.0);
        r.add("draw", Category.ENERGY, EnumSet.noneOf(Channel.class), false, false, false, true, 0.0);
        r.add("transfer", Category.ENERGY, EnumSet.noneOf(Channel.class), true, false, false, false, 0.5);
        r.add("release", Category.CONTROL, EnumSet.of(Channel.CONTROL), true, false, false, false, 0.0);
        r.add("destroy", Category.DESTRUCTION, EnumSet.of(Channel.EXISTENCE), true, false, true, false, 3.0);
        r.add("dissolve", Category.DESTRUCTION, EnumSet.of(Channel.EXISTENCE), true, false, true, false, 2.5);
        r.add("extinguish", Category.DESTRUCTION, EnumSet.of(Channel.EXISTENCE), true, false, true, false, 1.0);
        r.add("dispel", Category.DESTRUCTION, EnumSet.of(Channel.EXISTENCE, Channel.CONTROL), true, false, false, false, 0.5);
        return r;
    }

    public void add(String id, Category cat, Set<Channel> channels, boolean needsTarget, boolean createsMatter,
                    boolean selectsFromWorld, boolean sustained, double baseCost) {
        ops.put(id, new OperationDef(id, cat, Set.copyOf(channels), needsTarget, createsMatter, selectsFromWorld, sustained, baseCost));
    }

    public Optional<OperationDef> get(String id) {
        return Optional.ofNullable(ops.get(id));
    }

    public OperationDef require(String id) {
        OperationDef d = ops.get(id);
        if (d == null) throw new IllegalStateException("Operation '" + id + "' is in the vocabulary but not in OperationRegistry");
        return d;
    }

    public Collection<OperationDef> all() {
        return ops.values();
    }
}
