package dev.magicmod.magic.core.language;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

/**
 * Structured instruction tree (stage 6). Every spoken sentence becomes a {@link Program} of
 * {@link Step}s, each holding one {@link Instruction}. Nothing here is a "spell": an instruction is a
 * fundamental operation plus the components (target, quantity, shape, destination, manner...) it applies to.
 */
public final class Ast {
    private Ast() {}

    /** How a step relates to the previous one. */
    public enum Relation {
        FIRST,
        /** "and": combine where compatible, otherwise ordered by dependency. */
        AND,
        /** "then" / sentence boundary: strictly after the previous step completes. */
        THEN,
        /** "while": explicitly simultaneous with the previous step. */
        WHILE
    }

    public enum QuantityKind { UNSPECIFIED, EXACT, SEVERAL, ALL, HALF, DOUBLE }

    public record Quantity(QuantityKind kind, int count) {
        public static final Quantity UNSPECIFIED = new Quantity(QuantityKind.UNSPECIFIED, -1);

        public static Quantity exact(int n) {
            return new Quantity(QuantityKind.EXACT, n);
        }

        @Override
        public String toString() {
            return switch (kind) {
                case EXACT -> Integer.toString(count);
                case UNSPECIFIED -> "-";
                default -> kind.name().toLowerCase(Locale.ROOT);
            };
        }
    }

    public enum RefKind { NONE, THIS, THAT, IT, THEM, EVERYTHING, SELF, HERE, THERE, PLACE }

    /** A noun phrase naming what an operation acts on (or, for creation, what is made). */
    /**
     * @param superlative       "closest", "farthest", "largest", "smallest" or null
     * @param quantityDefaulted true when the count came from a default rather than the speaker
     *                          ("the stones" vs "three stones") — lets the resolver prefer already-controlled objects
     */
    public record TargetPhrase(RefKind ref, Quantity quantity, String material, boolean plural, boolean mass,
                               boolean additive, String place, String superlative, boolean quantityDefaulted) {
        public static TargetPhrase of(RefKind ref) {
            return new TargetPhrase(ref, Quantity.UNSPECIFIED, null, false, false, false, null, null, false);
        }

        public TargetPhrase withQuantity(Quantity q) {
            return new TargetPhrase(ref, q, material, plural, mass, additive, place, superlative, quantityDefaulted);
        }

        public TargetPhrase withDefaultQuantity(Quantity q) {
            return new TargetPhrase(ref, q, material, plural, mass, additive, place, superlative, true);
        }

        public TargetPhrase withAdditive() {
            return new TargetPhrase(ref, quantity, material, plural, mass, true, place, superlative, quantityDefaulted);
        }

        public TargetPhrase withMaterial(String m, boolean pl, boolean ms) {
            return new TargetPhrase(ref, quantity, m, pl, ms, additive, place, superlative, quantityDefaulted);
        }

        public boolean hasMaterial() {
            return material != null;
        }

        @Override
        public String toString() {
            StringJoiner j = new StringJoiner(" ");
            if (ref != RefKind.NONE) j.add(ref.name().toLowerCase(Locale.ROOT));
            if (quantity.kind() != QuantityKind.UNSPECIFIED) j.add("qty=" + quantity);
            if (material != null) j.add("material=" + material + (plural ? "(pl)" : ""));
            if (place != null) j.add("place=" + place);
            if (superlative != null) j.add("pick=" + superlative);
            if (additive) j.add("+additive");
            return j.toString();
        }
    }

    public enum SpatialRelation {
        ABOVE, BELOW, AROUND, BETWEEN, WITHIN, BESIDE, BEHIND, FRONT, TOWARD, AWAYFROM, ACROSS, ONTO, TO, NEAR,
        /** "where I look" — continuously follows gaze. */
        GAZE,
        /** "here" — the caster's position, captured once. */
        HERE,
        /** "there" — the gazed-at position, captured once. */
        THERE;

        static SpatialRelation of(String canonical) {
            return valueOf(canonical.toUpperCase(Locale.ROOT));
        }
    }

    /** A spatial phrase: relation + optional anchor ("above me", "across the creek", "there"). */
    public record SpatialPhrase(SpatialRelation relation, TargetPhrase anchor) {
        @Override
        public String toString() {
            return relation.name().toLowerCase(Locale.ROOT) + (anchor == null ? "" : "(" + anchor + ")");
        }
    }

    public enum Direction { UP, DOWN, CLOSER, AWAY, FORWARD, LEFT, RIGHT }

    /** Multiplicative movement/intensity modifiers. 1.0 = neutral. */
    /** @param relative true for comparatives ("faster") that scale an existing motion instead of setting one */
    public record Manner(double speed, double force, double precision, List<String> words, boolean relative) {
        public static final Manner NEUTRAL = new Manner(1, 1, 1, List.of(), false);

        public Manner combine(LexEntry e) {
            List<String> w = new ArrayList<>(words);
            w.add(e.canonical());
            return new Manner(speed * e.attrDouble("speed", 1), force * e.attrDouble("force", 1),
                    precision * e.attrDouble("precision", 1), List.copyOf(w), relative || "true".equals(e.attr("relative", "false")));
        }

        public boolean isNeutral() {
            return words.isEmpty();
        }

        @Override
        public String toString() {
            return words.isEmpty() ? "neutral"
                    : String.join("+", words) + String.format(Locale.ROOT, "(speed×%.2f force×%.2f precision×%.2f)", speed, force, precision);
        }
    }

    /** "until I release it" — terminates a sustained instruction when a described event happens. */
    public record Condition(String kind, Instruction event) {
        @Override
        public String toString() {
            return kind + "[" + event.operation + (event.target == null ? "" : " " + event.target) + "]";
        }
    }

    /** One fundamental magical instruction. Mutable while parsing; treated as read-only afterwards. */
    public static final class Instruction {
        public String operation;          // canonical operation id (see OperationRegistry)
        public String spokenVerb;         // as recognised, for feedback
        public TargetPhrase target;       // null = implicit (active target / previous output)
        public SpatialPhrase selection;   // region used to pick existing material in the world
        public SpatialPhrase destination; // where the result goes
        public Direction direction;
        public Double distance;           // blocks, e.g. "three blocks higher"
        public String shape;              // geometry id
        public String transformInto;      // material for "transform into"
        public String ofOperation;        // "stop rotating" → still + ofOperation=rotate
        public String spacing;            // "together" / "apart" (group spacing)
        public Manner manner = Manner.NEUTRAL;
        public boolean together;
        public boolean inPlace;
        public boolean steady;
        public Condition until;
        public final List<String> notes = new ArrayList<>();
        public final List<String> defaultsApplied = new ArrayList<>();

        /** Order-independent signature used to compare instructions (e.g. synonym equivalence tests). */
        public String signature() {
            return "op=" + operation
                    + " target=" + (target == null ? "implicit" : target.toString())
                    + " sel=" + selection + " dest=" + destination + " dir=" + direction + " dist=" + distance
                    + " shape=" + shape + " of=" + ofOperation + " spacing=" + spacing + " manner=" + manner.words() + " together=" + together
                    + " inPlace=" + inPlace + " steady=" + steady + " until=" + until;
        }

        public String describe() {
            StringJoiner j = new StringJoiner(", ");
            j.add(operation.toUpperCase(Locale.ROOT) + (spokenVerb != null && !spokenVerb.equals(operation) ? " (\"" + spokenVerb + "\")" : ""));
            j.add("target: " + (target == null ? "implicit" : target));
            if (selection != null) j.add("select from: " + selection);
            if (destination != null) j.add("destination: " + destination);
            if (direction != null) j.add("direction: " + direction.name().toLowerCase(Locale.ROOT));
            if (distance != null) j.add(String.format(Locale.ROOT, "distance: %.1f blocks", distance));
            if (shape != null) j.add("shape: " + shape);
            if (transformInto != null) j.add("into: " + transformInto);
            if (ofOperation != null) j.add("of: " + ofOperation);
            if (spacing != null) j.add("spacing: " + spacing);
            if (!manner.isNeutral()) j.add("manner: " + manner);
            if (together) j.add("together");
            if (inPlace) j.add("in place");
            if (steady) j.add("steady");
            if (until != null) j.add("until: " + until);
            if (!defaultsApplied.isEmpty()) j.add("defaults: " + defaultsApplied);
            return j.toString();
        }
    }

    public record Step(int index, Relation relation, Instruction instruction) {}

    public record Program(List<Step> steps) {
        public String describe() {
            StringBuilder sb = new StringBuilder();
            for (Step s : steps) {
                sb.append(s.index() + 1).append(". ");
                if (s.relation() != Relation.FIRST) sb.append('<').append(s.relation().name().toLowerCase(Locale.ROOT)).append("> ");
                sb.append(s.instruction().describe()).append('\n');
            }
            return sb.toString();
        }
    }
}
