package dev.magicmod.magic.core.language;

import dev.magicmod.magic.core.language.Ast.Condition;
import dev.magicmod.magic.core.language.Ast.Direction;
import dev.magicmod.magic.core.language.Ast.Instruction;
import dev.magicmod.magic.core.language.Ast.Quantity;
import dev.magicmod.magic.core.language.Ast.QuantityKind;
import dev.magicmod.magic.core.language.Ast.RefKind;
import dev.magicmod.magic.core.language.Ast.Relation;
import dev.magicmod.magic.core.language.Ast.SpatialPhrase;
import dev.magicmod.magic.core.language.Ast.SpatialRelation;
import dev.magicmod.magic.core.language.Ast.Step;
import dev.magicmod.magic.core.language.Ast.TargetPhrase;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Stages 2–6 (+ canonicalisation): text → normalised words → tokens → clauses → {@link Ast.Program}.
 *
 * Grammar (informal):
 * <pre>
 *   utterance   := clause ( link clause )*
 *   link        := "then" | "and" | "while" | "," | "."
 *   clause      := pre-mod* ( verb object? | "let" object verb ) post-mod* ( "until" clause )?
 *   object      := ( quantity | number )? ( "of" )? reference? material? place? "too"?
 *                | geometry                                    (only after create/form)
 *   post-mod    := manner | direction | number unit direction? | spatial anchor?
 *                | "into" (geometry | material) | "of" material | "in place" | "together" | "still" | "too"
 * </pre>
 * Words are never matched as whole sentences; every recognised word contributes a component.
 */
public final class Parser {
    /** Spatial relations that, directly after a material object, describe WHERE TO SELECT FROM rather than where to go. */
    /**
     * Operations whose spatial phrases always describe WHERE THINGS GO ("hold three stones around me" places them around
     * the caster). For other world-selecting operations ("raise three stones around me") the same phrase selects.
     */
    private static final Set<String> POSITIONAL_OPERATIONS = Set.of(
            "hold", "still", "move", "follow", "arrange", "push", "pull", "bring", "come", "spread", "stack", "lower");

    private static final Set<SpatialRelation> SELECTION_RELATIONS = EnumSet.of(
            SpatialRelation.AROUND, SpatialRelation.BELOW, SpatialRelation.BESIDE,
            SpatialRelation.BETWEEN, SpatialRelation.WITHIN, SpatialRelation.NEAR);

    private final Lexicon lexicon;
    private final Tokenizer tokenizer;
    private final OperationRegistry operations;
    private final Canonicalizer canonicalizer;

    public Parser(Lexicon lexicon, OperationRegistry operations, LanguageDefaults defaults) {
        this.lexicon = lexicon;
        this.tokenizer = new Tokenizer(lexicon);
        this.operations = operations;
        this.canonicalizer = new Canonicalizer(operations, defaults);
    }

    public Lexicon lexicon() {
        return lexicon;
    }

    public ParseResult parse(String text) {
        List<Token> tokens = tokenizer.tokenize(Normalizer.normalize(text));
        if (tokens.isEmpty()) return ParseResult.rejected(tokens, "Nothing was said.");

        for (Token t : tokens) {
            if (t.is(WordClass.UNSUPPORTED)) {
                return ParseResult.rejected(tokens, "Conditional magic (\"" + t.text() + "\") is understood as a concept "
                        + "but not available yet. Nothing was cast.");
            }
        }
        // Unsupported words must never be silently dropped (spec 5.5).
        Set<String> unknown = new LinkedHashSet<>();
        for (Token t : tokens) if (t.isUnknown()) unknown.add(t.text());
        if (!unknown.isEmpty()) {
            return ParseResult.rejected(tokens, "I don't know the word" + (unknown.size() > 1 ? "s " : " ")
                    + quoteAll(unknown) + ". Nothing was cast.");
        }

        List<Token> content = new ArrayList<>();
        for (Token t : tokens) if (!(t.is(WordClass.FILLER) && t.meanings().size() == 1)) content.add(t);

        List<Segment> segments;
        try {
            segments = split(content);
        } catch (ParseError e) {
            return ParseResult.rejected(tokens, e.getMessage());
        }

        List<Step> steps = new ArrayList<>();
        List<String> messages = new ArrayList<>();
        for (Segment seg : segments) {
            try {
                Instruction ins = parseClause(seg.tokens());
                canonicalizer.canonicalize(ins);
                steps.add(new Step(steps.size(), steps.isEmpty() ? Relation.FIRST : seg.relation(), ins));
                messages.addAll(ins.notes);
            } catch (ParseError e) {
                return ParseResult.rejected(tokens, e.getMessage());
            }
        }
        if (steps.isEmpty()) return ParseResult.rejected(tokens, "No magical instruction found.");
        return new ParseResult(ParseResult.Status.OK, new Ast.Program(List.copyOf(steps)), tokens, messages);
    }

    // ------------------------------------------------------------------ clause splitting

    private record Segment(Relation relation, List<Token> tokens) {}

    private List<Segment> split(List<Token> tokens) {
        List<Segment> out = new ArrayList<>();
        List<Token> cur = new ArrayList<>();
        Relation curRel = Relation.FIRST;
        Relation pending = null;
        boolean inUntil = false;
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            boolean isLink = t.is(WordClass.BOUNDARY)
                    || (t.is(WordClass.CONNECTIVE) && !t.primary().canonical().equals("until"));
            if (isLink) {
                Relation r = linkRelation(t);
                pending = pending == null ? r : stronger(pending, r);
                continue;
            }
            if (t.is(WordClass.CONNECTIVE) && t.primary().canonical().equals("until")) inUntil = true;
            if (pending != null) {
                boolean startsClause = t.is(WordClass.OPERATION) || t.is(WordClass.LET)
                        || (t.is(WordClass.MANNER) && i + 1 < tokens.size() && tokens.get(i + 1).is(WordClass.OPERATION));
                boolean hardBreak = pending == Relation.THEN || pending == Relation.WHILE;
                if (!cur.isEmpty() && (startsClause || hardBreak)) {
                    out.add(new Segment(curRel, cur));
                    cur = new ArrayList<>();
                    curRel = pending;
                    inUntil = false;
                } else if (!cur.isEmpty() && pending == Relation.AND && !inUntil) {
                    throw new ParseError("Joining things with \"and\" (as in \"" + tokens.get(Math.max(0, i - 2)).text()
                            + " and " + t.text() + "\") isn't supported yet — try separate instructions.");
                }
                pending = null;
            }
            cur.add(t);
        }
        if (!cur.isEmpty()) out.add(new Segment(curRel, cur));
        return out;
    }

    private static Relation linkRelation(Token t) {
        String c = t.primary().canonical();
        return switch (c) {
            case "." , "then" -> Relation.THEN;
            case "while" -> Relation.WHILE;
            default -> Relation.AND; // "and", ","
        };
    }

    private static Relation stronger(Relation a, Relation b) {
        if (a == Relation.THEN || b == Relation.THEN) return Relation.THEN;
        if (a == Relation.WHILE || b == Relation.WHILE) return Relation.WHILE;
        return Relation.AND;
    }

    // ------------------------------------------------------------------ clause parsing

    private Instruction parseClause(List<Token> toks) {
        Cursor c = new Cursor(toks);
        Instruction ins = new Instruction();

        // pre-modifiers: "slowly raise", "gently lower"
        while (c.has() && (c.peek().is(WordClass.MANNER) && !c.peek().is(WordClass.OPERATION))) {
            ins.manner = ins.manner.combine(c.next().as(WordClass.MANNER).orElseThrow());
        }
        // "I release it" inside until-clauses
        if (c.has() && c.peek().is(WordClass.SELF) && c.has(1) && c.peek(1).is(WordClass.OPERATION)) c.next();

        if (c.has() && c.peek().is(WordClass.LET)) {
            // "let this stone rise"
            c.next();
            ins.target = parseObject(c, null);
            if (ins.target == null) throw new ParseError("After \"let\" I expected what should act, e.g. \"let this stone rise\".");
            if (!c.has() || !c.peek().is(WordClass.OPERATION))
                throw new ParseError("After \"let " + c.prevText() + "\" I expected an action.");
            Token v = c.next();
            setVerb(ins, v);
        } else {
            if (!c.has() || !c.peek().is(WordClass.OPERATION)) {
                String at = c.has() ? c.peek().text() : "the end";
                throw new ParseError("I couldn't find an action to perform (stopped at \"" + at + "\").");
            }
            setVerb(ins, c.next());
            if ((ins.operation.equals("still") || ins.operation.equals("resume")) && c.has() && c.peek().is(WordClass.OPERATION)
                    && c.peek().participle()) {
                // "stop rotating", "stop moving them", "continue rotating"
                ins.ofOperation = c.next().as(WordClass.OPERATION).orElseThrow().canonical();
            }
            if (c.has() && c.peek().is(WordClass.GEOMETRY) && !c.peek().is(WordClass.MATERIAL)
                    && (ins.operation.equals("create") || ins.operation.equals("form") || ins.operation.equals("shape")
                    || ins.operation.equals("arrange"))) {
                ins.shape = c.next().as(WordClass.GEOMETRY).orElseThrow().canonical();
            } else {
                ins.target = parseObject(c, ins);
            }
        }

        parseModifiers(c, ins);
        return ins;
    }

    private void setVerb(Instruction ins, Token verb) {
        LexEntry op = verb.as(WordClass.OPERATION).orElseThrow();
        operations.require(op.canonical());
        ins.operation = op.canonical();
        ins.spokenVerb = verb.text();
    }

    /** Parses an object noun phrase, or returns null if the next token cannot start one. */
    private TargetPhrase parseObject(Cursor c, Instruction ins) {
        RefKind ref = RefKind.NONE;
        Quantity qty = Quantity.UNSPECIFIED;
        String material = null;
        String place = null;
        String superlative = null;
        boolean plural = false, mass = false, additive = false, any = false;

        while (c.has()) {
            Token t = c.peek();
            if (t.is(WordClass.NUMBER) && qty.kind() == QuantityKind.UNSPECIFIED && !(c.has(1) && c.peek(1).is(WordClass.UNIT))) {
                qty = Quantity.exact(c.next().number());
            } else if (t.is(WordClass.QUANTITY) && qty.kind() == QuantityKind.UNSPECIFIED && ref == RefKind.NONE && material == null) {
                // "all" alone (e.g. "release all") is a reference, "all stones" is a quantity
                boolean followedByNoun = c.has(1) && (c.peek(1).is(WordClass.MATERIAL) || c.peek(1).is(WordClass.REFERENCE)
                        || c.peek(1).is(WordClass.PREPOSITION));
                if (t.is(WordClass.REFERENCE) && !followedByNoun) {
                    ref = RefKind.EVERYTHING;
                    c.next();
                } else {
                    LexEntry q = c.next().as(WordClass.QUANTITY).orElseThrow();
                    qty = switch (q.canonical()) {
                        case "exact" -> Quantity.exact(Integer.parseInt(q.attr("n", "1")));
                        case "several" -> new Quantity(QuantityKind.SEVERAL, -1);
                        case "all" -> new Quantity(QuantityKind.ALL, -1);
                        case "half" -> new Quantity(QuantityKind.HALF, -1);
                        case "double" -> new Quantity(QuantityKind.DOUBLE, -1);
                        default -> throw new ParseError("Unknown quantity " + q.canonical());
                    };
                }
            } else if (t.is(WordClass.PREPOSITION) && t.as(WordClass.PREPOSITION).get().canonical().equals("of")
                    && qty.kind() != QuantityKind.UNSPECIFIED && ref == RefKind.NONE && material == null) {
                c.next(); // "three of the stones", "two of them"
            } else if (t.is(WordClass.REFERENCE) && ref == RefKind.NONE && material == null) {
                ref = RefKind.valueOf(c.next().as(WordClass.REFERENCE).orElseThrow().canonical().toUpperCase(Locale.ROOT));
            } else if (t.is(WordClass.SELF) && ref == RefKind.NONE && material == null && !any) {
                c.next();
                ref = RefKind.SELF;
            } else if (t.is(WordClass.MATERIAL) && material == null) {
                Token m = c.next();
                LexEntry e = m.as(WordClass.MATERIAL).orElseThrow();
                material = e.canonical();
                plural = m.plural();
                mass = "mass".equals(e.attr("kind", "count"));
            } else if (t.is(WordClass.PLACE) && material == null && place == null) {
                place = c.next().as(WordClass.PLACE).orElseThrow().canonical();
                if (ref == RefKind.NONE) ref = RefKind.PLACE;
            } else if (t.is(WordClass.ADDITIVE)) {
                c.next();
                additive = true;
            } else if (t.is(WordClass.SUPERLATIVE) && superlative == null && material == null) {
                superlative = c.next().as(WordClass.SUPERLATIVE).orElseThrow().canonical();
            } else {
                break;
            }
            any = true;
        }
        if (!any) return null;
        return new TargetPhrase(ref, qty, material, plural, mass, additive, place, superlative, false);
    }

    private void parseModifiers(Cursor c, Instruction ins) {
        while (c.has()) {
            Token t = c.peek();

            if (t.is(WordClass.CONNECTIVE) && t.primary().canonical().equals("until")) {
                c.next();
                List<Token> rest = c.rest();
                if (rest.isEmpty()) throw new ParseError("\"until\" needs an event, e.g. \"until I release it\".");
                Instruction event = parseClause(rest);
                ins.until = new Condition("until", event);
                return;
            }
            if (t.is(WordClass.MANNER)) {
                ins.manner = ins.manner.combine(c.next().as(WordClass.MANNER).orElseThrow());
            } else if (t.is(WordClass.NUMBER) && c.has(1) && c.peek(1).is(WordClass.UNIT)) {
                double n = c.next().number();
                c.next(); // unit
                if (ins.distance != null) throw new ParseError("Two distances were given.");
                ins.distance = n;
            } else if (t.is(WordClass.SPATIAL)) {
                parseSpatial(c, ins);
            } else if (t.is(WordClass.DIRECTION)) {
                Direction d = Direction.valueOf(c.next().as(WordClass.DIRECTION).orElseThrow().canonical().toUpperCase(Locale.ROOT));
                if (ins.direction != null && ins.direction != d)
                    throw new ParseError("Conflicting directions: " + ins.direction.name().toLowerCase() + " and " + d.name().toLowerCase() + ".");
                ins.direction = d;
            } else if (t.is(WordClass.PREPOSITION)) {
                String p = c.next().as(WordClass.PREPOSITION).orElseThrow().canonical();
                switch (p) {
                    case "into" -> {
                        if (c.has() && c.peek().is(WordClass.GEOMETRY)) ins.shape = c.next().as(WordClass.GEOMETRY).orElseThrow().canonical();
                        else if (c.has() && c.peek().is(WordClass.MATERIAL)) ins.transformInto = c.next().as(WordClass.MATERIAL).orElseThrow().canonical();
                        else throw new ParseError("\"" + t.text() + "\" should be followed by a shape (wall, line, sphere…) or a material.");
                    }
                    case "of" -> {
                        if (!c.has() || !c.peek().is(WordClass.MATERIAL))
                            throw new ParseError("\"of\" should be followed by a material, e.g. \"a wall of stone\".");
                        Token m = c.next();
                        LexEntry e = m.as(WordClass.MATERIAL).orElseThrow();
                        TargetPhrase old = ins.target;
                        if (old != null && old.material() != null)
                            throw new ParseError("Two materials were named (" + old.material() + " and " + e.canonical() + ").");
                        boolean mass = "mass".equals(e.attr("kind", "count"));
                        ins.target = (old == null ? TargetPhrase.of(RefKind.NONE) : old).withMaterial(e.canonical(), m.plural(), mass);
                    }
                    default -> throw new ParseError("\"" + t.text() + "\" isn't supported in this position yet.");
                }
            } else if (t.is(WordClass.GEOMETRY) && ins.shape == null) {
                ins.shape = c.next().as(WordClass.GEOMETRY).orElseThrow().canonical();
            } else if (t.is(WordClass.IN_PLACE)) {
                c.next();
                ins.inPlace = true;
            } else if (t.is(WordClass.TOGETHER)) {
                String sp = c.next().as(WordClass.TOGETHER).orElseThrow().canonical();
                if (sp.equals("apart")) {
                    ins.spacing = "apart";
                } else {
                    ins.together = true;
                    ins.spacing = "together";
                }
            } else if (t.is(WordClass.STEADY)) {
                c.next();
                ins.steady = true;
            } else if (t.is(WordClass.ADDITIVE)) {
                c.next();
                if (ins.target != null) ins.target = ins.target.withAdditive();
                else ins.notes.add("\"" + t.text() + "\" ignored: nothing to add to.");
            } else if (t.is(WordClass.SELF) && ins.target != null && ins.destination == null
                    && Set.of("follow", "come", "bring", "pull", "move").contains(ins.operation)) {
                c.next();
                ins.destination = new SpatialPhrase(SpatialRelation.NEAR, TargetPhrase.of(RefKind.SELF));
            } else if (ins.target == null && (t.is(WordClass.REFERENCE) || t.is(WordClass.MATERIAL) || t.is(WordClass.SELF)
                    || t.is(WordClass.QUANTITY) || t.is(WordClass.NUMBER))) {
                // object appearing after a pre-object modifier: "raise slowly the stone" (rare but harmless)
                ins.target = parseObject(c, ins);
            } else if (t.is(WordClass.OPERATION)) {
                throw new ParseError("I found two actions (\"" + ins.spokenVerb + "\" and \"" + t.text()
                        + "\") without \"and\"/\"then\" between them.");
            } else {
                throw new ParseError("I understood \"" + ins.spokenVerb + "\" but not how \"" + t.text() + "\" fits.");
            }
        }
    }

    private void parseSpatial(Cursor c, Instruction ins) {
        Token t = c.next();
        SpatialRelation rel = SpatialRelation.of(t.as(WordClass.SPATIAL).orElseThrow().canonical());
        TargetPhrase anchor = null;
        if ((rel == SpatialRelation.TO || rel == SpatialRelation.TOWARD) && c.has() && c.peek().is(WordClass.DIRECTION)) {
            // "move it to the left" is a direction, not a place
            Direction d = Direction.valueOf(c.next().as(WordClass.DIRECTION).orElseThrow().canonical().toUpperCase(Locale.ROOT));
            if (ins.direction != null && ins.direction != d) throw new ParseError("Conflicting directions.");
            ins.direction = d;
            return;
        }
        if (rel != SpatialRelation.HERE && rel != SpatialRelation.THERE && rel != SpatialRelation.GAZE) {
            anchor = parseObject(c, ins);
            if (anchor == null && c.has() && c.peek().is(WordClass.SPATIAL)) {
                // "onto there", "toward here", "to where I look"
                String inner = c.peek().as(WordClass.SPATIAL).orElseThrow().canonical();
                if (inner.equals("there") || inner.equals("here")) {
                    c.next();
                    anchor = TargetPhrase.of(inner.equals("there") ? RefKind.THERE : RefKind.HERE);
                } else if (inner.equals("gaze")) {
                    c.next();
                    rel = SpatialRelation.GAZE;
                }
            }
            if (anchor == null && rel != SpatialRelation.GAZE) {
                throw new ParseError("\"" + t.text() + "\" needs a reference point, e.g. \"" + t.text() + " me\" or \""
                        + t.text() + " that\".");
            }
        }
        SpatialPhrase sp = new SpatialPhrase(rel, anchor);
        OperationRegistry.OperationDef def = operations.require(ins.operation);
        boolean selection = def.selectsFromWorld() && !POSITIONAL_OPERATIONS.contains(ins.operation)
                && ins.target != null && ins.target.hasMaterial() && ins.target.ref() == RefKind.NONE
                && ins.selection == null && ins.destination == null
                && SELECTION_RELATIONS.contains(rel);
        if (selection) {
            ins.selection = sp;
        } else if (ins.destination == null) {
            ins.destination = sp;
        } else {
            throw new ParseError("Two destinations were given (" + ins.destination + " and " + sp + ").");
        }
    }

    private static String quoteAll(Set<String> words) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        for (String w : words) {
            if (i > 0) sb.append(i == words.size() - 1 ? " and " : ", ");
            sb.append('"').append(w).append('"');
            i++;
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ helpers

    public static final class ParseError extends RuntimeException {
        public ParseError(String message) {
            super(message);
        }
    }

    private static final class Cursor {
        private final List<Token> toks;
        private int pos;

        Cursor(List<Token> toks) {
            this.toks = toks;
        }

        boolean has() {
            return pos < toks.size();
        }

        boolean has(int ahead) {
            return pos + ahead < toks.size();
        }

        Token peek() {
            return toks.get(pos);
        }

        Token peek(int ahead) {
            return toks.get(pos + ahead);
        }

        Token next() {
            return toks.get(pos++);
        }

        String prevText() {
            return pos > 0 ? toks.get(pos - 1).text() : "";
        }

        List<Token> rest() {
            List<Token> r = toks.subList(pos, toks.size());
            pos = toks.size();
            return r;
        }
    }
}
