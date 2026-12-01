package dev.magicmod.magic.core.language;

/** Grammatical role a vocabulary entry can play. Pure data — no Minecraft dependency. */
public enum WordClass {
    OPERATION,
    MATERIAL,
    PLACE,
    QUANTITY,
    NUMBER,
    GEOMETRY,
    REFERENCE,
    SELF,
    SPATIAL,
    DIRECTION,
    MANNER,
    CONNECTIVE,
    UNSUPPORTED,
    PREPOSITION,
    IN_PLACE,
    TOGETHER,
    ADDITIVE,
    STEADY,
    UNIT,
    SUPERLATIVE,
    LET,
    FILLER,
    BOUNDARY,   // sentence punctuation / comma
    UNKNOWN;

    static WordClass fromVocabKey(String key) {
        return switch (key) {
            case "op" -> OPERATION;
            case "material" -> MATERIAL;
            case "place" -> PLACE;
            case "quantity" -> QUANTITY;
            case "geometry" -> GEOMETRY;
            case "ref" -> REFERENCE;
            case "self" -> SELF;
            case "spatial" -> SPATIAL;
            case "direction" -> DIRECTION;
            case "manner" -> MANNER;
            case "connective" -> CONNECTIVE;
            case "unsupported" -> UNSUPPORTED;
            case "prep" -> PREPOSITION;
            case "inplace" -> IN_PLACE;
            case "together" -> TOGETHER;
            case "additive" -> ADDITIVE;
            case "steady" -> STEADY;
            case "unit" -> UNIT;
            case "superlative" -> SUPERLATIVE;
            case "let" -> LET;
            case "filler" -> FILLER;
            default -> throw new IllegalArgumentException("Unknown vocabulary class '" + key + "'");
        };
    }
}
