package dev.magicmod.magic.core.engine;

import dev.magicmod.magic.core.affinity.Validator;
import dev.magicmod.magic.core.language.LanguageDefaults;
import dev.magicmod.magic.core.language.Lexicon;
import dev.magicmod.magic.core.language.OperationRegistry;
import dev.magicmod.magic.core.language.ParseResult;
import dev.magicmod.magic.core.language.Parser;
import dev.magicmod.magic.core.resolve.Limits;
import dev.magicmod.magic.core.resolve.Resolution;
import dev.magicmod.magic.core.resolve.Resolver;


/**
 * The single shared pipeline (spec 5). Voice and the text test interface both call {@link #interpret} —
 * the text interface is not a separate spell system.
 *
 * <pre>
 *  text → normalise → synonyms/tokens → grammar → instruction tree → canonical form + defaults
 *       → resolve targets/references → affinity + material validation → energy estimate → execute → memory
 * </pre>
 */
public final class MagicInterpreter {
    private final OperationRegistry operations;
    private final Parser parser;
    private final Resolver resolver;
    private final Validator validator;
    private final CostEstimator costs;

    public MagicInterpreter(Lexicon lexicon, OperationRegistry operations, LanguageDefaults defaults, Limits limits) {
        this.operations = operations;
        this.parser = new Parser(lexicon, operations, defaults);
        this.resolver = new Resolver(operations, limits);
        this.validator = new Validator(operations);
        this.costs = new CostEstimator(operations);
    }

    public static MagicInterpreter standard() {
        return new MagicInterpreter(Lexicon.defaultEnglish(), OperationRegistry.standard(), LanguageDefaults.standard(), Limits.standard());
    }

    public OperationRegistry operations() {
        return operations;
    }

    public Parser parser() {
        return parser;
    }

    /** Parse only — no world or memory access. Safe to call on the client for instant feedback. */
    public ParseResult parse(String text) {
        return parser.parse(text);
    }

    public CastReport interpret(String text, Caster caster, MagicExecutor executor) {
        ParseResult parse = parser.parse(text);
        if (!parse.ok())
            return new CastReport(text, CastReport.Outcome.REJECTED, parse.messages().get(0), parse, null, null, 0, null);

        Resolution res = resolver.resolve(parse.program(), caster.memory(), caster.world());
        if (!res.ok()) {
            var outcome = res.status() == Resolution.Status.CLARIFY ? CastReport.Outcome.CLARIFY : CastReport.Outcome.REJECTED;
            return new CastReport(text, outcome, res.messages().get(0), parse, res, null, 0, null);
        }

        Validator.Result v = validator.validate(res, caster.affinities());
        if (!v.ok()) return new CastReport(text, CastReport.Outcome.REJECTED, v.errors().get(0), parse, res, v, 0, null);

        double cost = costs.estimate(res);
        MagicExecutor.Result r = executor.execute(res, caster.memory());
        if (!r.accepted()) return new CastReport(text, CastReport.Outcome.REJECTED, r.feedback(), parse, res, v, cost, r.lines());
        return new CastReport(text, CastReport.Outcome.CAST, r.feedback(), parse, res, v, cost, r.lines());
    }
}
