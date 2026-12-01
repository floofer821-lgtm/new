package dev.magicmod.magic.core.language;

import dev.magicmod.magic.core.language.Ast.Direction;
import dev.magicmod.magic.core.language.Ast.Instruction;
import dev.magicmod.magic.core.language.Ast.Quantity;
import dev.magicmod.magic.core.language.Ast.QuantityKind;
import dev.magicmod.magic.core.language.Ast.RefKind;
import dev.magicmod.magic.core.language.Ast.SpatialPhrase;
import dev.magicmod.magic.core.language.Ast.SpatialRelation;
import dev.magicmod.magic.core.language.Ast.TargetPhrase;

import java.util.Locale;
import java.util.Set;

/**
 * Reduces equivalent structures to one canonical instruction and applies documented defaults.
 *
 * These are rules about <em>structure</em>, never about whole sentences: e.g. "MOVE + direction UP" is RAISE,
 * whichever words expressed it ("bring it upward", "move this rock up", "send it skyward"...).
 */
final class Canonicalizer {
    private static final TargetPhrase SELF = TargetPhrase.of(RefKind.SELF);

    private final OperationRegistry ops;
    private final LanguageDefaults d;

    Canonicalizer(OperationRegistry ops, LanguageDefaults defaults) {
        this.ops = ops;
        this.d = defaults;
    }

    void canonicalize(Instruction ins) {
        structuralRules(ins);
        // "raise it upward" — direction implied by the operation itself
        if (ins.operation.equals("raise") && ins.direction == Direction.UP) ins.direction = null;
        if (ins.operation.equals("lower") && ins.direction == Direction.DOWN) ins.direction = null;
        if (ins.operation.equals("raise") && ins.direction == Direction.DOWN)
            throw new Parser.ParseError("\"Raise … down\" contradicts itself — did you mean lower?");
        validateShape(ins);
        applyDefaults(ins);
        if (ins.until != null) canonicalize(ins.until.event());
    }

    private void structuralRules(Instruction ins) {
        // group spacing: "bring them together", "spread them apart" — a compact or loose cluster where they are
        if (ins.spacing != null && Set.of("bring", "move", "pull", "push", "spread", "arrange", "hold", "draw").contains(ins.operation)
                && ins.direction == null) {
            ins.operation = "arrange";
            if (ins.shape == null) ins.shape = "cluster";
            ins.together = false;
        }
        // "follow me" / "come to me": the caster is the destination, the controlled object is the target
        if ((ins.operation.equals("follow") || ins.operation.equals("come"))
                && ins.target != null && ins.target.ref() == RefKind.SELF) {
            ins.destination = new SpatialPhrase(SpatialRelation.NEAR, SELF);
            ins.target = null;
        }
        switch (ins.operation) {
            case "bring", "move" -> {
                boolean bring = ins.operation.equals("bring");
                if (ins.destination == null && ins.direction != null) {
                    ins.operation = switch (ins.direction) {
                        case UP -> "raise";
                        case DOWN -> "lower";
                        case CLOSER -> "pull";
                        case AWAY -> "push";
                        default -> "move";
                    };
                    if (ins.direction == Direction.UP || ins.direction == Direction.DOWN
                            || ins.direction == Direction.CLOSER || ins.direction == Direction.AWAY) ins.direction = null;
                } else {
                    ins.operation = "move";
                    if (bring && ins.destination == null) {
                        ins.destination = new SpatialPhrase(SpatialRelation.NEAR, SELF);
                    }
                }
                if (ins.operation.equals("move") && ins.destination == null && ins.direction == null && ins.distance == null)
                    throw new Parser.ParseError("Move it where? Add a destination (\"there\", \"above me\", \"where I look\") or a direction.");
            }
            case "come" -> {
                ins.operation = "move";
                if (ins.destination == null) ins.destination = new SpatialPhrase(SpatialRelation.NEAR, SELF);
            }
            case "follow" -> {
                if (ins.destination == null) ins.destination = new SpatialPhrase(SpatialRelation.NEAR, SELF);
            }
            case "stack" -> {
                ins.operation = "arrange";
                if (ins.shape == null) {
                    ins.shape = "pillar";
                    ins.defaultsApplied.add("stack → pillar arrangement");
                }
            }
            case "spread" -> {
                ins.operation = "arrange";
                if (ins.shape == null) {
                    ins.shape = "line";
                    ins.defaultsApplied.add("spread → line arrangement");
                }
            }
            case "form" -> {
                boolean namesMaterial = ins.target != null && ins.target.hasMaterial() && ins.target.ref() == RefKind.NONE;
                ins.operation = namesMaterial ? "create" : "arrange";
                if (ins.shape == null && !namesMaterial)
                    throw new Parser.ParseError("Form what shape? e.g. \"form a wall\" or \"form them into a line\".");
            }
            case "bind" -> {
                if (ins.together) {
                    ins.operation = "join"; // "bind them together" connects; "bind them in place" makes permanent
                    ins.together = false;
                }
            }
            case "hold" -> {
                // "hold it still" = stop motion; "hold them steady above me" = a positioned hold with minimal drift
                if (ins.steady && ins.destination == null) {
                    ins.operation = "still";
                    ins.steady = false;
                }
            }
            case "pull" -> {
                if (ins.direction == Direction.CLOSER) ins.direction = null;
            }
            case "push" -> {
                if (ins.direction == Direction.AWAY) ins.direction = null;
            }
            default -> { }
        }
        if (ins.operation.equals("create")) {
            if (ins.target == null || !ins.target.hasMaterial())
                throw new Parser.ParseError("Create what? Name a material, e.g. \"create stone\".");
            if (ins.target.ref() != RefKind.NONE && ins.target.ref() != RefKind.PLACE)
                throw new Parser.ParseError("\"Create\" makes new matter; to act on existing things use raise, move or shape.");
        }
        if (ins.operation.equals("transform") && ins.transformInto == null)
            throw new Parser.ParseError("Transform it into what? e.g. \"transform it into sand\".");
    }

    private void validateShape(Instruction ins) {
        if (ins.shape != null && !ins.operation.equals("create") && !ins.operation.equals("arrange")
                && !ins.operation.equals("shape") && !ins.operation.equals("join") && !ins.operation.equals("bind")) {
            ins.notes.add("Shape \"" + ins.shape + "\" applies to " + ins.operation + " as an arrangement target.");
        }
    }

    private void applyDefaults(Instruction ins) {
        TargetPhrase t = ins.target;
        switch (ins.operation) {
            case "raise" -> {
                if (ins.destination == null && ins.distance == null) {
                    ins.distance = d.raiseHeightBlocks();
                    ins.defaultsApplied.add(fmt("rise %.1f block", d.raiseHeightBlocks()));
                }
            }
            case "lower" -> {
                if (ins.destination == null && ins.distance == null) {
                    if (d.lowerDefaultBlocks() > 0) {
                        ins.distance = d.lowerDefaultBlocks();
                        ins.defaultsApplied.add(fmt("lower %.1f block", d.lowerDefaultBlocks()));
                    } else {
                        ins.defaultsApplied.add("lower until resting on a surface");
                    }
                }
            }
            case "rotate" -> {
                if (ins.manner.isNeutral()) ins.defaultsApplied.add(fmt("moderate rotation %.0f°/s", d.rotationDegreesPerSecond()));
            }
            case "push" -> {
                if (ins.destination == null && ins.distance == null) {
                    ins.distance = d.pushDefaultBlocks();
                    ins.defaultsApplied.add(fmt("push %.0f blocks", d.pushDefaultBlocks()));
                }
            }
            case "move", "follow", "pull" -> {
                if (ins.operation.equals("move") && ins.destination == null && ins.direction != null && ins.distance == null) {
                    ins.distance = d.moveDefaultBlocks();
                    ins.defaultsApplied.add(fmt("move %.0f blocks", d.moveDefaultBlocks()));
                }
                if (ins.destination != null && ins.destination.relation() == SpatialRelation.NEAR
                        && ins.destination.anchor() != null && ins.destination.anchor().ref() == RefKind.SELF)
                    ins.defaultsApplied.add(fmt("stay about %.1f blocks from caster", d.approachDistance()));
            }
            case "create" -> {
                if (t.quantity().kind() == QuantityKind.UNSPECIFIED) {
                    int n = ins.shape != null ? d.shapeDefaultCount() : t.plural() ? d.severalCount() : d.createDefaultCount();
                    ins.target = t.withDefaultQuantity(Quantity.exact(n));
                    ins.defaultsApplied.add("create " + n + " block-equivalent" + (n == 1 ? "" : "s"));
                }
            }
            default -> { }
        }
        // selecting existing material without a count
        t = ins.target;
        OperationRegistry.OperationDef def = ops.require(ins.operation);
        if (t != null && def.selectsFromWorld() && t.hasMaterial() && t.ref() == RefKind.NONE && !ins.operation.equals("create")) {
            if (t.quantity().kind() == QuantityKind.UNSPECIFIED) {
                if (t.mass()) {
                    ins.target = t.withDefaultQuantity(Quantity.exact(d.massNounSelectionCount()));
                    ins.defaultsApplied.add("\"" + t.material() + "\" selects " + d.massNounSelectionCount() + " blocks");
                } else {
                    int n = t.plural() ? d.severalCount() : 1;
                    ins.target = t.withDefaultQuantity(Quantity.exact(n));
                    if (t.plural()) ins.defaultsApplied.add("plural selects " + n);
                }
            } else if (t.quantity().kind() == QuantityKind.SEVERAL) {
                ins.target = t.withQuantity(Quantity.exact(d.severalCount()));
                ins.defaultsApplied.add("several = " + d.severalCount());
            }
        }
    }

    private static String fmt(String f, Object... a) {
        return String.format(Locale.ROOT, f, a);
    }
}
