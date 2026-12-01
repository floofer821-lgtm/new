package dev.magicmod.magic.mc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.magicmod.magic.core.engine.CastReport;
import dev.magicmod.magic.core.engine.Caster;
import dev.magicmod.magic.core.engine.DryRunExecutor;
import dev.magicmod.magic.core.engine.MagicExecutor;
import dev.magicmod.magic.core.engine.MagicInterpreter;
import dev.magicmod.magic.core.execution.BodyRuntime;
import dev.magicmod.magic.core.execution.PhysicalExecutor;
import dev.magicmod.magic.core.execution.Task;
import dev.magicmod.magic.core.language.ParseResult;
import dev.magicmod.magic.core.physics.MagicBody;
import dev.magicmod.magic.core.session.CastingSession;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Locale;

/**
 * Text testing interface (spec §4.4) — feeds the SAME interpreter voice will use.
 * <pre>
 *  /magic say &lt;text&gt;    as if spoken: goes through the listening session ("hear my will" first)
 *  /magic cast &lt;text&gt;   straight to the interpreter (skips awakening; still fully validated)
 *  /magic parse &lt;text&gt;  language only — tokens and instructions, no world access
 *  /magic memory         what "it"/"them" mean and what you control
 *  /magic objects        live magical objects: id, position, velocity, rotation, goal, phases, binding
 *  /magic tasks          the operation scheduler: waiting / running / recent
 *  /magic release        release everything (existing matter falls, created crumbles on landing)
 *  /magic cancel         emergency cancel: all operations stop; existing matter is set down gently
 *  /magic clear          crumble all of your temporary created matter now
 *  /magic debug          toggle detailed output
 *  /magic dryrun         toggle dry-run (understand + resolve, change nothing)
 *  /magic reload         rebuild the language engine from config (op)
 * </pre>
 */
public final class MagicCommands {
    private MagicCommands() {}

    static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("magic")
                .then(Commands.literal("say").then(Commands.argument("text", StringArgumentType.greedyString()).executes(MagicCommands::say)))
                .then(Commands.literal("cast").then(Commands.argument("text", StringArgumentType.greedyString()).executes(MagicCommands::cast)))
                .then(Commands.literal("parse").then(Commands.argument("text", StringArgumentType.greedyString()).executes(MagicCommands::parse)))
                .then(Commands.literal("memory").executes(MagicCommands::memory))
                .then(Commands.literal("objects").executes(MagicCommands::objects))
                .then(Commands.literal("tasks").executes(MagicCommands::tasks))
                .then(Commands.literal("release").executes(MagicCommands::release))
                .then(Commands.literal("cancel").executes(MagicCommands::cancel))
                .then(Commands.literal("clear").executes(MagicCommands::clear))
                .then(Commands.literal("debug").executes(MagicCommands::toggleDebug))
                .then(Commands.literal("dryrun").executes(MagicCommands::toggleDryRun))
                .then(Commands.literal("reload").requires(s -> s.hasPermission(2)).executes(ctx -> {
                    PlayerMagicManager.rebuild();
                    ctx.getSource().sendSuccess(() -> Component.literal("Magic language engine rebuilt from config."), true);
                    return 1;
                })));
    }

    private static int say(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        var state = PlayerMagicManager.state(p);
        String text = StringArgumentType.getString(ctx, "text");
        CastingSession.Response r = state.session.onUtterance(CastingSession.Utterance.typed(text));
        switch (r.kind()) {
            case IGNORED -> info(ctx, "(dormant — say \"hear my will\" first)", ChatFormatting.DARK_GRAY);
            case INSTRUCTION -> {
                if (!r.feedback().isEmpty()) info(ctx, r.feedback(), ChatFormatting.GOLD);
                run(ctx, p, r.instruction());
            }
            case FORGET -> {
                state.magic.memory.clearReferences();
                info(ctx, r.feedback(), ChatFormatting.GRAY);
            }
            default -> info(ctx, r.feedback(), ChatFormatting.GOLD);
        }
        return 1;
    }

    private static int cast(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        run(ctx, p, StringArgumentType.getString(ctx, "text"));
        return 1;
    }

    private static void run(CommandContext<CommandSourceStack> ctx, ServerPlayer p, String text) {
        var state = PlayerMagicManager.state(p);
        MagicInterpreter m = PlayerMagicManager.interpreter();
        Caster caster = new Caster(p.getGameProfile().getName(), PlayerMagicManager.affinities(p), state.magic.memory,
                new MinecraftWorldView(p, MagicConfig.limits().maxRange()));
        MagicExecutor executor = state.dryRun ? new DryRunExecutor(m.operations())
                : new PhysicalExecutor(state.magic, m.operations(), MagicConfig.execution());
        CastReport report;
        try {
            report = m.interpret(text, caster, executor);
        } catch (RuntimeException e) {
            MagicMod.LOGGER.error("Magic interpreter error for '{}'", text, e);
            info(ctx, "Internal error — nothing was cast. See the log.", ChatFormatting.RED);
            return;
        }
        ChatFormatting colour = switch (report.outcome()) {
            case CAST -> ChatFormatting.GRAY;
            case CLARIFY -> ChatFormatting.YELLOW;
            case REJECTED -> ChatFormatting.RED;
        };
        info(ctx, report.feedback(), colour);
        if (state.debug) for (String line : report.debug().split("\n")) info(ctx, line, ChatFormatting.DARK_GRAY);
    }

    private static int parse(CommandContext<CommandSourceStack> ctx) {
        ParseResult r = PlayerMagicManager.interpreter().parse(StringArgumentType.getString(ctx, "text"));
        info(ctx, "Tokens: " + r.tokenDebug(), ChatFormatting.GRAY);
        if (r.ok()) for (String line : r.program().describe().split("\n")) info(ctx, line, ChatFormatting.AQUA);
        else info(ctx, r.messages().get(0), ChatFormatting.RED);
        return 1;
    }

    private static int memory(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var s = PlayerMagicManager.state(ctx.getSource().getPlayerOrException());
        info(ctx, "Session: " + s.session.state() + (s.dryRun ? " (dry run)" : ""), ChatFormatting.GRAY);
        info(ctx, "Controlled (" + s.magic.memory.controlled().size() + "): " + s.magic.memory.controlled(), ChatFormatting.GRAY);
        info(ctx, "Focus / it-them (" + s.magic.memory.focus().size() + "): " + s.magic.memory.focus(), ChatFormatting.GRAY);
        return 1;
    }

    private static int objects(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        var s = PlayerMagicManager.state(p);
        var world = MinecraftMatterWorld.of(p.serverLevel());
        var bodies = s.magic.bodies(world);
        info(ctx, bodies.size() + " magical object(s). Pose: " + s.pose().gesture().name().toLowerCase(Locale.ROOT)
                + String.format(Locale.ROOT, " (intensity %.2f)", s.pose().intensity()), ChatFormatting.GRAY);
        for (MagicBody b : bodies) {
            var target = b.goal == null ? null : b.goal.target(s.frame);
            info(ctx, String.format(Locale.ROOT, "%s %s %s pos%s v=%.2f rot%s goal=%s%s %s%s%s",
                    b.shortId(), b.blockKey.replace("minecraft:", ""), b.origin.name().toLowerCase(Locale.ROOT), b.pos, b.vel.length(), b.rot,
                    b.goal == null ? "none" : b.goal.purpose().name().toLowerCase(Locale.ROOT) + "/" + b.goal.anchor().name().toLowerCase(Locale.ROOT),
                    target == null ? "" : String.valueOf(target), b.phases(),
                    b.bindState == MagicBody.BindState.NONE ? "" : " bind=" + b.bindState.name().toLowerCase(Locale.ROOT),
                    b.bindFailure == null ? "" : " (" + b.bindFailure + ")"), ChatFormatting.DARK_GRAY);
        }
        return 1;
    }

    private static int tasks(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var s = PlayerMagicManager.state(ctx.getSource().getPlayerOrException());
        info(ctx, "Active operations: " + s.magic.activeTasks().size(), ChatFormatting.GRAY);
        for (Task t : s.magic.activeTasks()) info(ctx, "  " + t.describe(), ChatFormatting.DARK_GRAY);
        info(ctx, "Recent:", ChatFormatting.GRAY);
        for (Task t : s.magic.recentTasks()) info(ctx, "  " + t.describe(), ChatFormatting.DARK_GRAY);
        return 1;
    }

    private static int release(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        var s = PlayerMagicManager.state(p);
        s.magic.collapseAll(MinecraftMatterWorld.of(p.serverLevel()), MagicConfig.tuning(), false);
        info(ctx, "Released everything.", ChatFormatting.GRAY);
        return 1;
    }

    private static int cancel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        var s = PlayerMagicManager.state(p);
        s.session.cancel();
        s.magic.cancel(MinecraftMatterWorld.of(p.serverLevel()), MagicConfig.tuning());
        return 1;
    }

    private static int clear(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        var s = PlayerMagicManager.state(p);
        var world = MinecraftMatterWorld.of(p.serverLevel());
        int n = 0;
        for (MagicBody b : s.magic.bodies(world)) {
            if (b.origin == MagicBody.Origin.CREATED) {
                BodyRuntime.collapse(b, world, MagicConfig.tuning());
                n++;
            }
        }
        info(ctx, n + " temporary object(s) crumbling.", ChatFormatting.GRAY);
        return 1;
    }

    private static int toggleDebug(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var s = PlayerMagicManager.state(ctx.getSource().getPlayerOrException());
        s.debug = !s.debug;
        info(ctx, "Detailed debug output " + (s.debug ? "on" : "off") + ".", ChatFormatting.GRAY);
        return 1;
    }

    private static int toggleDryRun(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var s = PlayerMagicManager.state(ctx.getSource().getPlayerOrException());
        s.dryRun = !s.dryRun;
        info(ctx, "Dry run " + (s.dryRun ? "ON — instructions are understood but nothing moves." : "off — magic is physical."), ChatFormatting.GRAY);
        return 1;
    }

    private static void info(CommandContext<CommandSourceStack> ctx, String msg, ChatFormatting f) {
        ctx.getSource().sendSuccess(() -> Component.literal(msg).withStyle(f), false);
    }
}
