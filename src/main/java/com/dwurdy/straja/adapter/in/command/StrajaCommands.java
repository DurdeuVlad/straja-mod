package com.dwurdy.straja.adapter.in.command;

import com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway;
import com.dwurdy.straja.adapter.in.npc.NpcInteractionService;
import com.dwurdy.straja.adapter.in.npc.NpcRoles;
import com.dwurdy.straja.adapter.out.persistence.StrajaDataProvider;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.application.service.ArmyService;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.domain.model.Tr;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.List;
import java.util.Set;

import static com.dwurdy.straja.adapter.in.StrajaText.refusal;

/**
 * Brigadier registration for /straja. This class only translates arguments to
 * application service calls; all rules live in the services.
 */
public final class StrajaCommands {

    private static final String AUDIT_SOURCE_COMMAND = "COMMAND";
    private StrajaCommands() {}

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> itemArgument() {
        return Commands.argument("item", ResourceLocationArgument.id())
                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.ITEM.keySet(), b));
    }

    private static final int MAX_BRASS_PER_HOUR = 4096;

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(answering(gated(root())));
        // Legacy prototype surface: live CustomNPCs quest commands still call
        // /strajastorage deposit — keep the alias alive (perm 2, as scripted).
        dispatcher.register(answering(storageAlias()));
        // KJS-1: the remaining deployed legacy roots — plates, command blocks
        // and NPC scripts keep working over the native services (perm 2).
        dispatcher.register(answering(goldAlias()));
        dispatcher.register(answering(checkpointAlias()));
        dispatcher.register(answering(prisonAlias()));
        dispatcher.register(answering(salaryAlias()));
        dispatcher.register(answering(letterAlias()));
        AdminCommandHelp.attach(dispatcher);
    }

    /**
     * The services refuse by throwing. Brigadier would turn that into "An unexpected
     * error occurred" for the admin and a stack trace in the log, so every command
     * answers a refusal with its reason instead. Any other exception is a real bug
     * and still reaches the log.
     */
    static <T extends ArgumentBuilder<CommandSourceStack, T>> T answering(T node) {
        var children = List.copyOf(node.getArguments());
        var command = node.getCommand();
        if (command != null) {
            node.executes(c -> {
                try {
                    return command.run(c);
                } catch (IllegalArgumentException | IllegalStateException refused) {
                    com.dwurdy.straja.StrajaMod.LOGGER.debug("Refused: /{}", c.getInput(), refused);
                    c.getSource().sendFailure(refusal("straja.cmd.failed", "straja.remedy.fix_retry",
                            refused.getMessage()));
                    return 0;
                }
            });
        }
        // Children are built already; adding a node again only merges its command.
        for (var child : children) node.then(answeringChild(child));
        return node;
    }

    /** Commands for everyone have a permission node too, so a server can take one away. */
    private static LiteralArgumentBuilder<CommandSourceStack> gated(LiteralArgumentBuilder<CommandSourceStack> root) {
        var gated = Commands.literal(root.getLiteral()).executes(root.getCommand());
        for (var child : root.getArguments()) {
            String name = child.getName();
            boolean open = CommandPermissions.permissionLevel(name) == 0
                    && CommandPermissions.rootLevels().containsKey(name) && !name.equals("npc-action");
            gated.then(open ? copy(child).requires(child.getRequirement().and(CommandAccess.of(name))).build() : child);
        }
        return gated;
    }

    private static com.mojang.brigadier.tree.CommandNode<CommandSourceStack> answeringChild(
            com.mojang.brigadier.tree.CommandNode<CommandSourceStack> child) {
        @SuppressWarnings({"unchecked", "rawtypes"})
        var built = (com.mojang.brigadier.tree.CommandNode<CommandSourceStack>)
                answering((ArgumentBuilder) copy(child)).build();
        return built;
    }

    private static ArgumentBuilder<CommandSourceStack, ?> copy(
            com.mojang.brigadier.tree.CommandNode<CommandSourceStack> node) {
        var builder = node.createBuilder();
        for (var child : node.getChildren()) builder.then(child);
        return builder;
    }

    /** Confirms a change that has nothing else to show. */
    private static int done(CommandContext<CommandSourceStack> c) {
        String input = c.getInput();
        c.getSource().sendSuccess(() -> Component.literal(Tr.t("Done: /%s",
                input.startsWith("/") ? input.substring(1) : input)), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> root() {
        var root = Commands.literal("straja");

        // NPC clicks use a short-lived, player-bound token; this is not a
        // public gameplay-command alias and is intentionally absent from help.
        root.then(npcActionNode());
        // Bare /straja is the universal recovery surface: players get the
        // orientation, admins get the index — dispatched on permission.
        root.executes(AdminCommandHelp::showRoot);
        root.then(Commands.literal("status").executes(c -> player(c, StrajaRuntime.get().guards()::showStatus)));
        root.then(Commands.literal("rules").executes(c -> player(c, StrajaRuntime.get().guards()::showRules)));
        root.then(adminOnly(Commands.literal("backup").executes(StrajaCommands::backup)));
        root.then(storageCommands());
        var board = Commands.literal("board")
                .executes(c -> player(c, p -> StrajaRuntime.get().missionBoard().showNearby(p)));
        board.then(Commands.literal("take").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().missionBoard()
                        .take(p, StringArgumentType.getString(c, "id"))))));
        board.then(Commands.literal("turnin").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().missionBoard()
                        .turnIn(p, StringArgumentType.getString(c, "id"))))));
        board.then(Commands.literal("remove").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().missionBoard()
                        .remove(p, StringArgumentType.getString(c, "id"))))));
        root.then(board);
        var payroll = Commands.literal("payroll").requires(CommandAccess.of("payroll"));
        payrollVerbs(payroll);
        root.then(payroll);
        root.then(letterTree(adminOnly(Commands.literal("letter")), "send", "templates", "queue", "cancel", "held"));
        root.then(v2PersonnelCommands());
        root.then(v2StationCommands());
        root.then(v2DoctorCommands());
        root.then(v2OutboxCommands());
        root.then(v2PromotionCommands());
        root.then(v2DocumentCommands());
        root.then(v2EquipmentCommands());
        root.then(v2MobilizationCommands());
        root.then(v2CampaignCommands());
        root.then(v2UnitCommands());
        root.then(v2SettlementCommands());

        // recruitment
        root.then(adminOnly(Commands.literal("invite")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> StrajaRuntime.get().guards().invite(actor(c), target(c, "player")) ? 1 : 0))));
        root.then(adminOnly(Commands.literal("recruit").executes(c -> player(c, StrajaRuntime.get().guards()::recruit))));
        root.then(adminOnly(Commands.literal("quiz")
                .executes(c -> player(c, p -> StrajaRuntime.get().guards().quiz(p, null)))
                .then(Commands.argument("answer", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().guards()
                                .quiz(p, StringArgumentType.getString(c, "answer")))))));

        // duty
        root.then(adminOnly(Commands.literal("start").executes(c -> player(c, StrajaRuntime.get().guards()::startDuty))));
        root.then(adminOnly(Commands.literal("checkpoint")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().guards()
                                .checkpoint(p, StringArgumentType.getString(c, "id")))))));
        // §7: player-facing — free-duty ranks stop at will; patrol guards are
        // directed back to the Secretary inside the use case.
        root.then(Commands.literal("stop").executes(c -> player(c, StrajaRuntime.get().guards()::stopDuty)));
        // Announced absence notice ("anunțați Comandamentul") — covers the
        // weekly activity minimum for the declared window.
        root.then(Commands.literal("absence")
                .then(Commands.argument("days", IntegerArgumentType.integer(1))
                        .executes(c -> player(c, p -> StrajaRuntime.get().guards()
                                .declareAbsence(p, IntegerArgumentType.getInteger(c, "days"), "")))
                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                .executes(c -> player(c, p -> StrajaRuntime.get().guards()
                                        .declareAbsence(p, IntegerArgumentType.getInteger(c, "days"),
                                                StringArgumentType.getString(c, "reason")))))));
        // FUN-6: the dispatch board — member-facing, no rank gate beyond on-duty.
        var dispatch = Commands.literal("dispatch");
        dispatch.executes(c -> player(c, StrajaCommands::dispatchBoard));
        dispatch.then(Commands.literal("accept").then(Commands.argument("call", StringArgumentType.string())
                .executes(c -> player(c, p -> StrajaRuntime.get().dispatch()
                        .accept(p, StringArgumentType.getString(c, "call"))))));
        dispatch.then(Commands.literal("decline").then(Commands.argument("call", StringArgumentType.string())
                .executes(c -> player(c, p -> StrajaRuntime.get().dispatch()
                        .decline(p, StringArgumentType.getString(c, "call"))))));
        root.then(dispatch);
        // FUN-7: an officer calls off a hunt (the Comisar's pardon shares it);
        // the service re-checks authority on every call.
        var manhunt = Commands.literal("manhunt");
        manhunt.executes(c -> player(c, p -> StrajaRuntime.get().manhunts().status(p)));
        manhunt.then(Commands.literal("off").then(Commands.argument("id", StringArgumentType.string())
                .executes(c -> player(c, p -> StrajaRuntime.get().manhunts()
                        .callOff(p, StringArgumentType.getString(c, "id"), "command")))));
        root.then(manhunt);
        // FUN-8: transfer rides — member join/status surfaces.
        var transfer = Commands.literal("transfer");
        transfer.executes(c -> player(c, p -> StrajaRuntime.get().transfers().status(p)));
        transfer.then(Commands.literal("list")
                .executes(c -> player(c, StrajaRuntime.get().transfers()::listFor)));
        transfer.then(Commands.literal("join").then(Commands.argument("id", StringArgumentType.string())
                .executes(c -> player(c, p -> StrajaRuntime.get().transfers()
                        .join(p, StringArgumentType.getString(c, "id"))))));
        transfer.then(Commands.literal("pickup").then(Commands.argument("id", StringArgumentType.string())
                .executes(c -> player(c, p -> StrajaRuntime.get().transfers()
                        .pickup(p, StringArgumentType.getString(c, "id"))))));
        transfer.then(Commands.literal("cancel").then(Commands.argument("id", StringArgumentType.string())
                .executes(c -> player(c, p -> StrajaRuntime.get().transfers()
                        .cancel(p, StringArgumentType.getString(c, "id"))))));
        root.then(transfer);
        // FUN-8 admin: declared risk zones where a chain can part.
        var zone = adminOnly(Commands.literal("zone"));
        zone.then(Commands.literal("list")
                .executes(c -> player(c, StrajaRuntime.get().transfers()::zoneList)));
        zone.then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("radius", IntegerArgumentType.integer(4, 512))
                        .executes(c -> player(c, p -> StrajaRuntime.get().transfers()
                                .zoneAdd(p, StringArgumentType.getString(c, "id"),
                                        IntegerArgumentType.getInteger(c, "radius"), "")))
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(c -> player(c, p -> StrajaRuntime.get().transfers()
                                        .zoneAdd(p, StringArgumentType.getString(c, "id"),
                                                IntegerArgumentType.getInteger(c, "radius"),
                                                StringArgumentType.getString(c, "name"))))))));
        zone.then(Commands.literal("remove").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().transfers()
                        .zoneRemove(p, StringArgumentType.getString(c, "id"))))));
        root.then(zone);

        // FUN-9: escape surfaces — the prisoner bribes, the guard searches
        // the cell, and answers pending bribe offers.
        var bribe = Commands.literal("bribe");
        bribe.executes(c -> player(c, p -> StrajaRuntime.get().escapes().bribe(p)));
        bribe.then(Commands.literal("accept")
                .executes(c -> player(c, p -> StrajaRuntime.get().escapes().bribeAnswer(p, true))));
        bribe.then(Commands.literal("decline")
                .executes(c -> player(c, p -> StrajaRuntime.get().escapes().bribeAnswer(p, false))));
        root.then(bribe);
        root.then(Commands.literal("search")
                .executes(c -> player(c, StrajaRuntime.get().escapes()::inspect)));
        // FUN-9 admin: declared corruptible posts a prisoner can pay.
        var post = adminOnly(Commands.literal("post"));
        post.then(Commands.literal("list")
                .executes(c -> player(c, StrajaRuntime.get().escapes()::postList)));
        post.then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("price", IntegerArgumentType.integer(1))
                        .executes(c -> player(c, p -> StrajaRuntime.get().escapes()
                                .postAdd(p, StringArgumentType.getString(c, "id"),
                                        IntegerArgumentType.getInteger(c, "price"),
                                        6.0, "")))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(2, 64))
                                .executes(c -> player(c, p -> StrajaRuntime.get().escapes()
                                        .postAdd(p, StringArgumentType.getString(c, "id"),
                                                IntegerArgumentType.getInteger(c, "price"),
                                                IntegerArgumentType.getInteger(c, "radius"), "")))))));
        post.then(Commands.literal("remove").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().escapes()
                        .postRemove(p, StringArgumentType.getString(c, "id"))))));
        root.then(post);

        // POSTER-1 admin: declared face boards cycling active bounties.
        var poster = adminOnly(Commands.literal("poster"));
        poster.then(Commands.literal("list")
                .executes(c -> player(c, StrajaRuntime.get().posters()::posterList)));
        poster.then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().posters()
                        .posterAdd(p, StringArgumentType.getString(c, "id"))))));
        poster.then(Commands.literal("remove").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().posters()
                        .posterRemove(p, StringArgumentType.getString(c, "id"))))));
        root.then(poster);

        // FUN-10: prison economy — job board, labor-credit market trades,
        // and signed favor notes between prisoners.
        root.then(Commands.literal("job")
                .executes(c -> player(c, StrajaRuntime.get().prisonJobs()::jobStatus)));
        var jobpost = adminOnly(Commands.literal("jobpost"));
        jobpost.then(Commands.literal("list")
                .executes(c -> player(c, StrajaRuntime.get().prisonJobs()::postList)));
        jobpost.then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("jobId", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().prisonJobs()
                                .postAdd(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "jobId"), 4.0, "")))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(2, 32))
                                .executes(c -> player(c, p -> StrajaRuntime.get().prisonJobs()
                                        .postAdd(p, StringArgumentType.getString(c, "id"),
                                                StringArgumentType.getString(c, "jobId"),
                                                IntegerArgumentType.getInteger(c, "radius"), "")))))));
        jobpost.then(Commands.literal("remove").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().prisonJobs()
                        .postRemove(p, StringArgumentType.getString(c, "id"))))));
        root.then(jobpost);
        var trade = Commands.literal("trade");
        trade.then(Commands.argument("player", StringArgumentType.word())
                .then(Commands.argument("price", IntegerArgumentType.integer(0))
                        .executes(c -> player(c, p -> StrajaRuntime.get().prisonJobs()
                                .tradeOffer(p, StringArgumentType.getString(c, "player"),
                                        IntegerArgumentType.getInteger(c, "price"))))));
        trade.then(Commands.literal("accept")
                .executes(c -> player(c, p -> StrajaRuntime.get().prisonJobs()
                        .tradeAnswer(p, true))));
        trade.then(Commands.literal("decline")
                .executes(c -> player(c, p -> StrajaRuntime.get().prisonJobs()
                        .tradeAnswer(p, false))));
        root.then(trade);
        var iou = Commands.literal("iou");
        iou.then(Commands.argument("player", StringArgumentType.word())
                .then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().prisonJobs()
                                .iou(p, StringArgumentType.getString(c, "player"),
                                        StringArgumentType.getString(c, "text"))))));
        root.then(iou);

        // FUN-11: parole & appeal — the social route out. Prisoners file onto
        // the docket and track eligibility; officers open hearings, victims
        // object inside a bounded window, advocates consent to speak, and the
        // decision lands PAROLED / DENIED / CONDITIONAL.
        var parole = Commands.literal("parole");
        parole.executes(c -> player(c, StrajaRuntime.get().parole()::status));
        parole.then(Commands.literal("file")
                .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                        .file(p, "PAROLE", "")))
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                                .file(p, "PAROLE",
                                        StringArgumentType.getString(c, "reason"))))));
        parole.then(Commands.literal("appeal")
                .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                        .file(p, "APPEAL", "")))
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                                .file(p, "APPEAL",
                                        StringArgumentType.getString(c, "reason"))))));
        parole.then(Commands.literal("checkin")
                .executes(c -> player(c, StrajaRuntime.get().parole()::checkIn)));
        parole.then(Commands.literal("settle")
                .executes(c -> player(c, p -> StrajaRuntime.get().parole().settle(p))));
        parole.then(Commands.literal("docket")
                .executes(c -> player(c, StrajaRuntime.get().parole()::docket)));
        parole.then(Commands.literal("open").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                        .open(p, StringArgumentType.getString(c, "id"))))));
        parole.then(Commands.literal("decide")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("outcome", StringArgumentType.word())
                                .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                                        .decide(p, StringArgumentType.getString(c, "id"),
                                                StringArgumentType.getString(c, "outcome")))))));
        parole.then(Commands.literal("object").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                        .object(p, StringArgumentType.getString(c, "id"))))));
        parole.then(Commands.literal("advocate").then(Commands.argument("player", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                        .advocate(p, StringArgumentType.getString(c, "player"))))));
        parole.then(Commands.literal("agree")
                .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                        .advocateAnswer(p, true))));
        parole.then(Commands.literal("decline")
                .executes(c -> player(c, p -> StrajaRuntime.get().parole()
                        .advocateAnswer(p, false))));
        root.then(parole);

        var special = adminOnly(Commands.literal("special"));
        special.then(Commands.literal("start").then(Commands.argument("player", EntityArgument.player())
                .executes(c -> { StrajaRuntime.get().guards().specialStart(actor(c), target(c, "player")); return 1; })));
        special.then(Commands.literal("resume").then(Commands.argument("player", EntityArgument.player())
                .executes(c -> { StrajaRuntime.get().guards().specialResume(actor(c), target(c, "player")); return 1; })));
        special.then(Commands.literal("complete").then(Commands.argument("player", EntityArgument.player())
                .executes(c -> { StrajaRuntime.get().guards().specialComplete(actor(c), target(c, "player")); return 1; })));
        root.then(special);

        // resignation
        var resign = adminOnly(Commands.literal("resign"));
        resign.executes(c -> player(c, p -> StrajaRuntime.get().guards().resign(p, null)));
        resign.then(Commands.argument("action", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().guards()
                        .resign(p, StringArgumentType.getString(c, "action")))));
        root.then(resign);
        root.then(adminOnly(Commands.literal("rejoin").executes(c -> player(c, StrajaRuntime.get().guards()::rejoin))));

        // economy/equipment
        root.then(adminOnly(Commands.literal("salary").executes(c -> player(c, StrajaRuntime.get().guards()::salary))));
        root.then(adminOnly(Commands.literal("coins").executes(c -> player(c, StrajaRuntime.get().guards()::coins))));
        root.then(adminOnly(Commands.literal("food").executes(c -> player(c, StrajaRuntime.get().guards()::food))));
        root.then(adminOnly(Commands.literal("kit").executes(c -> player(c, StrajaRuntime.get().guards()::kit))));

        // merit ledger: players inspect; the Comisar docks requisition points
        var merit = adminOnly(Commands.literal("merit"));
        merit.executes(c -> player(c, StrajaRuntime.get().guards()::showMerit));
        merit.then(Commands.literal("dock")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("points", IntegerArgumentType.integer(1))
                                .executes(c -> StrajaRuntime.get().guards()
                                        .meritDock(actor(c), target(c, "player"),
                                                IntegerArgumentType.getInteger(c, "points")) ? 1 : 0))));
        root.then(merit);

        // admin rank ops
        for (String op : new String[]{"promote", "demote", "suspend", "fire"}) {
            var command = Commands.literal(op)
                    .then(Commands.argument("player", EntityArgument.player())
                            .executes(c -> { adminRank(c, op); return 1; }));
            root.then(adminOnly(command));
        }
        var reinstate = Commands.literal("reinstate")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> StrajaRuntime.get().guards().reinstate(actor(c), target(c, "player")) ? 1 : 0));
        root.then(adminOnly(reinstate));
        root.then(adminOnly(Commands.literal("faction")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(c -> StrajaRuntime.get().guards()
                                        .setNativeFactionFor(actor(c), target(c, "player"),
                                                StringArgumentType.getString(c, "name")) ? 1 : 0)))));
        root.then(adminOnly(Commands.literal("specialization")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.literal("add")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(c -> StrajaRuntime.get().guards()
                                                .setSpecialization(actor(c), target(c, "player"),
                                                        StringArgumentType.getString(c, "name"), true) ? 1 : 0)))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(c -> StrajaRuntime.get().guards()
                                                .setSpecialization(actor(c), target(c, "player"),
                                                        StringArgumentType.getString(c, "name"), false) ? 1 : 0))))));

        // setup
        var setCheckpoint = Commands.literal("set-checkpoint")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().guards()
                                .setCheckpoint(p, StringArgumentType.getString(c, "id")))));
        root.then(adminOnly(setCheckpoint));
        var checkpoint = Commands.literal("checkpoint")
                .then(Commands.literal("add")
                        .requires(CommandAccess.of("checkpoint add"))
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().guards().addCheckpoint(p))))
                .then(Commands.literal("remove")
                        .requires(CommandAccess.of("checkpoint remove"))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(c -> adminActor(c, p -> StrajaRuntime.get().guards()
                                        .removeCheckpoint(p, StringArgumentType.getString(c, "id"))))));
        checkpoint.then(Commands.literal("ledger")
                .then(Commands.argument("player", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                .showLedger(p, StringArgumentType.getString(c, "player"))))));
        // LAW-003 policy management: linked gates share edits automatically.
        for (boolean add : new boolean[]{true, false}) {
            String verb = add ? "add" : "remove";
            checkpoint.then(Commands.literal("illegal").then(Commands.literal(verb)
                    .then(itemArgument()
                            .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                    .setIllegalItem(p, ResourceLocationArgument.getId(c, "item").toString(), null, add)))
                            .then(Commands.argument("site", StringArgumentType.word())
                                    .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                            .setIllegalItem(p, ResourceLocationArgument.getId(c, "item").toString(),
                                                    StringArgumentType.getString(c, "site"), add)))))));
            checkpoint.then(Commands.literal("roleban").then(Commands.literal(verb)
                    .then(Commands.argument("site", StringArgumentType.word())
                            .then(Commands.argument("role", StringArgumentType.word())
                                    .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                            .setRoleBan(p, StringArgumentType.getString(c, "site"),
                                                    StringArgumentType.getString(c, "role"), add)))))));
            checkpoint.then(Commands.literal("carryban").then(Commands.literal(verb)
                    .then(Commands.argument("site", StringArgumentType.word())
                            .then(Commands.argument("role", StringArgumentType.word())
                                    .then(itemArgument()
                                            .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                                    .setCarryBan(p, StringArgumentType.getString(c, "site"),
                                                            StringArgumentType.getString(c, "role"),
                                                            ResourceLocationArgument.getId(c, "item").toString(), add))))))));
            checkpoint.then(Commands.literal("exempt").then(Commands.literal(verb)
                    .then(Commands.argument("scope", StringArgumentType.word())
                            .then(Commands.argument("subject", StringArgumentType.word())
                                    .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                            .setExemption(p, StringArgumentType.getString(c, "scope"),
                                                    StringArgumentType.getString(c, "subject"), add)))))));
        }
        // LAW-004: arm an evidence/door pick for a site — clicks append to
        // the site's evidence chain or door list until `pick off`.
        checkpoint.then(Commands.literal("pick")
                .then(Commands.argument("site", StringArgumentType.word())
                        .then(Commands.literal("evidence")
                                .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                        .setPickMode(p, StringArgumentType.getString(c, "site"),
                                                "evidence"))))
                        .then(Commands.literal("door")
                                .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                        .setPickMode(p, StringArgumentType.getString(c, "site"),
                                                "door")))))
                .then(Commands.literal("off")
                        .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                .setPickMode(p, null, "off")))));
        // LAW-006: route this site's arrests to a labor camp (CAMP:<id>) or
        // back to the prison cells (CELL / empty).
        checkpoint.then(Commands.literal("arrestdest")
                .then(Commands.argument("site", StringArgumentType.word())
                        .then(Commands.argument("destination", StringArgumentType.greedyString())
                                .suggests((c, b) -> {
                                    var camps = StrajaRuntime.get().context().laborCamps().read().camps();
                                    return SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(
                                            java.util.stream.Stream.of("CELL"),
                                            camps.keySet().stream().map(id -> "CAMP:" + id)), b);
                                })
                                .executes(c -> player(c, p -> StrajaRuntime.get().checkpoints()
                                        .setArrestDestination(p,
                                                StringArgumentType.getString(c, "site"),
                                                StringArgumentType.getString(c, "destination")))))));
        root.then(adminOnly(checkpoint));
        // #231: state-issued bounties — list is public, post/cancel are
        // Inspector+ (the service enforces the rank gate), surrender and
        // bail are player-facing.
        var bounty = Commands.literal("bounty");
        bounty.then(Commands.literal("list")
                .executes(c -> player(c, p -> StrajaRuntime.get().bounties().list(p))));
        bounty.then(Commands.literal("post")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                .executes(c -> bountyPost(c, null))
                                .then(Commands.argument("reason", StringArgumentType.greedyString())
                                        .executes(c -> bountyPost(c,
                                                StringArgumentType.getString(c, "reason")))))));
        bounty.then(Commands.literal("cancel")
                .then(Commands.argument("target", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().bounties()
                                .cancel(p, StringArgumentType.getString(c, "target"))))));
        // The bounty capture-flag stays reachable under the bounty node —
        // the bare `surrender` literal belongs to SURR-1 predarea voluntară.
        bounty.then(Commands.literal("surrender")
                .executes(c -> player(c, StrajaRuntime.get().bounties()::surrender)));
        root.then(bounty);
        // SURR-1: a wanted player turns themselves in; the [Surrender] chat
        // link carries the same action id.
        root.then(Commands.literal("surrender")
                .executes(c -> player(c, requester -> {
                    var runtime = StrajaRuntime.get();
                    if (runtime != null) runtime.surrenders().surrender(requester);
                })));
        root.then(Commands.literal("bail")
                .then(Commands.argument("player", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().bounties()
                                .payBail(p, StringArgumentType.getString(c, "player"), null)))
                        .then(Commands.argument("amount", IntegerArgumentType.integer())
                                .executes(c -> player(c, p -> StrajaRuntime.get().bounties()
                                        .payBail(p, StringArgumentType.getString(c, "player"),
                                                IntegerArgumentType.getInteger(c, "amount")))))));
        // #236: pooled debt contributions — officers read any ledger, anyone
        // chips in toward anyone's debt; the prisoner may self-pay.
        var debt = Commands.literal("debt");
        debt.then(Commands.literal("pay")
                .then(Commands.argument("player", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().debt()
                                .payContribution(p, StringArgumentType.getString(c, "player"),
                                        null, "CONTRIBUTION", null)))
                        .then(Commands.argument("amount", IntegerArgumentType.integer())
                                .executes(c -> player(c, p -> StrajaRuntime.get().debt()
                                        .payContribution(p, StringArgumentType.getString(c, "player"),
                                                IntegerArgumentType.getInteger(c, "amount"),
                                                "CONTRIBUTION", null))))));
        debt.then(Commands.argument("player", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().debt()
                        .showDebt(p, StringArgumentType.getString(c, "player")))));
        root.then(debt);
        // #242: guided tester protocol — permission-0 node; the service gate
        // allows ops/cheats-on, commissioners, or protocol.enabled testers.
        var protocol = Commands.literal("protocol");
        protocol.executes(c -> player(c, StrajaRuntime.get().protocol()::status));
        protocol.then(Commands.literal("start")
                .executes(c -> player(c, StrajaRuntime.get().protocol()::start)));
        protocol.then(Commands.literal("next")
                .executes(c -> player(c, StrajaRuntime.get().protocol()::next)));
        protocol.then(Commands.literal("back")
                .executes(c -> player(c, StrajaRuntime.get().protocol()::back)));
        protocol.then(Commands.literal("stop")
                .executes(c -> player(c, StrajaRuntime.get().protocol()::stop)));
        protocol.then(Commands.literal("reset")
                .executes(c -> player(c, StrajaRuntime.get().protocol()::reset)));
        protocol.then(Commands.literal("actor")
                .executes(c -> player(c, StrajaRuntime.get().protocol()::actor)));
        root.then(protocol);
        var setMissionTime = Commands.literal("set-mission-time")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("minutes", IntegerArgumentType.integer())
                                .executes(c -> adminActor(c, p -> StrajaRuntime.get().guards()
                                        .setMissionTime(p, StringArgumentType.getString(c, "id"),
                                                IntegerArgumentType.getInteger(c, "minutes"))))));
        root.then(adminOnly(setMissionTime));
        var setLocation = Commands.literal("set-location")
                .then(Commands.argument("name", StringArgumentType.word())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().guards()
                                .setLocation(p, StringArgumentType.getString(c, "name")))));
        root.then(adminOnly(setLocation));
        var setup = Commands.literal("setup")
                .executes(c -> adminActor(c, p -> StrajaRuntime.get().guards()
                        .showSetup(p, StrajaRuntime.get().setupProbes())));
        setup.then(Commands.literal("here")
                .executes(c -> adminActor(c, StrajaRuntime.get().guards()::setupLocationsHere)));
        // Data-first commissioner selection: name/uuid arg, appointment is
        // persisted in the personnel store — no TOML edit, no restart.
        setup.then(Commands.literal("commissioner")
                .then(Commands.argument("player", StringArgumentType.word())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().guards()
                                .setupCommissioner(p, StringArgumentType.getString(c, "player"))))));
        setup.then(Commands.literal("patrol")
                .executes(c -> adminActor(c, StrajaRuntime.get().guards()::setupPatrol)));
        setup.then(Commands.literal("npcs").executes(NpcCommands::spawnMissing));
        // Admin tool kit: Comisar/op holder gate re-checked inside the service.
        setup.then(Commands.literal("tools")
                .executes(c -> adminActor(c, StrajaRuntime.get().adminTools()::giveToolKit)));
        // Read-only post-install smoke: checklist + station chain + doctor.
        setup.then(Commands.literal("verify")
                .executes(c -> adminActor(c, p -> {
                    var runtime = StrajaRuntime.get();
                    runtime.guards().showSetupVerify(p, runtime.setupProbes(),
                            runtime.v2Consistency().check("consistency"));
                })));
        root.then(adminOnly(setup));

        root.then(adminOnly(ConfigCommand.node()));

        // runtime policy overrides (persisted YAML layer, live apply)
        var policy = Commands.literal("policy");
        policy.then(Commands.literal("list")
                .executes(c -> adminActor(c, StrajaRuntime.get().policyConfig()::list)));
        policy.then(Commands.literal("get")
                .then(Commands.argument("key", StringArgumentType.word())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().policyConfig()
                                .get(p, StringArgumentType.getString(c, "key"))))));
        policy.then(Commands.literal("set")
                .then(Commands.argument("key", StringArgumentType.word())
                        .then(Commands.argument("value", StringArgumentType.greedyString())
                                .executes(c -> adminActor(c, p -> StrajaRuntime.get().policyConfig()
                                        .set(p, StringArgumentType.getString(c, "key"),
                                                StringArgumentType.getString(c, "value")))))));
        policy.then(Commands.literal("reset")
                .then(Commands.argument("key", StringArgumentType.word())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().policyConfig()
                                .reset(p, StringArgumentType.getString(c, "key"))))));
        root.then(adminOnly(policy));

        // commissioner identity bootstrap — OP4/console only; the secure path to
        // pin the canonical commissioner UUID on non-local deployments.
        var commissioner = Commands.literal("commissioner");
        commissioner.then(Commands.literal("status")
                .executes(c -> adminActor(c, StrajaRuntime.get().commissionerBootstrap()::status)));
        commissioner.then(Commands.literal("select")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().commissionerBootstrap()
                                .select(p, target(c, "player"))))));
        root.then(adminOnly(commissioner));

        // inbox communication
        for (String op : new String[]{"report", "message", "request"}) {
            var command = Commands.literal(op)
                    .then(Commands.argument("text", StringArgumentType.greedyString())
                            .executes(c -> player(c, p -> inboxOp(c, p, op))));
            root.then(adminOnly(command));
        }
        root.then(adminOnly(Commands.literal("inbox").executes(StrajaCommands::inbox)));

        // missions
        root.then(missionNode());

        // custody / restraints
        root.then(cuffsNode());

        // prison
        root.then(prisonNode());
        root.then(deskNode());
        root.then(campNode());

        // civic: fines, complaints, rooms, archive
        root.then(fineNode());
        root.then(complaintNode());
        root.then(roomNode());
        root.then(archiveNode());
        root.then(identityCardNode());
        // #246 artifact registry — licensed professions + serial cross-checks
        root.then(inspectorNode());
        root.then(transporterNode());
        root.then(artifactNode());
        root.then(licenseNode());
        root.then(bookNode());
        // #248 officer-parity: manual document inspection — perm-0 root, the
        // use case refuses anyone who is not an on-duty officer.
        // INST-2 body search: a consented inventory check, open to
        // anyone; the target's Accept/Refuse links carry the consent.
        var frisk = Commands.literal("frisk")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> player(c, requester -> {
                            var runtime = StrajaRuntime.get();
                            if (runtime == null) return;
                            var target = target(c, "player");
                            if (target == null) {
                                requester.refuse("straja.cmd.unknown_target",
                                        "straja.remedy.fix_retry");
                                return;
                            }
                            runtime.frisks().request(requester, target);
                        })))
                .then(Commands.literal("accept")
                        .executes(c -> player(c, target ->
                                StrajaRuntime.get().frisks().acceptLatest(target))))
                .then(Commands.literal("decline")
                        .executes(c -> player(c, target ->
                                StrajaRuntime.get().frisks().declineLatest(target))));
        root.then(frisk);

        // COR-1: accuse a corrupt guard; the money trail decides.
        // String arg (not EntityArgument) — a logged-off guard stays reportable.
        var denounce = Commands.literal("denounce")
                .then(Commands.argument("suspect", StringArgumentType.word())
                        .executes(c -> player(c, reporter -> {
                            var runtime = StrajaRuntime.get();
                            if (runtime == null) return;
                            runtime.corruptions().denunt(reporter,
                                    StringArgumentType.getString(c, "suspect"));
                        })));
        root.then(denounce);

        root.then(Commands.literal("inspect")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> player(c, officer -> {
                            var runtime = StrajaRuntime.get();
                            if (runtime == null) return;
                            var traveler = target(c, "player");
                            if (traveler == null) {
                                officer.refuse("straja.cmd.player_offline",
                                        "straja.remedy.fix_retry");
                                return;
                            }
                            runtime.forgeryDetection().officerInspect(
                                    officer, traveler, runtime.seizure(), runtime.bolos());
                        }))));

        // migration from the legacy KubeJS world (console-usable, OP 4 only)
        root.then(migrateNode());

        // §25 emergency system — usable by the Comisar and op/console; the
        // use case performs the authority check.
        root.then(emergencyNode());

        // npc admin
        root.then(NpcCommands.build());

        // debug + test (gated)
        root.then(DebugCommands.build());
        root.then(TestCommands.build());

        root.then(Commands.literal("ajutor").executes(AdminCommandHelp::showRoot));
        CommandPermissions.ROMANIAN_NAMES.forEach((name, english) -> root.then(romanianName(root, name, english)));
        return root;
    }

    /** A second name for a command, with the same arguments, checks and actions. */
    private static ArgumentBuilder<CommandSourceStack, ?> romanianName(
            LiteralArgumentBuilder<CommandSourceStack> root, String name, String english) {
        var command = root.getArguments().stream()
                .filter(node -> node.getName().equals(english)).findFirst().orElseThrow();
        var alias = Commands.literal(name).requires(command.getRequirement()).executes(command.getCommand());
        command.getChildren().forEach(alias::then);
        return alias;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> npcActionNode() {
        return Commands.literal("npc-action")
                .then(Commands.argument("token", StringArgumentType.word())
                        .executes(StrajaCommands::npcAction));
    }

    /**
     * {@code /straja migrate <worldPath>} — reads kubejs_persistent_data.nbt and
     * playerdata/*.dat under the given world directory and merges them into the
     * native stores. Idempotent; reports per-store counts.
     */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> migrateNode() {
        var node = adminOnly(Commands.literal("migrate"));
        node.then(Commands.argument("worldPath", StringArgumentType.greedyString())
                .executes(c -> {
                    var source = c.getSource();
                    var runtime = StrajaRuntime.get();
                    if (runtime == null) { source.sendFailure(refusal("straja.cmd.runtime_down", "straja.remedy.wait")); return 0; }
                    java.nio.file.Path world = java.nio.file.Path.of(
                            StringArgumentType.getString(c, "worldPath"));
                    int totalErrors = 0;
                    try {
                        var serverFile = world.resolve("kubejs_persistent_data.nbt");
                        if (java.nio.file.Files.exists(serverFile)) {
                            var report = runtime.migration().migrateServer(
                                    com.dwurdy.straja.adapter.out.migration.KubeJsNbtReader.readStrings(serverFile));
                            report.lines().forEach(l -> source.sendSystemMessage(Component.literal(l)));
                            totalErrors += report.errors();
                        } else {
                            source.sendFailure(refusal("straja.cmd.missing_dep", "straja.remedy.fix_retry", serverFile));
                        }
                        var playerDir = world.resolve("playerdata");
                        if (java.nio.file.Files.isDirectory(playerDir)) {
                            try (var stream = java.nio.file.Files.list(playerDir)) {
                                for (var file : stream.filter(f -> f.toString().endsWith(".dat")).toList()) {
                                    try {
                                        java.util.UUID uuid = java.util.UUID.fromString(
                                                file.getFileName().toString().replace(".dat", ""));
                                        var report = runtime.migration().migratePlayer(uuid,
                                                com.dwurdy.straja.adapter.out.migration.KubeJsNbtReader.readStrings(file));
                                        report.lines().forEach(l -> source.sendSystemMessage(Component.literal(l)));
                                        totalErrors += report.errors();
                                    } catch (IllegalArgumentException skip) {
                                        // non-uuid .dat file — ignore
                                    }
                                }
                            }
                        }
                        source.sendSystemMessage(Component.literal(
                                totalErrors == 0 ? Tr.t("Migration complete.") : Tr.t("Migration finished with %s errors; see the audit log.", totalErrors)));
                        return totalErrors == 0 ? 1 : 0;
                    } catch (java.io.IOException e) {
                        source.sendFailure(refusal("straja.cmd.migration_failed", "straja.remedy.retry", e.getMessage()));
                        return 0;
                    }
                }));
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> missionNode() {
        var node = adminOnly(Commands.literal("mission"));
        node.executes(c -> player(c, p -> StrajaRuntime.get().missions().list(p)));
        node.then(Commands.literal("list").executes(c -> player(c, p -> StrajaRuntime.get().missions().list(p))));
        node.then(Commands.literal("board").executes(c -> player(c, p -> StrajaRuntime.get().missionBoard()
                .togglePick(p, com.dwurdy.straja.application.service.MissionBoardService.BOARD))));
        for (String deposit : new String[]{"deposit", "depozit"}) {
            node.then(Commands.literal(deposit).executes(c -> player(c, p -> StrajaRuntime.get().missionBoard()
                    .togglePick(p, com.dwurdy.straja.application.service.MissionBoardService.DEPOSIT))));
        }
        node.then(Commands.literal("carnet").executes(c -> player(c, StrajaRuntime.get().missions()::giveCarnet)));

        // quick/secretary create
        node.then(Commands.literal("create")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("minutes", IntegerArgumentType.integer())
                                .then(Commands.argument("reward", IntegerArgumentType.integer(0))
                                        .then(Commands.argument("objective", StringArgumentType.greedyString())
                                                .executes(c -> player(c, p -> {
                                                    var target = target(c, "player");
                                                    StrajaRuntime.get().missions().createMission(p, target,
                                                            IntegerArgumentType.getInteger(c, "minutes"),
                                                            StringArgumentType.getString(c, "objective"),
                                                            IntegerArgumentType.getInteger(c, "reward"));
                                                })))))));

        // carnet draft flow
        var draft = Commands.literal("draft");
        draft.then(Commands.literal("status").executes(c -> player(c, StrajaRuntime.get().missions()::draftStatus)));
        draft.then(Commands.literal("write")
                .then(Commands.argument("minutes", IntegerArgumentType.integer())
                        // A vanilla unquoted path name keeps the colon in YYYY-MM-DDTHH:MM
                        // and stops at the space before the reward. parseStart validates the date.
                        .then(Commands.argument("start", NbtPathArgument.nbtPath())
                                .then(Commands.argument("reward", IntegerArgumentType.integer(0))
                                        .then(Commands.argument("objective", StringArgumentType.greedyString())
                                                .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                                        .draftWrite(p, IntegerArgumentType.getInteger(c, "minutes"),
                                                                NbtPathArgument.getPath(c, "start").toString(),
                                                                IntegerArgumentType.getInteger(c, "reward"),
                                                                -1,
                                                                StringArgumentType.getString(c, "objective")))))))));
        draft.then(Commands.literal("scope")
                .then(Commands.argument("rank", StringArgumentType.word())
                        .then(Commands.argument("max", IntegerArgumentType.integer(1))
                                .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                        .draftScope(p, StringArgumentType.getString(c, "rank"),
                                                IntegerArgumentType.getInteger(c, "max"), (Boolean) null)))
                                .then(Commands.argument("open", StringArgumentType.word())
                                        .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                                .draftScope(p, StringArgumentType.getString(c, "rank"),
                                                        IntegerArgumentType.getInteger(c, "max"),
                                                        "da".equalsIgnoreCase(StringArgumentType.getString(c, "open"))
                                                                || "true".equalsIgnoreCase(StringArgumentType.getString(c, "open")))))))));
        draft.then(Commands.literal("sign").executes(c -> player(c, StrajaRuntime.get().missions()::draftSign)));
        draft.then(Commands.literal("package").executes(c -> player(c, StrajaRuntime.get().missions()::draftPackage)));
        draft.then(Commands.literal("from")
                .then(Commands.argument("template", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                .draftFromTemplate(p, StringArgumentType.getString(c, "template"))))));
        draft.then(Commands.literal("adjust")
                .then(Commands.argument("hours", StringArgumentType.word())
                        .then(Commands.argument("risk", StringArgumentType.word())
                                .then(Commands.argument("reward", StringArgumentType.word())
                                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                                .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                                        .draftAdjust(p, StringArgumentType.getString(c, "hours"),
                                                                StringArgumentType.getString(c, "risk"),
                                                                StringArgumentType.getString(c, "reward"),
                                                                StringArgumentType.getString(c, "reason"))))
                                        .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                                .draftAdjust(p, StringArgumentType.getString(c, "hours"),
                                                        StringArgumentType.getString(c, "risk"),
                                                        StringArgumentType.getString(c, "reward"), ""))))))));
        node.then(draft);

        // §13 templates — issuer preview + commissioner administration
        node.then(Commands.literal("templates")
                .executes(c -> player(c, StrajaRuntime.get().missions()::templateList)));
        var template = Commands.literal("template");
        template.then(Commands.literal("list")
                .executes(c -> player(c, StrajaRuntime.get().missions()::templateListAll)));
        template.then(Commands.literal("create")
                .then(Commands.argument("name", StringArgumentType.word())
                        .then(Commands.argument("minrank", IntegerArgumentType.integer(1, 4))
                                .then(Commands.argument("hours", DoubleArgumentType.doubleArg(0.0, 24.0))
                                        .then(Commands.argument("risk", DoubleArgumentType.doubleArg(0.0, 10.0))
                                                .then(Commands.argument("maxpaid", IntegerArgumentType.integer(1))
                                                        .then(Commands.argument("deadline", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("patrol", BoolArgumentType.bool())
                                                                        .then(Commands.argument("objective", StringArgumentType.greedyString())
                                                                                .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                                                                        .templateCreate(p,
                                                                                                StringArgumentType.getString(c, "name"),
                                                                                                IntegerArgumentType.getInteger(c, "minrank"),
                                                                                                DoubleArgumentType.getDouble(c, "hours"),
                                                                                                DoubleArgumentType.getDouble(c, "risk"),
                                                                                                IntegerArgumentType.getInteger(c, "maxpaid"),
                                                                                                IntegerArgumentType.getInteger(c, "deadline"),
                                                                                                StringArgumentType.getString(c, "objective"),
                                                                                                BoolArgumentType.getBool(c, "patrol")))))))))))));
        template.then(Commands.literal("set")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("field", StringArgumentType.word())
                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                        .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                                .templateSet(p, StringArgumentType.getString(c, "id"),
                                                        StringArgumentType.getString(c, "field"),
                                                        StringArgumentType.getString(c, "value"))))))));
        template.then(Commands.literal("duplicate")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                .templateDuplicate(p, StringArgumentType.getString(c, "id"))))));
        template.then(Commands.literal("enable")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                .templateSetEnabled(p, StringArgumentType.getString(c, "id"), true)))));
        template.then(Commands.literal("disable")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                .templateSetEnabled(p, StringArgumentType.getString(c, "id"), false)))));
        node.then(template);

        node.then(Commands.literal("give")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                .give(p, target(c, "player"))))));
        node.then(Commands.literal("invite")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                        .invite(p, StringArgumentType.getString(c, "id"),
                                                target(c, "player")))))));

        node.then(Commands.literal("resend")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().missions()
                                .resendPackage(p, StringArgumentType.getString(c, "id"))))));

        // participant lifecycle — id, optional trailing argument
        for (String op : new String[]{"join", "accept", "decline", "fail", "report", "complete",
                "claim", "recover"}) {
            var action = Commands.argument("id", StringArgumentType.word())
                    .executes(c -> player(c, p -> missionOp(c, p, op, null)));
            var builder = Commands.literal(op).then(action);
            if (Set.of("fail", "report").contains(op)) {
                builder = Commands.literal(op).then(action)
                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                .executes(c -> player(c, p -> missionOp(c, p, op,
                                        StringArgumentType.getString(c, "reason")))));
            }
            node.then(builder);
        }
        addV2MissionCommands(node);
        return node;
    }

    private static void missionOp(CommandContext<CommandSourceStack> ctx, PlayerGateway player,
                                  String op, String extra) {
        var missions = StrajaRuntime.get().missions();
        String id = StringArgumentType.getString(ctx, "id");
        switch (op) {
            case "join" -> missions.join(player, id);
            case "accept" -> missions.accept(player, id);
            case "decline" -> missions.decline(player, id);
            case "fail" -> missions.fail(player, id, extra);
            case "report" -> missions.report(player, id, extra);
            case "complete" -> missions.complete(player, id);
            case "claim" -> missions.claimReward(player, id);
            case "recover" -> missions.recoverReward(player, id);
            default -> {}
        }
    }

    private static int missionHelp(CommandContext<CommandSourceStack> ctx) {
        String[] lines = {
                Tr.t("/straja mission [list] | carnet | create <player> <min> <reward> <objective>"),
                Tr.t("/straja mission draft write <min> <start|now> <reward> <objective> | scope <rank> "
                        + "<max> | status | sign | package"),
                Tr.t("/straja mission give <player> | invite <id> <player> | resend <id>"),
                Tr.t("/straja mission board | deposit; pick the chest that becomes a mission board or a "
                        + "deposit"),
                Tr.t("Counted objective: [kill zombie 10] | [fetch bread 32] | [player <name> 1], then "
                        + "the text"),
                "/straja mission join|accept|decline|fail|report|complete|claim|recover <id> [text]"
        };
        for (String line : lines) ctx.getSource().sendSystemMessage(Component.literal(line));
        return 1;
    }

    /** §25: OP 3 at the command boundary; Comisar authority remains in service. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> emergencyNode() {
        var node = adminOnly(Commands.literal("emergency"));
        node.then(Commands.literal("alert")
                .then(Commands.argument("message", StringArgumentType.greedyString())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().emergencyRoleplay()
                                .alert(p, StringArgumentType.getString(c, "message"))))));
        node.then(Commands.literal("clear")
                .executes(c -> adminActor(c, StrajaRuntime.get().emergencyRoleplay()::clearUrgency)));
        node.then(Commands.literal("start")
                .executes(c -> adminActor(c, p -> StrajaRuntime.get().emergencyRoleplay()
                        .start(p, null, null, null)))
                .then(Commands.argument("multiplier", DoubleArgumentType.doubleArg(1.0))
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().emergencyRoleplay()
                                .start(p, DoubleArgumentType.getDouble(c, "multiplier"), null, null)))
                        .then(Commands.argument("rounds", IntegerArgumentType.integer(1))
                                .executes(c -> adminActor(c, p -> StrajaRuntime.get().emergencyRoleplay()
                                        .start(p, DoubleArgumentType.getDouble(c, "multiplier"),
                                                IntegerArgumentType.getInteger(c, "rounds"), null)))
                                .then(Commands.argument("reason", StringArgumentType.greedyString())
                                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().emergencyRoleplay()
                                                .start(p, DoubleArgumentType.getDouble(c, "multiplier"),
                                                        IntegerArgumentType.getInteger(c, "rounds"),
                                                        StringArgumentType.getString(c, "reason"))))))));
        node.then(Commands.literal("end")
                .executes(c -> adminActor(c, StrajaRuntime.get().emergencyRoleplay()::end)));
        node.then(Commands.literal("status")
                .executes(c -> adminActor(c, StrajaRuntime.get().emergencyRoleplay()::status)));
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> cuffsNode() {
        var node = adminOnly(Commands.literal("cuffs"));
        node.executes(c -> player(c, p -> StrajaRuntime.get().custody().cuffStatus(p)));
        node.then(Commands.literal("status").executes(c -> player(c, StrajaRuntime.get().custody()::cuffStatus)));
        node.then(Commands.literal("downed").executes(c -> player(c, StrajaRuntime.get().custody()::downedStatus)));
        node.then(Commands.literal("item").executes(c -> player(c, StrajaRuntime.get().custody()::giveCuffs)));
        node.then(Commands.literal("request")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> player(c, p -> StrajaRuntime.get().custody()
                                .requestCuffs(p, target(c, "player"))))));
        node.then(Commands.literal("surrender")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> player(c, p -> StrajaRuntime.get().custody()
                                .requestSurrender(p, target(c, "player"))))));
        node.then(Commands.literal("release")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> player(c, p -> StrajaRuntime.get().custody()
                                .release(p, target(c, "player"))))));
        node.then(Commands.literal("emergency")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> player(c, p -> StrajaRuntime.get().custody()
                                .emergencyRelease(p, target(c, "player"))))));
        // M4 escort: direct cuff/uncuff without the item ceremony.
        node.then(Commands.literal("cuff")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> player(c, p -> StrajaRuntime.get().custody()
                                .applyCuffsDirect(p, target(c, "player"), "command").ok()))));
        node.then(Commands.literal("uncuff")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> player(c, p -> StrajaRuntime.get().custody()
                                .emergencyRelease(p, target(c, "player"))))));
        node.then(Commands.literal("sack-remove")
                .executes(c -> player(c, StrajaRuntime.get().custody()::removeHeadSack)));
        for (String op : new String[]{"accept", "refuse"}) {
            node.then(Commands.literal(op)
                    .then(Commands.argument("id", StringArgumentType.word())
                            .executes(c -> player(c, p -> {
                                var custody = StrajaRuntime.get().custody();
                                if ("accept".equals(op)) custody.accept(p, StringArgumentType.getString(c, "id"));
                                else custody.refuse(p, StringArgumentType.getString(c, "id"));
                            }))));
        }
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> prisonNode() {
        var node = adminOnly(Commands.literal("prison"));
        node.executes(c -> player(c, p -> StrajaRuntime.get().prison().status(p)));
        node.then(Commands.literal("status").executes(c -> player(c, StrajaRuntime.get().prison()::status)));
        node.then(Commands.literal("cells").executes(c -> player(c, StrajaRuntime.get().prison()::listCells)));
        node.then(Commands.literal("arrest")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("days", IntegerArgumentType.integer(1))
                                .executes(c -> {
                                    var actor = actor(c);
                                    var runtime = StrajaRuntime.get();
                                    // The console and RCON are the server owner; players need the rank.
                                    if (c.getSource().getPlayer() != null
                                            && !runtime.players().isCommissioner(actor)
                                            && !runtime.players().hasCapability(actor,
                                                    com.dwurdy.straja.domain.model.Capability.EXECUTE_ARRESTS)) {
                                        c.getSource().sendFailure(refusal("straja.cmd.arrest_rank", "straja.remedy.duty"));
                                        return 0;
                                    }
                                    var t = target(c, "player");
                                    if (t == null) {
                                        c.getSource().sendFailure(refusal("straja.cmd.offline", "straja.remedy.retry"));
                                        return 0;
                                    }
                                    var s = runtime.prison().arrest(t, null,
                                            IntegerArgumentType.getInteger(c, "days"), actor, null);
                                    if (s == null) return 0;
                                    c.getSource().sendSystemMessage(Component.literal(
                                            Tr.t("Sentence %s (%s).", s.id, s.status)));
                                    return 1;
                                }))));
        node.then(Commands.literal("release")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            var actor = actor(c);
                            var runtime = StrajaRuntime.get();
                            var t = target(c, "player");
                            if (t == null) {
                                c.getSource().sendFailure(refusal("straja.cmd.offline", "straja.remedy.retry"));
                                return 0;
                            }
                            return runtime.prison().release(actor, t, "command") ? 1 : 0;
                        }))
                // Offline release: name/UUID resolves the sentence directly;
                // locker belongings are parked for the next login.
                .then(Commands.argument("name", StringArgumentType.word())
                        .executes(c -> StrajaRuntime.get().prison().releaseById(actor(c),
                                StringArgumentType.getString(c, "name")) ? 1 : 0)));
        node.then(Commands.literal("cell")
                .then(Commands.literal("remove")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(c -> player(c, p -> StrajaRuntime.get().prison()
                                        .removeCell(p, StringArgumentType.getString(c, "id"))))))
                .then(Commands.literal("create")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("minX", IntegerArgumentType.integer())
                                        .then(Commands.argument("minY", IntegerArgumentType.integer())
                                                .then(Commands.argument("minZ", IntegerArgumentType.integer())
                                                        .then(Commands.argument("maxX", IntegerArgumentType.integer())
                                                                .then(Commands.argument("maxY", IntegerArgumentType.integer())
                                                                        .then(Commands.argument("maxZ", IntegerArgumentType.integer())
                                                                                .executes(c -> player(c, p -> StrajaRuntime.get().prison()
                                                                                        .createCell(p,
                                                                                                StringArgumentType.getString(c, "id"),
                                                                                                p.dimension(),
                                                                                                IntegerArgumentType.getInteger(c, "minX"),
                                                                                                IntegerArgumentType.getInteger(c, "minY"),
                                                                                                IntegerArgumentType.getInteger(c, "minZ"),
                                                                                                IntegerArgumentType.getInteger(c, "maxX"),
                                                                                                IntegerArgumentType.getInteger(c, "maxY"),
                                                                                                IntegerArgumentType.getInteger(c, "maxZ")))))))))))));
        // FUN-7: lock tiers — WEAK locks fall to the crowbar, STANDARD needs cutters.
        node.then(Commands.literal("locktier")
                .then(Commands.argument("cell", StringArgumentType.word())
                        .then(Commands.argument("tier", StringArgumentType.word())
                                .executes(c -> player(c, p -> StrajaRuntime.get().prison()
                                        .setCellLockTier(p, StringArgumentType.getString(c, "cell"),
                                                StringArgumentType.getString(c, "tier")))))));
        // M4: locker-pool administration — arm a pick, then click chests.
        node.then(Commands.literal("pick")
                .then(Commands.literal("locker")
                        .executes(c -> player(c, p -> StrajaRuntime.get().prison()
                                .setPickMode(p, "locker"))))
                .then(Commands.literal("off")
                        .executes(c -> player(c, p -> StrajaRuntime.get().prison()
                                .setPickMode(p, "off")))));
        node.then(Commands.literal("lockers")
                .executes(c -> player(c, p -> StrajaRuntime.get().prison().listLockers(p))));
        return node;
    }

    /**
     * LAW-005 merchant desks. Not adminOnly-wrapped: {@code sell} is the
     * player-facing trade surface (NPC buttons route here), while the setup
     * verbs authorize inside the service.
     */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> deskNode() {
        var node = Commands.literal("desk");
        node.then(Commands.literal("create")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("npc", StringArgumentType.word())
                                .executes(c -> StrajaRuntime.get().desks().createDesk(actor(c),
                                        StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "npc")) ? 1 : 0))));
        node.then(Commands.literal("remove")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> StrajaRuntime.get().desks().removeDesk(actor(c),
                                StringArgumentType.getString(c, "id")) ? 1 : 0)));
        node.then(Commands.literal("add-chest")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> StrajaRuntime.get().desks().setPickMode(actor(c),
                                StringArgumentType.getString(c, "id")) ? 1 : 0)));
        node.then(Commands.literal("pick")
                .then(Commands.literal("off")
                        .executes(c -> StrajaRuntime.get().desks().setPickMode(actor(c), "off") ? 1 : 0)));
        node.then(Commands.literal("set-price")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(itemArgument()
                                .then(Commands.argument("price", IntegerArgumentType.integer(0))
                                        .executes(c -> StrajaRuntime.get().desks().setPrice(actor(c),
                                                StringArgumentType.getString(c, "id"),
                                                ResourceLocationArgument.getId(c, "item").toString(),
                                                IntegerArgumentType.getInteger(c, "price")) ? 1 : 0)))));
        node.then(Commands.literal("labor")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.literal("on")
                                .executes(c -> StrajaRuntime.get().desks()
                                        .setCreditsLabor(actor(c), StringArgumentType.getString(c, "id"), true) ? 1 : 0))
                        .then(Commands.literal("off")
                                .executes(c -> StrajaRuntime.get().desks()
                                        .setCreditsLabor(actor(c), StringArgumentType.getString(c, "id"), false) ? 1 : 0))));
        node.then(Commands.literal("sell")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().desks()
                                .sell(p, StringArgumentType.getString(c, "id"), null, 0)))
                        .then(itemArgument()
                                .executes(c -> player(c, p -> StrajaRuntime.get().desks()
                                        .sell(p, StringArgumentType.getString(c, "id"),
                                                ResourceLocationArgument.getId(c, "item").toString(), 0)))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                        .executes(c -> player(c, p -> StrajaRuntime.get().desks()
                                                .sell(p, StringArgumentType.getString(c, "id"),
                                                        ResourceLocationArgument.getId(c, "item").toString(),
                                                        IntegerArgumentType.getInteger(c, "count"))))))));
        node.then(Commands.literal("ledger")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().desks()
                                .showLedger(p, StringArgumentType.getString(c, "id"), null)))
                        .then(Commands.argument("seller", StringArgumentType.word())
                                .executes(c -> player(c, p -> StrajaRuntime.get().desks()
                                        .showLedger(p, StringArgumentType.getString(c, "id"),
                                                StringArgumentType.getString(c, "seller")))))));
        node.then(Commands.literal("list").executes(c -> player(c, StrajaRuntime.get().desks()::listDesks)));
        // AT5 mine-camp profile: seeds the sell table from the camp's exit-gate
        // carry bans and flags the desk for penal labor credit.
        node.then(Commands.literal("quartermaster")
                .then(Commands.argument("campId", StringArgumentType.word())
                        .then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("price", IntegerArgumentType.integer(1))
                                        .executes(c -> StrajaRuntime.get().desks().setupQuartermaster(actor(c),
                                                StringArgumentType.getString(c, "campId"),
                                                StringArgumentType.getString(c, "id"),
                                                IntegerArgumentType.getInteger(c, "price")) ? 1 : 0)))));
        return node;
    }

    private static int badCampBounds(CommandContext<CommandSourceStack> c) {
        actor(c).refuse("straja.camp.bad_bounds", "straja.remedy.fix_retry");
        return 0;
    }

    /**
     * LAW-006 labor camps. Not adminOnly-wrapped: {@code status} is the
     * player-facing labor-account readout; setup verbs authorize inside the
     * service (commissioner) and {@code transfer} needs EXECUTE_ARRESTS.
     */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> campNode() {
        var node = Commands.literal("camp");
        node.executes(c -> player(c, p -> StrajaRuntime.get().laborCamps().status(p, "")));
        node.then(Commands.literal("register")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(StrajaCommands::badCampBounds)
                                .then(Commands.argument("corners", StringArgumentType.greedyString())
                                        .executes(c -> {
                                            var corners = CampCorners.split(StringArgumentType.getString(c, "corners"));
                                            if (corners == null) return badCampBounds(c);
                                            return StrajaRuntime.get().laborCamps().register(actor(c),
                                                    StringArgumentType.getString(c, "id"),
                                                    StringArgumentType.getString(c, "name"),
                                                    corners.min(), corners.max()) ? 1 : 0;
                                        })))));
        node.then(Commands.literal("link-desk")
                .then(Commands.argument("camp", StringArgumentType.word())
                        .then(Commands.argument("desk", StringArgumentType.word())
                                .executes(c -> StrajaRuntime.get().laborCamps().linkDesk(actor(c),
                                        StringArgumentType.getString(c, "camp"),
                                        StringArgumentType.getString(c, "desk")) ? 1 : 0))));
        node.then(Commands.literal("link-exit")
                .then(Commands.argument("camp", StringArgumentType.word())
                        .then(Commands.argument("site", StringArgumentType.word())
                                .executes(c -> StrajaRuntime.get().laborCamps().linkExit(actor(c),
                                        StringArgumentType.getString(c, "camp"),
                                        StringArgumentType.getString(c, "site")) ? 1 : 0))));
        node.then(Commands.literal("set-freedom-price")
                .then(Commands.argument("camp", StringArgumentType.word())
                        .then(Commands.argument("mode", StringArgumentType.word())
                                .executes(c -> StrajaRuntime.get().laborCamps().setFreedomPrice(actor(c),
                                        StringArgumentType.getString(c, "camp"),
                                        StringArgumentType.getString(c, "mode"), null) ? 1 : 0)
                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                        .executes(c -> StrajaRuntime.get().laborCamps().setFreedomPrice(actor(c),
                                                StringArgumentType.getString(c, "camp"),
                                                StringArgumentType.getString(c, "mode"),
                                                StringArgumentType.getString(c, "value")) ? 1 : 0)))));
        node.then(Commands.literal("spawn")
                .then(Commands.argument("camp", StringArgumentType.word())
                        .then(Commands.argument("kind", StringArgumentType.word())
                                .executes(c -> StrajaRuntime.get().laborCamps().setSpawn(actor(c),
                                        StringArgumentType.getString(c, "camp"),
                                        StringArgumentType.getString(c, "kind")) ? 1 : 0))));
        node.then(Commands.literal("unregister")
                .then(Commands.argument("camp", StringArgumentType.word())
                        .executes(c -> StrajaRuntime.get().laborCamps().unregister(actor(c),
                                StringArgumentType.getString(c, "camp")) ? 1 : 0)));
        node.then(Commands.literal("transfer")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("camp", StringArgumentType.word())
                                .executes(c -> {
                                    var t = target(c, "player");
                                    if (t == null) {
                                        c.getSource().sendFailure(refusal("straja.cmd.offline",
                                                "straja.remedy.retry"));
                                        return 0;
                                    }
                                    return StrajaRuntime.get().prison().transferToCamp(actor(c), t,
                                            StringArgumentType.getString(c, "camp")) ? 1 : 0;
                                }))));
        node.then(Commands.literal("status")
                .executes(c -> player(c, p -> StrajaRuntime.get().laborCamps().status(p, "")))
                .then(Commands.argument("player", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().laborCamps()
                                .status(p, StringArgumentType.getString(c, "player"))))));
        node.then(Commands.literal("list")
                .executes(c -> player(c, StrajaRuntime.get().laborCamps()::listCamps)));
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> fineNode() {
        var node = adminOnly(Commands.literal("fine"));
        node.then(Commands.literal("book").executes(c -> player(c, p -> {
            if (!StrajaRuntime.get().players().hasCapability(p, com.dwurdy.straja.domain.model.Capability.ISSUE_FINES)) {
                p.refuse("straja.cmd.fine_register_rank", "straja.remedy.reception");
                return;
            }
            p.give(com.dwurdy.straja.domain.model.ItemSpec.of("straja:fine_book", 1));
            p.tell(Tr.t("You received the Fine Book. It is reusable and never used up."));
        })));
        node.then(Commands.literal("write")
                .then(Commands.argument("player", StringArgumentType.word())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                .then(Commands.argument("law", StringArgumentType.word())
                                        .then(Commands.argument("description", StringArgumentType.greedyString())
                                                .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                                                        .writeDraft(p, find(c, "player"),
                                                                IntegerArgumentType.getInteger(c, "amount"),
                                                                StringArgumentType.getString(c, "law"),
                                                                StringArgumentType.getString(c, "description")))))))));
        node.then(Commands.literal("draft").executes(c -> player(c,
                p -> p.tell(StrajaRuntime.get().fines().draftText(p)))));
        node.then(Commands.literal("issue").then(Commands.argument("player", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().fines().issueFromDraft(p, find(c, "player"))))));
        node.then(Commands.literal("pay").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                        .pay(p, StringArgumentType.getString(c, "id"))))));
        node.then(Commands.literal("appeal").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                                .appeal(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "reason")))))));
        node.then(Commands.literal("appeals").executes(c -> player(c, StrajaRuntime.get().fines()::listAppeals)));
        node.then(Commands.literal("review").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("decision", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                                .reviewAppeal(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "decision"), null, null)))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                                        .reviewAppeal(p, StringArgumentType.getString(c, "id"),
                                                StringArgumentType.getString(c, "decision"),
                                                IntegerArgumentType.getInteger(c, "amount"), null)))
                                .then(Commands.argument("reason", StringArgumentType.greedyString())
                                        .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                                                .reviewAppeal(p, StringArgumentType.getString(c, "id"),
                                                        StringArgumentType.getString(c, "decision"),
                                                        IntegerArgumentType.getInteger(c, "amount"),
                                                        StringArgumentType.getString(c, "reason")))))))));
        node.then(Commands.literal("recover").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("decision", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                                .recoverPayment(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "decision")))))));
        node.then(Commands.literal("list").executes(c -> player(c, StrajaRuntime.get().fines()::listFines)));
        node.then(Commands.literal("tasks").executes(c -> player(c, StrajaRuntime.get().fines()::listTasks)));
        node.then(Commands.literal("accept").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                        .acceptTask(p, StringArgumentType.getString(c, "id"))))));
        node.then(Commands.literal("complete").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                        .completeTask(p, StringArgumentType.getString(c, "id"))))));
        node.then(Commands.literal("refuse").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                        .refusePayment(p, StringArgumentType.getString(c, "id"))))));
        node.then(Commands.literal("arrest").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                        .arrest(p, StringArgumentType.getString(c, "id"), null)))
                .then(Commands.argument("days", IntegerArgumentType.integer(1))
                        .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                                .arrest(p, StringArgumentType.getString(c, "id"),
                                        IntegerArgumentType.getInteger(c, "days")))))));
        node.then(Commands.literal("warrant").then(Commands.argument("player", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                                .issueHearingWarrant(p, find(c, "player"),
                                        StringArgumentType.getString(c, "reason")))))));
        node.then(Commands.literal("cancel").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().fines()
                        .cancelFine(p, StringArgumentType.getString(c, "id"))))));
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> complaintNode() {
        var node = adminOnly(Commands.literal("complaint"));
        node.then(Commands.literal("submit")
                .then(Commands.argument("accused", StringArgumentType.word())
                        .then(Commands.argument("category", StringArgumentType.word())
                                .then(Commands.argument("description", StringArgumentType.greedyString())
                                        .executes(c -> player(c, p -> StrajaRuntime.get().complaints()
                                                .submit(p, StringArgumentType.getString(c, "accused"),
                                                        StringArgumentType.getString(c, "category"),
                                                        StringArgumentType.getString(c, "description"))))))));
        node.then(Commands.literal("list").executes(c -> player(c, StrajaRuntime.get().complaints()::list)));
        for (String op : new String[]{"claim", "join", "leave"}) {
            node.then(Commands.literal(op).then(Commands.argument("id", StringArgumentType.word())
                    .executes(c -> player(c, p -> {
                        var complaints = StrajaRuntime.get().complaints();
                        String id = StringArgumentType.getString(c, "id");
                        switch (op) {
                            case "claim" -> complaints.claim(p, id);
                            case "join" -> complaints.join(p, id);
                            default -> complaints.leave(p, id);
                        }
                    }))));
        }
        node.then(Commands.literal("mobilize").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("player", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().complaints()
                                .mobilize(p, StringArgumentType.getString(c, "id"), find(c, "player")))))));
        node.then(Commands.literal("report").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().complaints()
                                .report(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "text")))))));
        node.then(Commands.literal("confirm").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().complaints()
                        .complainantDecision(p, StringArgumentType.getString(c, "id"), "confirm", null)))));
        node.then(Commands.literal("withdraw").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().complaints()
                                .complainantDecision(p, StringArgumentType.getString(c, "id"), "withdraw",
                                        StringArgumentType.getString(c, "reason")))))));
        node.then(Commands.literal("review").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("decision", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().complaints()
                                .review(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "decision"), null)))
                        .then(Commands.argument("reward", IntegerArgumentType.integer(0))
                                .executes(c -> player(c, p -> StrajaRuntime.get().complaints()
                                        .review(p, StringArgumentType.getString(c, "id"),
                                                StringArgumentType.getString(c, "decision"),
                                                IntegerArgumentType.getInteger(c, "reward"))))))));
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> roomNode() {
        var node = adminOnly(Commands.literal("room"));
        node.executes(c -> player(c, p -> StrajaRuntime.get().rooms().status(p)));
        node.then(Commands.literal("status").executes(c -> player(c, StrajaRuntime.get().rooms()::status)));
        node.then(Commands.literal("list").executes(c -> player(c, StrajaRuntime.get().rooms()::list)));
        node.then(Commands.literal("create")
                .executes(c -> player(c, p -> StrajaRuntime.get().rooms().discover(p, null)))
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().rooms()
                                .discover(p, StringArgumentType.getString(c, "id"))))));
        node.then(Commands.literal("assign").executes(c -> player(c, p -> {
            String result = StrajaRuntime.get().rooms().assignAutomatically(p);
            switch (result.split(":")[0]) {
                case "ASSIGNED" ->
                        p.tell(Tr.t("Room %s was assigned to you.", result.substring(9)));
                case "WAITING" ->
                        p.refuse("straja.room.no_free", "straja.remedy.wait",
                                result.substring(8));
                case "ALREADY_ASSIGNED" ->
                        p.refuse("straja.room.already", "straja.remedy.fix_retry");
                case "NOT_ELIGIBLE" ->
                        p.refuse("straja.room.not_eligible", "straja.remedy.ask_commissioner");
                default ->
                        p.refuse("straja.room.none_configured", "straja.remedy.ask_commissioner");
            }
        })));
        node.then(Commands.literal("release").executes(c -> player(c, p -> {
            if (StrajaRuntime.get().rooms().releaseFor(p)) {
                p.tell(Tr.t("The room was freed."));
            } else {
                p.refuse("straja.room.no_room", "straja.remedy.fix_retry");
            }
        })));
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> archiveNode() {
        var node = adminOnly(Commands.literal("archive"));
        node.then(Commands.literal("role").then(Commands.argument("player", StringArgumentType.word())
                .then(Commands.argument("enabled", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                .grantArchivist(p, find(c, "player"),
                                        List.of("on", "true", "da", "yes").contains(
                                                StringArgumentType.getString(c, "enabled").toLowerCase(java.util.Locale.ROOT))))))));
        node.then(Commands.literal("list").executes(c -> player(c, StrajaRuntime.get().archive()::listFolders)));
        var folder = Commands.literal("folder");
        folder.then(Commands.literal("create")
                .then(Commands.argument("title", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                .createFolder(p, StringArgumentType.getString(c, "title"), null)))));
        folder.then(Commands.literal("read").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                        .readFolder(p, StringArgumentType.getString(c, "id"))))));
        folder.then(Commands.literal("close").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                        .folderStatus(p, StringArgumentType.getString(c, "id"), "CLOSED")))));
        folder.then(Commands.literal("open").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                        .folderStatus(p, StringArgumentType.getString(c, "id"), "OPEN")))));
        node.then(folder);
        var sheet = Commands.literal("sheet");
        sheet.then(Commands.literal("new").then(Commands.argument("folder", StringArgumentType.word())
                .then(Commands.argument("type", StringArgumentType.word())
                        .then(Commands.argument("title", StringArgumentType.greedyString())
                                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                        .newSheet(p, StringArgumentType.getString(c, "folder"),
                                                StringArgumentType.getString(c, "type"),
                                                StringArgumentType.getString(c, "title"))))))));
        sheet.then(Commands.literal("edit").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("content", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                .editSheet(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "content")))))));
        sheet.then(Commands.literal("recipients").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("names", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                .setRecipients(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "names")))))));
        sheet.then(Commands.literal("submit").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                        .submitSheet(p, StringArgumentType.getString(c, "id"))))));
        sheet.then(Commands.literal("read").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                        .readSheet(p, StringArgumentType.getString(c, "id"))))));
        sheet.then(Commands.literal("list").then(Commands.argument("folder", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                        .listSheets(p, StringArgumentType.getString(c, "folder"))))));
        sheet.then(Commands.literal("sign").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                        .signSheet(p, StringArgumentType.getString(c, "id"), null)))
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                .signSheet(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "reason")))))));
        sheet.then(Commands.literal("revoke").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                        .revokeSheet(p, StringArgumentType.getString(c, "id"))))));
        sheet.then(Commands.literal("copy").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("count", IntegerArgumentType.integer(1))
                        .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                .copySheet(p, StringArgumentType.getString(c, "id"),
                                        IntegerArgumentType.getInteger(c, "count"), null)))
                        .then(Commands.argument("targets", StringArgumentType.greedyString())
                                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                        .copySheet(p, StringArgumentType.getString(c, "id"),
                                                IntegerArgumentType.getInteger(c, "count"),
                                                StringArgumentType.getString(c, "targets"))))))));
        sheet.then(Commands.literal("pack").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("target", StringArgumentType.word())
                        .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                .packEnvelope(p, StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "target")))))));
        node.then(sheet);
        var catalog = Commands.literal("catalog");
        catalog.then(Commands.literal("add").then(Commands.argument("folder", StringArgumentType.word())
                .then(Commands.argument("alias", StringArgumentType.greedyString())
                        .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                                .catalogAdd(p, StringArgumentType.getString(c, "folder"),
                                        StringArgumentType.getString(c, "alias")))))));
        catalog.then(Commands.literal("list").then(Commands.argument("folder", StringArgumentType.word())
                .executes(c -> player(c, p -> StrajaRuntime.get().archive()
                        .catalogList(p, StringArgumentType.getString(c, "folder"))))));
        node.then(catalog);
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> identityCardNode() {
        var node = adminOnly(Commands.literal("identity"));
        node.then(Commands.literal("list")
                .executes(c -> adminActor(c, StrajaRuntime.get().identityCards()::list)));
        node.then(Commands.literal("issue")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().identityCards()
                                .issue(p, target(c, "player"))))));
        node.then(Commands.literal("forge")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().identityCards()
                                .forge(p, target(c, "player"))))
                        .then(Commands.argument("tier", StringArgumentType.word())
                                .executes(c -> adminActor(c, p -> {
                                    var tier = com.dwurdy.straja.domain.model.ForgeryTier
                                            .parse(StringArgumentType.getString(c, "tier"));
                                    if (tier == null) {
                                        p.refuse("straja.forge.tier_invalid", "straja.remedy.fix_retry");
                                        return;
                                    }
                                    StrajaRuntime.get().identityCards()
                                            .forge(p, target(c, "player"), tier);
                                })))));
        node.then(Commands.literal("revoke")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                .executes(c -> adminActor(c, p -> StrajaRuntime.get().identityCards()
                                        .revoke(p, StringArgumentType.getString(c, "id"),
                                                StringArgumentType.getString(c, "reason")))))));
        return node;
    }

    // #246 licensed professions: grant/revoke/list need OP 3; status/seal are
    // player-facing verbs the service gates on the license itself.
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> inspectorNode() {
        var node = Commands.literal("inspector");
        var grants = Commands.literal("grant")
                .requires(CommandAccess.of("inspector grant"));
        grants.then(Commands.argument("player", EntityArgument.player())
                .executes(c -> adminActor(c, p -> StrajaRuntime.get().artifactRegistry()
                        .grantLicense(p, target(c, "player"), "INSPECTOR"))));
        var revokes = Commands.literal("revoke")
                .requires(CommandAccess.of("inspector revoke"));
        revokes.then(Commands.argument("player", EntityArgument.player())
                .executes(c -> adminActor(c, p -> StrajaRuntime.get().artifactRegistry()
                        .revokeLicense(p, target(c, "player"), "INSPECTOR"))));
        node.then(grants).then(revokes);
        node.then(Commands.literal("list")
                .requires(CommandAccess.of("inspector list"))
                .executes(c -> adminActor(c, p -> StrajaRuntime.get().artifactRegistry()
                        .listLicenses(p))));
        node.then(Commands.literal("status")
                .executes(c -> player(c, StrajaRuntime.get().artifactRegistry()::ownLicenses)));
        // #246 — the M1-usable authentic-mark path: a licensed inspector (or an
        // admin staging) registers the artifact held in their main hand, for
        // themselves or a client. The anvil strike becomes the verb in M2.
        var register = Commands.literal("register")
                .executes(c -> player(c, p -> registerHeld(p, p)));
        register.then(Commands.argument("player", EntityArgument.player())
                .executes(c -> player(c, p -> registerHeld(p, target(c, "player")))));
        node.then(register);
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> transporterNode() {
        var node = Commands.literal("transporter");
        var grants = Commands.literal("grant")
                .requires(CommandAccess.of("transporter grant"));
        grants.then(Commands.argument("player", EntityArgument.player())
                .executes(c -> adminActor(c, p -> StrajaRuntime.get().artifactRegistry()
                        .grantLicense(p, target(c, "player"), "TRANSPORTER"))));
        var revokes = Commands.literal("revoke")
                .requires(CommandAccess.of("transporter revoke"));
        revokes.then(Commands.argument("player", EntityArgument.player())
                .executes(c -> adminActor(c, p -> StrajaRuntime.get().artifactRegistry()
                        .revokeLicense(p, target(c, "player"), "TRANSPORTER"))));
        node.then(grants).then(revokes);
        node.then(Commands.literal("list")
                .requires(CommandAccess.of("transporter list"))
                .executes(c -> adminActor(c, p -> StrajaRuntime.get().artifactRegistry()
                        .listLicenses(p))));
        node.then(Commands.literal("status")
                .executes(c -> player(c, StrajaRuntime.get().artifactRegistry()::ownLicenses)));
        node.then(Commands.literal("seal")
                .executes(c -> player(c, p -> StrajaRuntime.get().artifactRegistry()
                        .sealHeld(p))));
        node.then(Commands.literal("unseal")
                .executes(c -> player(c, p -> StrajaRuntime.get().artifactRegistry()
                        .unsealHeld(p))));
        return node;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> artifactNode() {
        var node = adminOnly(Commands.literal("artifact"));
        node.then(Commands.literal("check")
                .then(Commands.argument("serial", StringArgumentType.greedyString())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().artifactRegistry()
                                .info(p, StringArgumentType.getString(c, "serial"))))));
        node.then(Commands.literal("revoke")
                .then(Commands.argument("serial", StringArgumentType.greedyString())
                        .executes(c -> adminActor(c, p -> StrajaRuntime.get().artifactRegistry()
                                .revokeArtifact(p, StringArgumentType.getString(c, "serial"))))));
        return node;
    }

    private static void registerHeld(PlayerGateway actor, PlayerGateway holder) {
        StrajaRuntime.get().artifactRegistry().registerHeld(actor, holder);
    }

    /**
     * #248 — the patrol book: admin issues today's anti-forgery guide. The
     * edition is stamped with the world-day, so yesterday's copies go stale
     * rather than silently updating; a same-day reissue is refused.
     */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> bookNode() {
        var node = adminOnly(Commands.literal("book"));
        node.then(Commands.literal("give")
                .executes(c -> givePatrolBook(c, c.getSource().getPlayer()))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> givePatrolBook(c,
                                EntityArgument.getPlayer(c, "player")))));
        return node;
    }

    private static int givePatrolBook(CommandContext<CommandSourceStack> ctx,
                                      ServerPlayer target) {
        var runtime = runtime(ctx.getSource());
        if (runtime == null) return 0;
        if (target == null) {
            ctx.getSource().sendFailure(refusal(
                    "straja.cmd.player_only", "straja.remedy.fix_retry"));
            return 0;
        }
        long day = ctx.getSource().getLevel().getDayTime() / 24000L;
        if (!com.dwurdy.straja.adapter.out.minecraft.PatrolBookSurface.issue(
                target, runtime.patrolGuide(), day)) {
            ctx.getSource().sendFailure(refusal(
                    "straja.book.already_issued", "straja.remedy.wait", day));
            return 0;
        }
        ctx.getSource().sendSystemMessage(Component.literal(
                Tr.t("Patrol guide (edition %s) issued to %s.", day,
                        target.getGameProfile().getName())));
        return 1;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> licenseNode() {
        return Commands.literal("license")
                .executes(c -> player(c, StrajaRuntime.get().artifactRegistry()::ownLicenses));
    }

    /** Resolves a player by name/uuid through the query port (includes test virtuals). */
    private static PlayerGateway find(CommandContext<CommandSourceStack> ctx, String name) {
        String wanted = StringArgumentType.getString(ctx, name);
        return StrajaRuntime.get().playerQueries().findPlayer(wanted);
    }

    // ------------------------------------------------------------ plumbing

    static StrajaRuntime runtime(CommandSourceStack source) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null) source.sendFailure(refusal("straja.cmd.runtime_down", "straja.remedy.wait"));
        return runtime;
    }

    private static PlayerGateway actor(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        return player != null ? gateway(ctx, player) : new ConsolePlayerGateway(ctx.getSource());
    }

    private static PlayerGateway target(CommandContext<CommandSourceStack> ctx, String name) {
        try {
            ServerPlayer player = EntityArgument.getPlayer(ctx, name);
            return new MinecraftPlayerGateway(ctx.getSource().getServer(), player.getUUID());
        } catch (CommandSyntaxException error) {
            return null;
        }
    }

    private static int bountyPost(CommandContext<CommandSourceStack> ctx, String reason) {
        ServerPlayer issuerPlayer = ctx.getSource().getPlayer();
        if (issuerPlayer == null) {
            ctx.getSource().sendFailure(refusal("straja.cmd.player_only", "straja.remedy.fix_retry"));
            return 0;
        }
        try {
            ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
            var issuer = new MinecraftPlayerGateway(ctx.getSource().getServer(),
                    issuerPlayer.getUUID());
            var targetGateway = new MinecraftPlayerGateway(ctx.getSource().getServer(),
                    target.getUUID());
            return StrajaRuntime.get().bounties().post(issuer, targetGateway,
                    IntegerArgumentType.getInteger(ctx, "amount"), reason) != null ? 1 : 0;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return 0;
        }
    }

    private static void dispatchBoard(PlayerGateway player) {
        if (StrajaRuntime.get().playerQueries().rankPrefixFor(player) == null) {
            player.refuse("straja.incident.work_rank", "straja.remedy.recruiter");
            return;
        }
        var calls = StrajaRuntime.get().dispatch().board();
        if (calls.isEmpty()) {
            player.tell(Tr.t("The dispatch board is empty; all quiet out there."));
            return;
        }
        player.tell(Tr.t("Dispatch: %s calls:", calls.size()));
        for (var call : calls) {
            String state = "ACCEPTED".equals(call.status)
                    ? Tr.t("taken by %s", call.acceptedByName) : Tr.t("open (%s)", call.band);
            player.tell("  " + call.id + " [" + call.severity + "] " + call.title + " — " + state
                    + (call.subjectName.isBlank() ? "" : " — " + call.subjectName));
        }
        player.tell(Tr.t("Respond: /straja dispatch accept <id>"));
    }

    private static int player(CommandContext<CommandSourceStack> ctx, java.util.function.Consumer<PlayerGateway> op) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(refusal("straja.cmd.player_only", "straja.remedy.fix_retry"));
            return 0;
        }
        op.accept(gateway(ctx, player));
        return 1;
    }

    /**
     * The player who runs the command. The services ask for an operator or the
     * Commissioner; somebody who was given this command by its permission node
     * counts as an operator for it, and only for it.
     */
    private static MinecraftPlayerGateway gateway(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        var server = ctx.getSource().getServer();
        String command = commandOf(ctx);
        if (!CommandAccess.isGrantedByNode(ctx.getSource(), command)) {
            return new MinecraftPlayerGateway(server, player.getUUID());
        }
        return new MinecraftPlayerGateway(server, player.getUUID()) {
            @Override public boolean isOp() { return true; }
        };
    }

    /** The command as the permission list names it: "prison", or "checkpoint add". */
    private static String commandOf(CommandContext<CommandSourceStack> ctx) {
        var nodes = ctx.getNodes();
        if (nodes.size() < 2) return "";
        String command = nodes.get(1).getNode().getName();
        if (nodes.size() < 3) return command;
        String longer = command + " " + nodes.get(2).getNode().getName();
        return CommandPermissions.rootLevels().containsKey(longer) ? longer : command;
    }

    private static int npcAction(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(refusal("straja.cmd.action_player_only", "straja.remedy.fix_retry"));
            return 0;
        }
        String actionId = NpcInteractionService.consumeActionToken(
                StringArgumentType.getString(ctx, "token"), player.getUUID());
        boolean handled = actionId != null
                && NpcRoles.performAction(actionId, player, player.serverLevel());
        if (!handled) {
            ctx.getSource().sendFailure(refusal("straja.cmd.action_expired", "straja.remedy.retry"));
        }
        return handled ? 1 : 0;
    }

    private static void adminRank(CommandContext<CommandSourceStack> ctx, String op) {
        var guards = StrajaRuntime.get().guards();
        var actor = actor(ctx);
        var target = target(ctx, "player");
        if (target == null) { ctx.getSource().sendFailure(refusal("straja.cmd.unknown_target", "straja.remedy.fix_retry")); return; }
        switch (op) {
            case "promote" -> guards.promote(actor, target);
            case "demote" -> guards.demote(actor, target);
            case "suspend" -> guards.suspend(actor, target);
            case "fire" -> guards.fire(actor, target);
            default -> {}
        }
    }

    private static void inboxOp(CommandContext<CommandSourceStack> ctx, PlayerGateway player, String op) {
        String text = StringArgumentType.getString(ctx, "text");
        var guards = StrajaRuntime.get().guards();
        switch (op) {
            case "report" -> guards.report(player, text);
            case "message" -> guards.message(player, text);
            case "request" -> guards.request(player, text);
            default -> {}
        }
    }

    private static int inbox(CommandContext<CommandSourceStack> ctx) {
        StrajaRuntime runtime = runtime(ctx.getSource());
        if (runtime == null) return 0;
        var actor = actor(ctx);
        if (!runtime.players().isCommissioner(actor)) {
            ctx.getSource().sendFailure(refusal("straja.cmd.inbox_commissioner", "straja.remedy.ask_commissioner"));
            return 0;
        }
        var messages = runtime.context().inbox().read();
        if (messages.isEmpty()) {
            ctx.getSource().sendSystemMessage(Component.literal(Tr.t("The inbox is empty.")));
            return 1;
        }
        int shown = 0;
        for (int i = messages.size() - 1; i >= 0 && shown < 20; i--, shown++) {
            var message = messages.get(i);
            ctx.getSource().sendSystemMessage(Component.literal(
                    "[" + message.type + "] " + message.sender + ": " + message.text));
        }
        return 1;
    }

    static List<String> helpLines(boolean admin) {
        return CommandPolicy.helpLines(admin);
    }

    /** Shared typed-command policy: admin roots require OP 3; setup roots require OP 4. */
    static boolean isAdminOnly(String command) {
        return CommandPolicy.isAdminOnly(command);
    }

    static int requiredPermission(String command) {
        return CommandPolicy.permissionLevel(command);
    }

    static LiteralArgumentBuilder<CommandSourceStack> adminOnly(
            LiteralArgumentBuilder<CommandSourceStack> node) {
        int permission = requiredPermission(node.getLiteral());
        if (permission < CommandPermissions.ADMIN) {
            throw new IllegalArgumentException("Unclassified admin command: " + node.getLiteral());
        }
        return node.requires(CommandAccess.of(node.getLiteral()));
    }

    private static int backup(CommandContext<CommandSourceStack> ctx) {
        try {
            var result = StrajaDataProvider.createBackup(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(() -> Component.literal(
                    Tr.t("Straja backup created: %s (%s stores, %s snapshots kept).", result.id(),
                            result.storeCount(), result.retainedSnapshotCount())), true);
            return 1;
        } catch (RuntimeException error) {
            ctx.getSource().sendFailure(refusal("straja.cmd.backup_failed", "straja.remedy.retry", error.getMessage()));
            return 0;
        }
    }

    /**
     * /straja storage — protected-storage admin surface (native port of the
     * prototype strajastorage command): in-game pickers, merchant deposit
     * bridge for NPC quest commands, and the thief ledger.
     */
    /**
     * /strajastorage — permission-2 bridge root for NPC quest commands and
     * command blocks. Deliberately exposes only {@code deposit} and
     * {@code help}: the pick/report admin surface stays on /straja storage
     * at level 3, so a level-2 player cannot leak thief positions or rewrite
     * the picked configuration through the alias.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> storageAlias() {
        return storageTree(Commands.literal("strajastorage")
                .requires(source -> source.hasPermission(2)), false);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> storageCommands() {
        return storageTree(adminOnly(Commands.literal("storage")), true);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> storageTree(
            LiteralArgumentBuilder<CommandSourceStack> node, boolean adminSurface) {
        if (adminSurface) {
            var pick = Commands.literal("pick");
            for (String mode : List.of("dest", "zone", "chest", "off")) {
                pick.then(Commands.literal(mode).executes(c -> player(c, p -> {
                    if (StrajaRuntime.get().storage().setPickMode(p, mode)) {
                        p.tellKey("off".equals(mode)
                                ? "straja.storage.pick_off" : "straja.storage.pick_armed", mode);
                    }
                })));
            }
            node.then(pick);
            node.then(Commands.literal("resetcfg")
                    .executes(c -> player(c, StrajaRuntime.get().storage()::resetConfig)));
            node.then(Commands.literal("status")
                    .executes(c -> player(c, StrajaRuntime.get().storage()::status)));
            node.then(Commands.literal("hunted")
                    .executes(c -> player(c, StrajaRuntime.get().storage()::hunted)));
        }
        attachStorageBridge(node, adminSurface, adminSurface ? "straja storage" : "strajastorage");
        return node;
    }

    /** The deposit bridge + help — shared by the admin subtree and the perm-2 aliases. */
    private static void attachStorageBridge(LiteralArgumentBuilder<CommandSourceStack> node,
            boolean adminSurface, String usage) {
        node.then(Commands.literal("deposit")
                .then(Commands.argument("player", EntityArgument.player())
                .then(itemArgument()
                .then(Commands.argument("count", IntegerArgumentType.integer(1))
                .executes(c -> {
                    String name;
                    try {
                        name = EntityArgument.getPlayer(c, "player").getGameProfile().getName();
                    } catch (CommandSyntaxException e) {
                        c.getSource().sendFailure(refusal(
                                "straja.storage.player_unknown", "straja.remedy.fix_retry"));
                        return 0;
                    }
                    String item = ResourceLocationArgument.getId(c, "item").toString();
                    int count = IntegerArgumentType.getInteger(c, "count");
                    var result = StrajaRuntime.get().storage().deposit(name, item, count);
                    if (result.success()) {
                        int inserted = result.inserted();
                        int leftover = result.leftover();
                        c.getSource().sendSuccess(() -> Component.translatable(
                                "straja.storage.deposit_ok", inserted, item, name), false);
                        if (leftover > 0) {
                            c.getSource().sendSuccess(() -> Component.translatable(
                                    "straja.storage.deposit_overflow", leftover, item), false);
                        }
                        return 1;
                    }
                    c.getSource().sendFailure(refusal(
                            "straja.storage.deposit_failed", "straja.remedy.fix_retry"));
                    return 0;
                })))));
        node.then(Commands.literal("help").executes(c -> {
            var lines = adminSurface
                    ? List.of(
                        "/straja storage pick dest|zone|chest — arm the in-game pickers",
                        "/straja storage pick off — disarm",
                        "/straja storage deposit <player> <item> <count> — merchant deposit bridge",
                        "/straja storage status — show picked configuration",
                        "/straja storage hunted — list flagged thieves and their debt",
                        "/straja storage resetcfg — drop all picked configuration")
                    : List.of("/" + usage + " deposit <player> <item> <count> — merchant deposit bridge");
            for (String line : lines) {
                c.getSource().sendSystemMessage(Component.literal(line));
            }
            return 1;
        }));
    }

    /**
     * /strajagold — perm-2 bridge root for CNPC gold-quest turn-ins. The
     * prototype's deposit verb is the same merchant pipeline as
     * /strajastorage deposit (storage is the generalized successor of gold).
     */
    private static LiteralArgumentBuilder<CommandSourceStack> goldAlias() {
        var node = Commands.literal("strajagold")
                .requires(source -> source.hasPermission(2));
        attachStorageBridge(node, false, "strajagold");
        return node;
    }

    /**
     * /strajacheckpoint — perm-2 bridge root for pressure-plate command
     * blocks and NPC dialogue actions. Only the live stage verbs survive;
     * administration stays on /straja checkpoint at level 3.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> checkpointAlias() {
        var node = Commands.literal("strajacheckpoint")
                .requires(source -> source.hasPermission(2));
        for (String verb : List.of("inspect", "arrest", "deny")) {
            node.then(Commands.literal(verb)
                    .then(Commands.argument("player", EntityArgument.player())
                            .executes(c -> {
                                var t = target(c, "player");
                                if (t == null) {
                                    c.getSource().sendFailure(refusal(
                                            "straja.cmd.offline", "straja.remedy.retry"));
                                    return 0;
                                }
                                var pos = c.getSource().getPosition();
                                String dim = c.getSource().getLevel()
                                        .dimension().location().toString();
                                return StrajaRuntime.get().checkpoints()
                                        .legacyStage(t, verb, dim, pos.x, pos.y, pos.z) ? 1 : 0;
                            })));
        }
        node.then(Commands.literal("info")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            var t = target(c, "player");
                            if (t == null) {
                                c.getSource().sendFailure(refusal(
                                        "straja.cmd.offline", "straja.remedy.retry"));
                                return 0;
                            }
                            var pos = c.getSource().getPosition();
                            String dim = c.getSource().getLevel()
                                    .dimension().location().toString();
                            var found = StrajaRuntime.get().checkpoints()
                                    .legacyInfo(t, dim, pos.x, pos.y, pos.z);
                            if (found.isEmpty()) {
                                c.getSource().sendSystemMessage(
                                        Component.literal(Tr.t("clean: no contraband")));
                            } else {
                                for (String line : found) {
                                    c.getSource().sendSystemMessage(
                                            Component.literal("§7- §f" + line));
                                }
                            }
                            return 1;
                        })));
        node.then(Commands.literal("aggressive")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            var t = target(c, "player");
                            if (t == null) {
                                c.getSource().sendFailure(refusal(
                                        "straja.cmd.offline", "straja.remedy.retry"));
                                return 0;
                            }
                            return StrajaRuntime.get().checkpoints().legacyAggressive(t) ? 1 : 0;
                        })));
        node.then(Commands.literal("help").executes(c -> {
            for (String line : List.of(
                    "/strajacheckpoint inspect|arrest|deny <player> — stage verbs at the nearest site",
                    "/strajacheckpoint info <player> — contraband list at the nearest site",
                    "/strajacheckpoint aggressive <player> — mark wanted (system BOLO)")) {
                c.getSource().sendSystemMessage(Component.literal(line));
            }
            return 1;
        }));
        return node;
    }

    /**
     * /strajaprison — perm-2 bridge root for the cross-script custody
     * contract: command blocks and scripts book and release prisoners
     * through the same verbs the prototype exposed.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> prisonAlias() {
        var node = Commands.literal("strajaprison")
                .requires(source -> source.hasPermission(2));
        var arrest = Commands.literal("arrest")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> legacyPrisonArrest(c, Tr.t("strajaprison arrest")))
                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                .executes(c -> legacyPrisonArrest(c,
                                        StringArgumentType.getString(c, "reason")))));
        node.then(arrest);
        var release = Commands.literal("release")
                .then(Commands.argument("name", StringArgumentType.word())
                        .executes(c -> legacyPrisonRelease(c, 0))
                        .then(Commands.argument("fine", IntegerArgumentType.integer(1))
                                .executes(c -> legacyPrisonRelease(c,
                                        IntegerArgumentType.getInteger(c, "fine")))));
        node.then(release);
        node.then(Commands.literal("jailed").executes(c -> legacyPrintRegister(c, null)));
        node.then(Commands.literal("record")
                .then(Commands.argument("name", StringArgumentType.word())
                        .executes(c -> legacyPrintRegister(c,
                                StringArgumentType.getString(c, "name")))));
        node.then(Commands.literal("help").executes(c -> {
            for (String line : List.of(
                    "/strajaprison arrest <player> [reason…] — book into custody",
                    "/strajaprison release <name> [fine] — free + optional release fine",
                    "/strajaprison jailed — register · /strajaprison record <name> — one row")) {
                c.getSource().sendSystemMessage(Component.literal(line));
            }
            return 1;
        }));
        return node;
    }

    private static int legacyPrisonArrest(CommandContext<CommandSourceStack> c, String reason) {
        var t = target(c, "player");
        if (t == null) {
            c.getSource().sendFailure(refusal("straja.cmd.offline", "straja.remedy.retry"));
            return 0;
        }
        var sentence = StrajaRuntime.get().prison().arrest(t, null, 0, actor(c), null,
                reason == null || reason.isBlank() ? Tr.t("strajaprison arrest") : reason, null);
        if (sentence == null) return 0;
        c.getSource().sendSystemMessage(Component.literal(
                Tr.t("Sentence %s (%s).", sentence.id, sentence.status)));
        return 1;
    }

    private static int legacyPrisonRelease(CommandContext<CommandSourceStack> c, int fine) {
        String name = StringArgumentType.getString(c, "name");
        var runtime = StrajaRuntime.get();
        if (!runtime.prison().releaseById(actor(c), name)) return 0;
        if (fine > 0) {
            var target = runtime.playerQueries().findPlayer(name);
            if (target == null) {
                c.getSource().sendSystemMessage(Component.literal(
                        Tr.t("Released: the %s fine was not issued (player offline).", fine)));
            } else {
                runtime.fines().issueSystem(actor(c), target, fine, Tr.t("custody"),
                        Tr.t("release fine"));
            }
        }
        return 1;
    }

    private static int legacyPrintRegister(CommandContext<CommandSourceStack> c, String name) {
        var lines = StrajaRuntime.get().prison().registerLines(name);
        if (lines.isEmpty()) {
            c.getSource().sendSystemMessage(Component.literal(
                    Tr.t("The register is empty%s", (name == null ? "." : Tr.t(" for '%s'.", name)))));
            return 1;
        }
        for (String line : lines) c.getSource().sendSystemMessage(Component.literal(line));
        return 1;
    }

    /** /strajapost — the prototype's perm-2 verbs over the same letter service. */
    private static LiteralArgumentBuilder<CommandSourceStack> letterAlias() {
        return letterTree(Commands.literal("strajapost").requires(source -> source.hasPermission(2)),
                "trimite", "sabloane", "coada", "anuleaza", "mana");
    }

    private static LiteralArgumentBuilder<CommandSourceStack> letterTree(
            LiteralArgumentBuilder<CommandSourceStack> node, String send, String templates, String queue,
            String cancel, String held) {
        node.then(Commands.literal(send)
                .then(playerName()
                        .then(Commands.argument("letter", StringArgumentType.word())
                                .suggests((c, builder) -> {
                                    var options = new java.util.ArrayList<>(
                                            com.dwurdy.straja.application.service.LetterService.templateKeys());
                                    options.add(held);
                                    return net.minecraft.commands.SharedSuggestionProvider.suggest(options, builder);
                                })
                                .executes(c -> sendLetter(c, held)))));
        node.then(Commands.literal(templates).executes(c -> adminActor(c,
                p -> StrajaRuntime.get().letters().showTemplates(p))));
        node.then(Commands.literal(queue).executes(c -> adminActor(c,
                p -> StrajaRuntime.get().letters().showQueue(p))));
        node.then(Commands.literal(cancel)
                .then(Commands.argument("which", StringArgumentType.word())
                        .executes(c -> StrajaRuntime.get().letters().cancel(actor(c),
                                StringArgumentType.getString(c, "which")))));
        return node;
    }

    /**
     * The profile named by the "player" argument, online or not. It must have
     * played here: a typo would otherwise wait in a queue forever.
     */
    private static com.mojang.authlib.GameProfile knownPlayer(CommandContext<CommandSourceStack> c) {
        String name = StringArgumentType.getString(c, "player");
        var online = StrajaRuntime.get().playerQueries().findPlayer(name);
        if (online != null) return new com.mojang.authlib.GameProfile(online.uuid(), online.name());
        var cache = c.getSource().getServer().getProfileCache();
        var profile = cache == null ? null : cache.get(name).orElse(null);
        if (profile == null) {
            c.getSource().sendFailure(refusal("straja.cmd.player_unknown", "straja.remedy.fix_retry", name));
        }
        return profile;
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> playerName() {
        return Commands.argument("player", StringArgumentType.word())
                .suggests((c, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                        c.getSource().getOnlinePlayerNames(), builder));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> payRank() {
        return Commands.argument("rank", StringArgumentType.word())
                .suggests((c, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                        StrajaRuntime.get().payroll().rankNames(), builder));
    }

    /** /straja payroll and /strajasalary share these verbs (perm 2, as the prototype had). */
    private static void payrollVerbs(LiteralArgumentBuilder<CommandSourceStack> node) {
        var rank = opOnly("rank");
        rank.then(Commands.literal("add").then(Commands.argument("rank", StringArgumentType.word())
                .then(Commands.argument("brass", IntegerArgumentType.integer(1, MAX_BRASS_PER_HOUR))
                        .executes(c -> StrajaRuntime.get().payroll().addRank(actor(c),
                                StringArgumentType.getString(c, "rank"),
                                IntegerArgumentType.getInteger(c, "brass")) ? 1 : 0))));
        rank.then(Commands.literal("set").then(payRank()
                .then(Commands.argument("brass", IntegerArgumentType.integer(1, MAX_BRASS_PER_HOUR))
                        .executes(c -> StrajaRuntime.get().payroll().setRank(actor(c),
                                StringArgumentType.getString(c, "rank"),
                                IntegerArgumentType.getInteger(c, "brass")) ? 1 : 0))));
        rank.then(Commands.literal("del").then(payRank()
                .executes(c -> StrajaRuntime.get().payroll().deleteRank(actor(c),
                        StringArgumentType.getString(c, "rank")) ? 1 : 0)));
        node.then(rank);
        var member = opOnly("member");
        member.then(Commands.literal("add").then(playerName().then(payRank()
                .executes(c -> {
                    var profile = knownPlayer(c);
                    return profile != null && StrajaRuntime.get().payroll().addMember(actor(c), profile.getId(),
                            profile.getName(), StringArgumentType.getString(c, "rank")) ? 1 : 0;
                }))));
        member.then(Commands.literal("del").then(playerName()
                .executes(c -> StrajaRuntime.get().payroll().removeMember(actor(c),
                        StringArgumentType.getString(c, "player")) ? 1 : 0)));
        node.then(member);
        node.then(opOnly("members").executes(c -> adminActor(c,
                p -> StrajaRuntime.get().payroll().showMembers(p))));
        node.then(opOnly("payday").executes(c -> StrajaRuntime.get().payroll().payday(actor(c))));
        node.then(opOnly("pay").then(playerName()
                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                        .executes(c -> {
                            var profile = knownPlayer(c);
                            return profile != null && StrajaRuntime.get().payroll().pay(actor(c), profile.getId(),
                                    profile.getName(), IntegerArgumentType.getInteger(c, "amount")) ? 1 : 0;
                        }))));
        node.then(opOnly("ledger").executes(c -> adminActor(c,
                p -> StrajaRuntime.get().payroll().showLedger(p))));
        node.then(opOnly("book").executes(c -> player(c, StrajaRuntime.get().payroll()::giveBook)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> opOnly(String name) {
        return Commands.literal(name).requires(source -> source.hasPermission(2));
    }

    private static int sendLetter(CommandContext<CommandSourceStack> c, String held) {
        String letter = StringArgumentType.getString(c, "letter");
        var runtime = StrajaRuntime.get();
        var recipient = knownPlayer(c);
        if (recipient == null) return 0;
        String known = recipient.getName();
        boolean sent = held.equalsIgnoreCase(letter)
                ? runtime.letters().sendHeld(actor(c), known)
                : runtime.letters().sendTemplate(actor(c), known, letter);
        return sent ? 1 : 0;
    }

    /**
     * /strajasalary — the bridge root stays ungated: the prototype gave
     * {@code claim}/{@code status} to every soldier while admin verbs were
     * op-level. Per-verb gates preserve both.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> salaryAlias() {
        var node = Commands.literal("strajasalary");
        payrollVerbs(node);
        node.executes(c -> player(c, StrajaRuntime.get().guards()::showStatus));
        node.then(Commands.literal("claim")
                .executes(c -> player(c, StrajaRuntime.get().guards()::salary)));
        node.then(Commands.literal("status")
                .executes(c -> player(c, StrajaRuntime.get().guards()::showStatus)));
        node.then(Commands.literal("help").executes(c -> {
            for (String line : List.of(
                    Tr.t("/strajasalary rank | member | members | payday | pay | ledger | book; manage pay [OP 2]"),
                    "/strajasalary claim — collect your pay · /strajasalary status — your record")) {
                c.getSource().sendSystemMessage(Component.literal(line));
            }
            return 1;
        }));
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2PersonnelCommands() {
        var node = adminOnly(Commands.literal("personnel"));
        node.then(Commands.literal("list").executes(c -> {
            var source = c.getSource();
            for (var person : StrajaRuntime.get().v2Personnel().all())
                source.sendSystemMessage(Component.literal(person.serviceNumber + " " + person.playerUuid
                        + " " + person.membershipStatus + " " + person.careerGrade));
            return 1;
        }));
        node.then(Commands.literal("show").then(Commands.argument("player", EntityArgument.player())
                .executes(c -> {
                    var target = target(c, "player"); var person = target == null ? null
                            : StrajaRuntime.get().v2Personnel().find(target.uuid().toString());
                    if (person == null) { c.getSource().sendFailure(refusal("straja.admin.personnel_missing", "straja.remedy.retry")); return 0; }
                    c.getSource().sendSystemMessage(Component.literal(person.playerUuid + " " + person.membershipStatus
                            + " " + person.careerGrade + " v" + person.version));
                    for (var appointment : person.appointments) {
                        if (appointment.revokedAt == null) c.getSource().sendSystemMessage(Component.literal(
                                "  " + appointment.type + " " + appointment.appointmentId + " " + appointment.stationId
                                        + (appointment.postTitle == null ? "" : " " + appointment.postTitle)));
                    }
                    return 1;
                })));
        node.then(Commands.literal("authorize").then(Commands.argument("player", EntityArgument.player())
                .then(enumArgument("grade", com.dwurdy.straja.domain.model.CareerGrade.values()).executes(c -> {
                    var target = target(c, "player");
                    var grade = parseGrade(c, "grade");
                    StrajaRuntime.get().v2Personnel().authorize(actor(c).uuid().toString(), target.uuid().toString(), grade,
                            grade.fullTimeRequired() ? com.dwurdy.straja.domain.model.EmploymentMode.FULL_TIME
                                    : com.dwurdy.straja.domain.model.EmploymentMode.PART_TIME,
                            AUDIT_SOURCE_COMMAND, "hq", "command:authorize:" + target.uuid());
                    return done(c);
                }))));
        node.then(Commands.literal("profession").then(Commands.argument("player", EntityArgument.player())
                .then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                    StrajaRuntime.get().v2Personnel().assignProfession(actor(c).uuid().toString(),
                            target(c, "player").uuid().toString(), StringArgumentType.getString(c, "name"));
                    return done(c);
                }))));
        node.then(Commands.literal("appoint").then(Commands.argument("player", EntityArgument.player())
                .then(enumArgument("type", com.dwurdy.straja.domain.model.AppointmentType.values())
                        .then(Commands.argument("station", StringArgumentType.word())
                                .then(Commands.argument("jurisdiction", StringArgumentType.word())
                                        .executes(c -> {
                                            StrajaRuntime.get().v2Personnel().appoint(actor(c).uuid().toString(),
                                                    target(c, "player").uuid().toString(),
                                                    parseAppointmentType(c, "type"),
                                                    StringArgumentType.getString(c, "station"),
                                                    StringArgumentType.getString(c, "jurisdiction"), null);
                                            return done(c);
                                        }))))));
        node.then(Commands.literal("post").then(Commands.argument("player", EntityArgument.player())
                .then(Commands.argument("station", StringArgumentType.word())
                        .then(Commands.argument("jurisdiction", StringArgumentType.word())
                                .then(Commands.argument("title", StringArgumentType.greedyString())
                                        .executes(c -> {
                                            var appointment = StrajaRuntime.get().v2Personnel().post(
                                                    actor(c).uuid().toString(),
                                                    target(c, "player").uuid().toString(),
                                                    StringArgumentType.getString(c, "station"),
                                                    StringArgumentType.getString(c, "jurisdiction"),
                                                    StringArgumentType.getString(c, "title"), null);
                                            c.getSource().sendSuccess(() -> Component.literal(
                                                    Tr.t("Assignment %s recorded.",
                                                            appointment.appointmentId)), false);
                                            return 1;
                                        }))))));
        node.then(Commands.literal("revoke").then(Commands.argument("player", EntityArgument.player())
                .then(enumArgument("appointment", com.dwurdy.straja.domain.model.AppointmentType.values())
                        .executes(c -> {
                            StrajaRuntime.get().v2Personnel().revokeAppointment(
                                    actor(c).uuid().toString(),
                                    target(c, "player").uuid().toString(),
                                    appointmentId(target(c, "player").uuid().toString(),
                                            StringArgumentType.getString(c, "appointment")));
                            return done(c);
                        }))));
        node.then(Commands.literal("suspend").then(Commands.argument("player", EntityArgument.player())
                .executes(c -> { StrajaRuntime.get().v2Personnel().suspend(actor(c).uuid().toString(), target(c, "player").uuid().toString(), AUDIT_SOURCE_COMMAND); return done(c); })));
        node.then(Commands.literal("reinstate").then(Commands.argument("player", EntityArgument.player())
                .executes(c -> { StrajaRuntime.get().v2Personnel().reinstate(actor(c).uuid().toString(), target(c, "player").uuid().toString()); return done(c); })));
        node.then(Commands.literal("terminate").then(Commands.argument("player", EntityArgument.player())
                .executes(c -> { StrajaRuntime.get().v2Personnel().terminate(actor(c).uuid().toString(), target(c, "player").uuid().toString(), AUDIT_SOURCE_COMMAND); return done(c); })));
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2PromotionCommands() {
        var node = adminOnly(Commands.literal("promotion"));
        node.then(Commands.literal("list").executes(c -> {
            for (var application : StrajaRuntime.get().v2Promotions().all())
                c.getSource().sendSystemMessage(Component.literal(application.applicationId + " "
                        + application.subjectUuid + " " + application.status + " -> " + application.targetGrade));
            return 1;
        }));
        node.then(Commands.literal("show").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> showPromotion(c, StringArgumentType.getString(c, "id")))));
        node.then(Commands.literal("submit").then(Commands.argument("player", EntityArgument.player())
                .then(enumArgument("grade", com.dwurdy.straja.domain.model.CareerGrade.values()).executes(c -> {
                    var result = StrajaRuntime.get().v2Promotions().submit(
                            target(c, "player").uuid().toString(), parseGrade(c, "grade"));
                    c.getSource().sendSuccess(() -> Component.literal(Tr.t("Promotion %s created.",
                            result.applicationId)), false);
                    return 1;
                }))));
        node.then(Commands.literal("evidence").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("kind", StringArgumentType.word())
                        .then(Commands.argument("result", StringArgumentType.word()).executes(c -> {
                            var evidence = StrajaRuntime.get().v2Promotions().recordCommissionerEvidence(
                                    StringArgumentType.getString(c, "id"), actor(c).uuid().toString(),
                                    StringArgumentType.getString(c, "kind"),
                                    StringArgumentType.getString(c, "result"), null,
                                    "command:" + actor(c).uuid() + ":" + StringArgumentType.getString(c, "id")
                                            + ":" + StringArgumentType.getString(c, "kind"));
                            c.getSource().sendSuccess(() -> Component.literal(Tr.t("Evidence %s attached.",
                                    evidence.evidenceId)), false);
                            return 1;
                        })))));
        node.then(Commands.literal("mark-ready").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Promotions().markReady(StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("approve").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("version", IntegerArgumentType.integer(0)).executes(c -> {
                    StrajaRuntime.get().v2Promotions().approve(actor(c).uuid().toString(),
                            StringArgumentType.getString(c, "id"), IntegerArgumentType.getInteger(c, "version")); return done(c);
                }))));
        node.then(Commands.literal("reject").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString()).executes(c -> {
                    StrajaRuntime.get().v2Promotions().reject(actor(c).uuid().toString(),
                            StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "reason")); return done(c);
                }))));
        node.then(Commands.literal("withdraw").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Promotions().withdraw(actor(c).uuid().toString(),
                        StringArgumentType.getString(c, "id")); return done(c); })));
        return node;
    }

    private static int showPromotion(CommandContext<CommandSourceStack> c, String id) {
        var application = StrajaRuntime.get().v2Promotions().find(id);
        if (application == null) { c.getSource().sendFailure(refusal("straja.cmd.promotion_unknown", "straja.remedy.fix_retry")); return 0; }
        c.getSource().sendSystemMessage(Component.literal(application.applicationId + " " + application.subjectUuid
                + " " + application.status + " v" + application.version + " -> " + application.targetGrade));
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2DocumentCommands() {
        var node = adminOnly(Commands.literal("document"));
        node.then(Commands.literal("list").executes(c -> {
            var service = StrajaRuntime.get().v2Documents();
            for (var document : service.documents())
                c.getSource().sendSystemMessage(Component.literal(document.documentId + " " + document.type + " " + document.status));
            for (var instrument : service.instruments())
                c.getSource().sendSystemMessage(Component.literal(instrument.instrumentId + " " + instrument.instrumentType
                        + " " + instrument.remainingQuantity + "/" + instrument.initialQuantity));
            return 1;
        }));
        node.then(Commands.literal("inspect").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> {
                    var document = StrajaRuntime.get().v2Documents().inspect(StringArgumentType.getString(c, "id"));
                    if (document == null) { c.getSource().sendFailure(refusal("straja.cmd.document_unknown", "straja.remedy.fix_retry")); return 0; }
                    c.getSource().sendSystemMessage(Component.literal(document.documentId + " " + document.type + " "
                            + document.status + " subject=" + document.subject + " station=" + document.stationId)); return 1;
                })));
        node.then(Commands.literal("void").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Documents().revoke(actor(c).uuid().toString(),
                        StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("expire").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Documents().expire(actor(c).uuid().toString(),
                        StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("reprint").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Documents().reprint(actor(c).uuid().toString(),
                        StringArgumentType.getString(c, "id"), "command:reprint:" + StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("instrument").then(Commands.literal("issue")
                .then(Commands.argument("holder", EntityArgument.player())
                        .then(Commands.argument("type", StringArgumentType.word())
                                .then(Commands.argument("quantity", IntegerArgumentType.integer(1)).executes(c -> {
                                    var instrument = StrajaRuntime.get().v2Documents().issueInstrument(
                                            actor(c).uuid().toString(), target(c, "holder").uuid().toString(),
                                            parseDocumentType(c, "type"), IntegerArgumentType.getInteger(c, "quantity"),
                                            "equipment", "hq", null, "command:" + actor(c).uuid() + ":" + target(c, "holder").uuid()
                                                    + ":" + StringArgumentType.getString(c, "type"));
                                    c.getSource().sendSuccess(() -> Component.literal(Tr.t("Instrument %s issued.",
                                            instrument.instrumentId)), false);
                                    return 1;
                                }))))));
        node.then(Commands.literal("redemption").then(Commands.argument("instrument", StringArgumentType.word())
                .then(Commands.argument("quantity", IntegerArgumentType.integer(1)).executes(c -> {
                    var result = StrajaRuntime.get().v2Documents().redeem(actor(c).uuid().toString(),
                            StringArgumentType.getString(c, "instrument"), IntegerArgumentType.getInteger(c, "quantity"),
                            "hq", "command:" + actor(c).uuid() + ":" + StringArgumentType.getString(c, "instrument"));
                    if (!result.accepted()) { c.getSource().sendFailure(refusal(
                            "straja.v2.redeem_failed", "straja.remedy.fix_retry", result.reason())); return 0; }
                    return 1;
                }))));
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2EquipmentCommands() {
        var node = adminOnly(Commands.literal("equipment"));
        node.then(Commands.literal("ledger").then(Commands.argument("player", EntityArgument.player())
                .executes(c -> {
                    for (var obligation : StrajaRuntime.get().v2EquipmentLedger()
                            .obligationsFor(target(c, "player").uuid().toString()))
                        c.getSource().sendSystemMessage(Component.literal(obligation.obligationId + " " + obligation.itemId
                                + " " + obligation.outstandingQuantity + "/" + obligation.issuedQuantity + " " + obligation.status));
                    return 1;
                })));
        node.then(Commands.literal("issue").then(Commands.argument("player", EntityArgument.player())
                .then(Commands.argument("instrument", StringArgumentType.word())
                        .then(itemArgument()
                                .then(Commands.argument("quantity", IntegerArgumentType.integer(1))
                                        .then(Commands.argument("operation", StringArgumentType.word())
                                                .executes(c -> {
                                                    String instrument = StringArgumentType.getString(c, "instrument");
                                                    var issue = StrajaRuntime.get().v2EquipmentLedger().createIssue(
                                                            actor(c).uuid().toString(), target(c, "player").uuid().toString(),
                                                            "hq", "none".equalsIgnoreCase(instrument) ? "" : instrument, "",
                                                            java.util.List.of(new com.dwurdy.straja.application.service.EquipmentLedgerService.RequestedLine(
                                                                    ResourceLocationArgument.getId(c, "item").toString(), IntegerArgumentType.getInteger(c, "quantity"))),
                                                            StringArgumentType.getString(c, "operation"));
                                                    c.getSource().sendSuccess(() -> Component.literal(Tr.t("Equipment %s reserved.",
                                                            issue.issueId)), false);
                                                    return 1;
                                                })))))));
        node.then(Commands.literal("fulfill").then(Commands.argument("issue", StringArgumentType.word())
                .then(Commands.argument("line", StringArgumentType.word())
                        .then(Commands.argument("quantity", IntegerArgumentType.integer(1))
                                .then(Commands.argument("asset", StringArgumentType.word())
                                        .then(Commands.argument("operation", StringArgumentType.greedyString())
                                                .executes(c -> {
                                                    StrajaRuntime.get().v2EquipmentLedger().fulfillLine(
                                                            StringArgumentType.getString(c, "issue"), StringArgumentType.getString(c, "line"),
                                                            IntegerArgumentType.getInteger(c, "quantity"), StringArgumentType.getString(c, "asset"),
                                                            StringArgumentType.getString(c, "operation"));
                                                    return done(c);
                                                })))))));
        node.then(Commands.literal("return").then(Commands.argument("player", EntityArgument.player())
                .then(itemArgument()
                        .then(Commands.argument("quantity", IntegerArgumentType.integer(1))
                                .then(Commands.argument("operation", StringArgumentType.word())
                                        .executes(c -> {
                                            var result = StrajaRuntime.get().v2EquipmentLedger().returnQuantity(
                                                    actor(c).uuid().toString(), target(c, "player").uuid().toString(),
                                                    ResourceLocationArgument.getId(c, "item").toString(), IntegerArgumentType.getInteger(c, "quantity"),
                                                    StringArgumentType.getString(c, "operation"));
                                            return result.accepted() ? 1 : 0;
                                        }))))));
        // A colon joins the issue and line IDs in an obligation key.
        node.then(Commands.literal("lost").then(Commands.argument("id", NbtPathArgument.nbtPath())
                .then(Commands.argument("debt", IntegerArgumentType.integer(0))
                        .executes(c -> { StrajaRuntime.get().v2EquipmentLedger().markLost(actor(c).uuid().toString(),
                                NbtPathArgument.getPath(c, "id").toString(), IntegerArgumentType.getInteger(c, "debt")); return done(c); }))));
        node.then(Commands.literal("destroyed").then(Commands.argument("id", NbtPathArgument.nbtPath())
                .then(Commands.argument("debt", IntegerArgumentType.integer(0))
                        .executes(c -> { StrajaRuntime.get().v2EquipmentLedger().markDestroyed(actor(c).uuid().toString(),
                                NbtPathArgument.getPath(c, "id").toString(), IntegerArgumentType.getInteger(c, "debt")); return done(c); }))));
        node.then(Commands.literal("waive").then(Commands.argument("id", NbtPathArgument.nbtPath())
                .then(Commands.argument("waiver", StringArgumentType.word())
                        .executes(c -> { StrajaRuntime.get().v2EquipmentLedger().waive(actor(c).uuid().toString(),
                                 NbtPathArgument.getPath(c, "id").toString(), StringArgumentType.getString(c, "waiver")); return done(c); }))));
        node.then(Commands.literal("debt").then(Commands.argument("id", NbtPathArgument.nbtPath())
                .executes(c -> {
                    var obligation = StrajaRuntime.get().v2EquipmentLedger().obligationsFor(actor(c).uuid().toString()).stream()
                            .filter(value -> value.obligationId.equals(NbtPathArgument.getPath(c, "id").toString())).findFirst().orElse(null);
                    if (obligation == null) { c.getSource().sendFailure(refusal("straja.cmd.obligation_unknown", "straja.remedy.fix_retry")); return 0; }
                    c.getSource().sendSystemMessage(Component.literal(Tr.t("Debt: %s, status: %s", obligation.debtAmount, obligation.status))); return 1;
                })));
        node.then(Commands.literal("reconcile").executes(c -> {
            int changed = StrajaRuntime.get().v2EquipmentLedger().reconcile();
            c.getSource().sendSystemMessage(Component.literal(Tr.t("Obligations reconciled: %s", changed))); return 1;
        }));
        return node;
    }

    /**
     * {@code /straja unit} — army units and operations. Enlistment and muster
     * are player-facing at the Comandant desk; this branch is the admin
     * inspection and scheduling surface (also the test hook for op timing).
     */
    private static LiteralArgumentBuilder<CommandSourceStack> v2UnitCommands() {
        var node = adminOnly(Commands.literal("unit"));
        node.then(Commands.literal("list").executes(c -> {
            var units = StrajaRuntime.get().army().all();
            if (units.isEmpty()) {
                c.getSource().sendSystemMessage(Component.literal(Tr.t("Military units: the list is empty.")));
                return 1;
            }
            for (var unit : units)
                c.getSource().sendSystemMessage(Component.literal(Tr.t("%s \"%s\" station %s | members %s | training %s/100 | operations %sW/%sL", unit.unitId, unit.name, unit.stationId,
                        unit.ensureMembers().size(), unit.readiness, unit.operationsCompleted,
                        unit.operationsFailed)));
            return 1;
        }));
        node.then(Commands.literal("status").then(Commands.argument("unit", StringArgumentType.word())
                .executes(c -> {
                    var unit = StrajaRuntime.get().army().findUnit(StringArgumentType.getString(c, "unit"));
                    if (unit == null) {
                        c.getSource().sendFailure(refusal("straja.cmd.unit_unknown", "straja.remedy.fix_retry"));
                        return 0;
                    }
                    c.getSource().sendSystemMessage(Component.literal(Tr.t("%s \"%s\" station %s | commander %s | members %s | training %s/100", unit.unitId, unit.name,
                            unit.stationId, unit.commanderUuid, unit.ensureMembers().keySet(), unit.readiness)));
                    var op = StrajaRuntime.get().army().nextOpFor(unit.unitId);
                    c.getSource().sendSystemMessage(Component.literal(op == null
                            ? Tr.t("No open operations.")
                            : Tr.t("Operation %s %s %s start %s end %s signed up %s present %s",
                                    op.operationId, op.kind, op.status, op.scheduledStart, op.scheduledEnd,
                                    op.ensureSignups().size(), op.ensureParticipants().size())));
                    return 1;
                })));
        node.then(Commands.literal("op").then(Commands.argument("unit", StringArgumentType.word())
                .then(Commands.argument("kind", StringArgumentType.word())
                        .then(Commands.argument("delaySec", IntegerArgumentType.integer(0))
                                .then(Commands.argument("durationSec", IntegerArgumentType.integer(30))
                                        .executes(c -> {
                                            var kind = com.dwurdy.straja.domain.model.ArmyOperation.Kind
                                                    .byName(StringArgumentType.getString(c, "kind"));
                                            if (kind == null) {
                                                c.getSource().sendFailure(refusal("straja.cmd.unit_kind",
                                                        "straja.remedy.fix_retry",
                                                        "training|patrol|exercise"));
                                                return 0;
                                            }
                                            if (StrajaRuntime.get().army().findUnit(
                                                    StringArgumentType.getString(c, "unit")) == null) {
                                                c.getSource().sendFailure(refusal("straja.cmd.unit_unknown",
                                                        "straja.remedy.fix_retry"));
                                                return 0;
                                            }
                                            var op = StrajaRuntime.get().army().scheduleAsAuthority(
                                                    StringArgumentType.getString(c, "unit"), kind,
                                                    IntegerArgumentType.getInteger(c, "delaySec") * 1_000L,
                                                    IntegerArgumentType.getInteger(c, "durationSec") * 1_000L,
                                                    ArmyService.COMMAND_SOURCE);
                                            c.getSource().sendSuccess(() -> Component.literal(
                                                    Tr.t("Operation %s %s scheduled (start %s).",
                                                            op.operationId, op.kind, op.scheduledStart)), false);
                                            return 1;
                                        }))))));
        node.then(Commands.literal("cancel").then(Commands.argument("op", StringArgumentType.word())
                .executes(c -> {
                    var op = StrajaRuntime.get().army().findOperation(
                            StringArgumentType.getString(c, "op"));
                    if (op == null) {
                        c.getSource().sendFailure(refusal("straja.cmd.op_unknown",
                                "straja.remedy.fix_retry"));
                        return 0;
                    }
                    if (op.status != com.dwurdy.straja.domain.model.ArmyOperation.Status.SCHEDULED
                            && op.status != com.dwurdy.straja.domain.model.ArmyOperation.Status.ACTIVE) {
                        c.getSource().sendFailure(refusal("straja.cmd.op_not_open",
                                "straja.remedy.fix_retry"));
                        return 0;
                    }
                    var cancelled = StrajaRuntime.get().army().cancel(
                            StringArgumentType.getString(c, "op"));
                    c.getSource().sendSuccess(() -> Component.literal(
                            Tr.t("Operation %s → %s", cancelled.operationId, cancelled.status)), false);
                    return 1;
                })));
        node.then(Commands.literal("disband").then(Commands.argument("unit", StringArgumentType.word())
                .executes(c -> {
                    boolean removed = StrajaRuntime.get().army().disband(
                            StringArgumentType.getString(c, "unit"));
                    if (!removed) {
                        c.getSource().sendFailure(refusal("straja.cmd.unit_unknown", "straja.remedy.fix_retry"));
                        return 0;
                    }
                    c.getSource().sendSuccess(() -> Component.literal(Tr.t("Unit disbanded.")), false);
                    return 1;
                })));
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2MobilizationCommands() {
        var node = adminOnly(Commands.literal("mobilization"));
        node.then(Commands.literal("list").executes(c -> {
            for (var order : StrajaRuntime.get().v2Mobilizations().all())
                c.getSource().sendSystemMessage(Component.literal(order.mobilizationId + " " + order.specialistUuid
                        + " " + order.status + " until " + order.expiresAt));
            return 1;
        }));
        node.then(Commands.literal("show").then(Commands.argument("id", StringArgumentType.word()).executes(c -> {
            var order = StrajaRuntime.get().v2Mobilizations().find(StringArgumentType.getString(c, "id"));
            if (order == null) { c.getSource().sendFailure(refusal("straja.cmd.mobilization_unknown", "straja.remedy.fix_retry")); return 0; }
            c.getSource().sendSystemMessage(Component.literal(order.mobilizationId + " " + order.status + " " + order.stationId)); return 1;
        })));
        node.then(Commands.literal("authorize").then(Commands.argument("specialist", EntityArgument.player())
                .then(Commands.argument("station", StringArgumentType.word())
                        .then(Commands.argument("jurisdiction", StringArgumentType.word())
                                .then(Commands.argument("hours", IntegerArgumentType.integer(1))
                                        .executes(c -> {
                                            var order = StrajaRuntime.get().v2Mobilizations().authorize(
                                                    actor(c).uuid().toString(), target(c, "specialist").uuid().toString(),
                                                    StringArgumentType.getString(c, "station"),
                                                    StringArgumentType.getString(c, "jurisdiction"),
                                                    IntegerArgumentType.getInteger(c, "hours") * 3_600_000L,
                                                    "", "", AUDIT_SOURCE_COMMAND);
                                            c.getSource().sendSuccess(() -> Component.literal(
                                                    Tr.t("Mobilization %s authorized.", order.mobilizationId)), false);
                                            return 1;
                                        }))))));
        node.then(Commands.literal("muster").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Mobilizations().muster(actor(c).uuid().toString(), StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("activate").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Mobilizations().activate(actor(c).uuid().toString(), StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("end").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Mobilizations().demobilize(actor(c).uuid().toString(), StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("cancel").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> { StrajaRuntime.get().v2Mobilizations().cancel(actor(c).uuid().toString(),
                                StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "reason")); return done(c); }))));
        return node;
    }

    private static void addV2MissionCommands(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(Commands.literal("publish")
                .then(Commands.argument("beneficiary", EntityArgument.player())
                        .then(Commands.argument("type", StringArgumentType.word())
                                .then(Commands.argument("deadline", LongArgumentType.longArg())
                                        .then(Commands.argument("max", IntegerArgumentType.integer(1))
                                                .executes(c -> {
                                                    var mission = StrajaRuntime.get().v2Missions().publish(
                                                            actor(c).uuid().toString(), target(c, "beneficiary").uuid().toString(),
                                                            "hq", "", StringArgumentType.getString(c, "type"),
                                                            LongArgumentType.getLong(c, "deadline"),
                                                            IntegerArgumentType.getInteger(c, "max"));
                                                    c.getSource().sendSuccess(() -> Component.literal(Tr.t("Mission %s published.",
                                                            mission.id)), false);
                                                    return 1;
                                                }))))));
        node.then(Commands.literal("claim").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Missions().claim(actor(c).uuid().toString(), StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("begin").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Missions().begin(actor(c).uuid().toString(), StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("submit").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("evidence", StringArgumentType.greedyString())
                        .executes(c -> { StrajaRuntime.get().v2Missions().submit(actor(c).uuid().toString(),
                                StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "evidence")); return done(c); }))));
        node.then(Commands.literal("verify").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Missions().verify(actor(c).uuid().toString(), StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("reject-report").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> { StrajaRuntime.get().v2Missions().rejectReport(actor(c).uuid().toString(),
                                StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "reason")); return done(c); }))));
        node.then(Commands.literal("reassign").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("beneficiary", EntityArgument.player())
                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                .executes(c -> { StrajaRuntime.get().v2Missions().reassign(actor(c).uuid().toString(),
                                        StringArgumentType.getString(c, "id"), target(c, "beneficiary").uuid().toString(),
                                        StringArgumentType.getString(c, "reason")); return done(c); })))));
        node.then(Commands.literal("extend").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("hours", IntegerArgumentType.integer(1))
                        .executes(c -> { StrajaRuntime.get().v2Missions().extendDeadline(actor(c).uuid().toString(),
                                StringArgumentType.getString(c, "id"), IntegerArgumentType.getInteger(c, "hours") * 3_600_000L); return done(c); }))));
        node.then(Commands.literal("cancel").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> { StrajaRuntime.get().v2Missions().cancel(actor(c).uuid().toString(),
                                StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "reason")); return done(c); }))));
        node.then(Commands.literal("evidence").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("type", StringArgumentType.word())
                        .then(Commands.argument("reference", StringArgumentType.greedyString())
                                .executes(c -> { StrajaRuntime.get().v2Missions().addEvidence(
                                        actor(c).uuid().toString(), StringArgumentType.getString(c, "id"),
                                        StringArgumentType.getString(c, "type"), StringArgumentType.getString(c, "reference")); return done(c); })))));
        node.then(Commands.literal("generator").executes(c -> {
            c.getSource().sendSystemMessage(Component.literal(String.join(", ", StrajaRuntime.get().v2Generators().professions()))); return 1;
        }).then(Commands.literal("publish").then(Commands.argument("profession", StringArgumentType.word())
                .then(Commands.argument("beneficiary", EntityArgument.player())
                        .then(Commands.argument("offer", StringArgumentType.greedyString())
                                .executes(c -> {
                                    var mission = StrajaRuntime.get().v2Generators().publishFor(
                                            StringArgumentType.getString(c, "profession"), target(c, "beneficiary").uuid().toString(),
                                            "hq", "", StrajaRuntime.get().nowMillis(), StringArgumentType.getString(c, "offer"),
                                            StrajaRuntime.get().v2Missions());
                                    c.getSource().sendSuccess(() -> Component.literal(Tr.t("Offer %s published.",
                                            mission.id)), false); return 1;
                                }))))));
        node.then(Commands.literal("pool").executes(c -> {
            c.getSource().sendSystemMessage(Component.literal("Generator pool: "
                    + String.join(", ", StrajaRuntime.get().v2Generators().professions()))); return 1;
        }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2CampaignCommands() {
        var node = adminOnly(Commands.literal("campaign"));
        node.then(Commands.literal("create").then(Commands.argument("type", StringArgumentType.word())
                .then(Commands.argument("station", StringArgumentType.word())
                        .then(Commands.argument("jurisdiction", StringArgumentType.word())
                                .then(Commands.argument("hours", IntegerArgumentType.integer(1))
                                        .then(Commands.argument("quota", LongArgumentType.longArg(1))
                                                .executes(c -> {
                                                    long now = StrajaRuntime.get().nowMillis();
                                                    var campaign = StrajaRuntime.get().v2Campaigns().create(
                                                            actor(c).uuid().toString(), StringArgumentType.getString(c, "type"),
                                                            StringArgumentType.getString(c, "station"),
                                                            StringArgumentType.getString(c, "jurisdiction"), now,
                                                            now + IntegerArgumentType.getInteger(c, "hours") * 3_600_000L,
                                                            LongArgumentType.getLong(c, "quota"));
                                                    c.getSource().sendSuccess(() -> Component.literal(
                                                            Tr.t("Campaign %s created.", campaign.campaignId)), false);
                                                    return 1;
                                                })))))));
        node.then(Commands.literal("list").executes(c -> {
            for (var campaign : StrajaRuntime.get().v2Campaigns().all())
                c.getSource().sendSystemMessage(Component.literal(campaign.campaignId + " " + campaign.status + " "
                        + campaign.quantityAccepted + "/" + campaign.globalQuota));
            return 1;
        }));
        node.then(Commands.literal("show").then(Commands.argument("id", StringArgumentType.word()).executes(c -> {
            var campaign = StrajaRuntime.get().v2Campaigns().find(StringArgumentType.getString(c, "id"));
            if (campaign == null) { c.getSource().sendFailure(refusal("straja.cmd.campaign_unknown", "straja.remedy.fix_retry")); return 0; }
            c.getSource().sendSystemMessage(Component.literal(campaign.campaignId + " " + campaign.status + " quota=" + campaign.globalQuota)); return 1;
        })));
        node.then(Commands.literal("start").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Campaigns().start(actor(c).uuid().toString(),
                        StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("end").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Campaigns().end(actor(c).uuid().toString(),
                        StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("close").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> { StrajaRuntime.get().v2Campaigns().end(actor(c).uuid().toString(),
                        StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("cancel").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString())
                        .executes(c -> { StrajaRuntime.get().v2Campaigns().cancel(actor(c).uuid().toString(),
                                StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "reason")); return done(c); }))));
        node.then(Commands.literal("extend").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("hours", IntegerArgumentType.integer(1))
                        .executes(c -> { StrajaRuntime.get().v2Campaigns().extend(actor(c).uuid().toString(),
                        StringArgumentType.getString(c, "id"), IntegerArgumentType.getInteger(c, "hours") * 3_600_000L); return done(c); }))));
        node.then(Commands.literal("quota").then(Commands.argument("campaign", StringArgumentType.word())
                .then(Commands.argument("mission", StringArgumentType.word())
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("quantity", LongArgumentType.longArg(1))
                                        .then(Commands.argument("operation", StringArgumentType.word())
                                                .executes(c -> {
                                                    var reservation = StrajaRuntime.get().v2Campaigns().reserve(
                                                            StringArgumentType.getString(c, "campaign"),
                                                            StringArgumentType.getString(c, "mission"),
                                                            target(c, "player").uuid().toString(),
                                                            LongArgumentType.getLong(c, "quantity"),
                                                            StringArgumentType.getString(c, "operation"));
                                                    try {
                                                        StrajaRuntime.get().v2Missions().attachQuotaReservation(
                                                                actor(c).uuid().toString(),
                                                                StringArgumentType.getString(c, "mission"),
                                                                reservation.reservationId);
                                                    } catch (RuntimeException error) {
                                                        StrajaRuntime.get().v2Campaigns().release(reservation.reservationId);
                                                        throw error;
                                                    }
                                                    c.getSource().sendSuccess(() -> Component.literal(
                                                            Tr.t("Reservation %s created.",
                                                                    reservation.reservationId)), false);
                                                    return 1;
                                                })))))));
        node.then(Commands.literal("fulfill").then(Commands.argument("reservation", StringArgumentType.word())
                .then(Commands.argument("quantity", LongArgumentType.longArg(1))
                        .then(Commands.argument("operation", StringArgumentType.greedyString())
                                .executes(c -> {
                                    var reservation = StrajaRuntime.get().v2Campaigns().fulfill(
                                            StringArgumentType.getString(c, "reservation"),
                                            LongArgumentType.getLong(c, "quantity"),
                                            StringArgumentType.getString(c, "operation"));
                                    c.getSource().sendSuccess(() -> Component.literal(
                                            Tr.t("Quota delivery %s %s/%s", reservation.reservationId,
                                                    reservation.fulfilledQuantity,
                                                    reservation.reservedQuantity)), false);
                                    return 1;
                                })))));
        node.then(Commands.literal("release").then(Commands.argument("reservation", StringArgumentType.word())
                .executes(c -> {
                    var reservation = StrajaRuntime.get().v2Campaigns().release(
                            StringArgumentType.getString(c, "reservation"));
                    c.getSource().sendSuccess(() -> Component.literal(
                            Tr.t("Reservation %s released.", reservation.reservationId)), false);
                    return 1;
                })));
        node.then(Commands.literal("reservations").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> {
                    for (var reservation : StrajaRuntime.get().v2Campaigns().reservations(StringArgumentType.getString(c, "id")))
                        c.getSource().sendSystemMessage(Component.literal(reservation.reservationId + " "
                                + reservation.status + " " + reservation.fulfilledQuantity + "/" + reservation.reservedQuantity));
                    return 1;
                })));
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2SettlementCommands() {
        var node = adminOnly(Commands.literal("settlement"));
        node.then(Commands.literal("list").executes(c -> {
            for (var settlement : StrajaRuntime.get().v2Settlements().all())
                c.getSource().sendSystemMessage(Component.literal(settlement.settlementId + " " + settlement.playerUuid
                        + " " + settlement.status + " amount=" + settlement.amount));
            return 1;
        }));
        node.then(Commands.literal("show").then(Commands.argument("id", StringArgumentType.word()).executes(c -> {
            var settlement = StrajaRuntime.get().v2Settlements().find(StringArgumentType.getString(c, "id"));
            if (settlement == null) { c.getSource().sendFailure(refusal("straja.cmd.settlement_unknown", "straja.remedy.fix_retry")); return 0; }
            c.getSource().sendSystemMessage(Component.literal(settlement.settlementId + " " + settlement.status
                    + " " + settlement.amount + " " + settlement.settlementKey)); return 1;
        })));
        node.then(Commands.literal("review").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString()).executes(c -> {
                    StrajaRuntime.get().v2Settlements().markReview(StringArgumentType.getString(c, "id"),
                            StringArgumentType.getString(c, "reason")); return done(c);
                }))));
        node.then(Commands.literal("retry").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> {
                    String id = StringArgumentType.getString(c, "id");
                    var settlement = StrajaRuntime.get().v2Settlements().retry(id);
                    var player = StrajaRuntime.get().playerQueries().findPlayer(settlement.playerUuid);
                    if (player != null) StrajaRuntime.get().v2Settlements().payout(settlement, player);
                    return 1;
                })));
        node.then(Commands.literal("void").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("reason", StringArgumentType.greedyString()).executes(c -> {
                    StrajaRuntime.get().v2Settlements().voidSettlement(StringArgumentType.getString(c, "id"),
                            StringArgumentType.getString(c, "reason")); return done(c);
                }))));
        node.then(Commands.literal("reconcile").executes(c -> {
            int changed = StrajaRuntime.get().v2Settlements().reconcile();
            c.getSource().sendSystemMessage(Component.literal(Tr.t("Settlements reconciled: %s", changed)));
            return 1;
        }));
        return node;
    }

    private static com.dwurdy.straja.domain.model.CareerGrade parseGrade(CommandContext<CommandSourceStack> c, String name) {
        var grade = com.dwurdy.straja.domain.model.CareerGrade.of(
                StringArgumentType.getString(c, name).toUpperCase(java.util.Locale.ROOT));
        if (grade == null) throw new IllegalArgumentException(
                Tr.t("Unknown career grade. Grades: %s", names(com.dwurdy.straja.domain.model.CareerGrade.values())));
        return grade;
    }

    private static com.dwurdy.straja.domain.model.DocumentType parseDocumentType(CommandContext<CommandSourceStack> c, String name) {
        try { return com.dwurdy.straja.domain.model.DocumentType.valueOf(StringArgumentType.getString(c, name).toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException error) { throw new IllegalArgumentException(
                Tr.t("Unknown document type. Types: %s",
                        names(com.dwurdy.straja.domain.model.DocumentType.values()))); }
    }

    private static com.dwurdy.straja.domain.model.AppointmentType parseAppointmentType(
            CommandContext<CommandSourceStack> c, String name) {
        try {
            return com.dwurdy.straja.domain.model.AppointmentType.valueOf(
                    StringArgumentType.getString(c, name).toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException(Tr.t("Unknown appointment. Types: %s",
                    names(com.dwurdy.straja.domain.model.AppointmentType.values())));
        }
    }

    /** An appointment is revoked by its ID or, simpler to type, by its type. */
    private static String appointmentId(String subjectUuid, String idOrType) {
        var person = StrajaRuntime.get().v2Personnel().find(subjectUuid);
        if (person == null) return idOrType;
        return person.appointments.stream()
                .filter(a -> a.revokedAt == null && a.type.name().equalsIgnoreCase(idOrType))
                .map(a -> a.appointmentId).findFirst().orElse(idOrType);
    }

    private static String names(Enum<?>[] values) {
        return String.join(", ", java.util.Arrays.stream(values).map(Enum::name).toList());
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> enumArgument(
            String name, Enum<?>[] values) {
        return Commands.argument(name, StringArgumentType.word())
                .suggests((c, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                        java.util.Arrays.stream(values).map(Enum::name), builder));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> stationTemplate(String literalKey) {
        return Commands.argument("template", StringArgumentType.greedyString()).executes(c -> {
            String key = literalKey == null ? StringArgumentType.getString(c, "key") : literalKey;
            StrajaRuntime.get().v2Stations().setMessageTemplate(StringArgumentType.getString(c, "id"),
                    key, StringArgumentType.getString(c, "template"));
            return done(c);
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2StationCommands() {
        var node = adminOnly(Commands.literal("station"));
        node.then(Commands.literal("status").executes(c -> {
            var resolution = StrajaRuntime.get().v2Stations().resolve("hq", "", "");
            c.getSource().sendSystemMessage(Component.literal(resolution.available()
                    ? Tr.t("Active station: %s", resolution.station().stationId)
                    : Tr.t("Stations could not be resolved: %s", resolution.reason()))); return resolution.available() ? 1 : 0;
        }));
        node.then(Commands.literal("inventory").executes(c -> {
            var station = StrajaRuntime.get().v2Stations().get("hq");
            if (station == null) return 0;
            c.getSource().sendSystemMessage(Component.literal(Tr.t("Station %s inventory: %s",
                    station.stationId,
                    (station.inventoryAccounts.isEmpty() ? Tr.t("empty") : station.inventoryAccounts.toString()))));
            return 1;
        }));
        node.then(Commands.literal("budget").executes(c -> {
            var station = StrajaRuntime.get().v2Stations().get("hq");
            if (station == null) return 0;
            c.getSource().sendSystemMessage(Component.literal(Tr.t("Station %s budget: %s", station.stationId,
                    (station.budgetAccounts.isEmpty() ? Tr.t("empty") : station.budgetAccounts.toString()))));
            return 1;
        }));
        node.then(Commands.literal("validate").requires(CommandAccess.of("station validate"))
                .executes(c -> {
                    var errors = StrajaRuntime.get().v2Stations().validateFallbacks();
                    c.getSource().sendSystemMessage(Component.literal(errors.isEmpty() ? Tr.t("The stations are valid.") : String.join(", ", errors)));
                    return errors.isEmpty() ? 1 : 0;
                }));
        node.then(Commands.literal("create").requires(CommandAccess.of("station create"))
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(c -> { StrajaRuntime.get().v2Stations().create(
                                        StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "name")); return done(c); }))));
        node.then(Commands.literal("remove").requires(CommandAccess.of("station remove"))
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(c -> { StrajaRuntime.get().v2Stations().remove(StringArgumentType.getString(c, "id")); return done(c); })));
        node.then(Commands.literal("set-fallback").requires(CommandAccess.of("station set-fallback"))
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("fallback", StringArgumentType.word())
                                .executes(c -> { StrajaRuntime.get().v2Stations().setFallback(
                                        StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "fallback")); return done(c); }))));
        node.then(Commands.literal("set-jurisdiction").requires(CommandAccess.of("station set-jurisdiction"))
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("jurisdiction", StringArgumentType.greedyString())
                                .executes(c -> { StrajaRuntime.get().v2Stations().setJurisdictions(
                                 StringArgumentType.getString(c, "id"), java.util.List.of(StringArgumentType.getString(c, "jurisdiction"))); return done(c); }))));
        node.then(Commands.literal("set-location").requires(CommandAccess.of("station set-location"))
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("role", StringArgumentType.word())
                                .executes(c -> {
                                    PlayerGateway player = actor(c);
                                    var location = new com.dwurdy.straja.domain.model.SetupData.Location();
                                    location.dimension = player.dimension(); location.x = player.x();
                                    location.y = player.y(); location.z = player.z();
                                    StrajaRuntime.get().v2Stations().setLocation(
                                            StringArgumentType.getString(c, "id"),
                                            StringArgumentType.getString(c, "role"), location);
                                    return done(c);
                                }))));
        var templateStation = Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("key", StringArgumentType.word()).then(stationTemplate(null)));
        // StationService lets these FAQ substitutions be overridden alongside dotted message keys.
        for (String key : List.of("{receptionist}", "{secretariat}", "{armorer}", "{trainer}",
                "{commissionerOffice}", "{prison}")) {
            templateStation.then(Commands.literal(key).then(stationTemplate(key)));
        }
        node.then(Commands.literal("set-message-template").requires(CommandAccess.of("station set-message-template"))
                .then(templateStation));
        node.then(Commands.literal("bind-npc").requires(CommandAccess.of("station bind-npc"))
                .then(Commands.argument("npc", StringArgumentType.word())
                        .then(Commands.argument("station", StringArgumentType.word())
                                .executes(c -> { StrajaRuntime.get().npcs().bindStation(
                                        StringArgumentType.getString(c, "npc"), StringArgumentType.getString(c, "station")); return 1; }))));
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2DoctorCommands() {
        var node = adminOnly(Commands.literal("doctor"));
        node.then(Commands.literal("consistency").executes(c -> {
            return doctorReport(c);
        }));
        for (String check : new String[]{"operations", "equipment", "settlements", "stations", "outbox"})
            node.then(Commands.literal(check).executes(c -> doctorReport(c, check)));
        return node;
    }

    private static int doctorReport(CommandContext<CommandSourceStack> c) {
        return doctorReport(c, "consistency");
    }

    private static int doctorReport(CommandContext<CommandSourceStack> c, String section) {
        var issues = StrajaRuntime.get().v2Consistency().check(section);
        c.getSource().sendSystemMessage(Component.literal(issues.isEmpty()
                ? "Doctor: OK" : "Doctor: " + String.join(", ", issues)));
        return issues.isEmpty() ? 1 : 0;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> v2OutboxCommands() {
        var node = adminOnly(Commands.literal("outbox"));
        node.then(Commands.literal("status").executes(c -> {
            c.getSource().sendSystemMessage(Component.literal("Outbox pending: " + StrajaRuntime.get().v2Outbox().pending().size()));
            return 1;
        }));
        node.then(Commands.literal("pending").executes(c -> {
            for (var event : StrajaRuntime.get().v2Outbox().pending())
                c.getSource().sendSystemMessage(Component.literal(event.eventId + " " + event.eventType + " " + event.status));
            return 1;
        }));
        node.then(Commands.literal("retry").then(Commands.argument("id", StringArgumentType.word())
                .executes(c -> StrajaRuntime.get().v2Outbox().retry(StringArgumentType.getString(c, "id")) ? 1 : 0)));
        node.then(Commands.literal("dead-letter").executes(c -> {
            for (var event : StrajaRuntime.get().v2Outbox().deadLetters())
                c.getSource().sendSystemMessage(Component.literal(event.eventId + " " + event.eventType + " attempts=" + event.attempts));
            return 1;
        }));
        node.then(Commands.literal("test").requires(CommandAccess.of("outbox test")).executes(c -> {
            String key = "outbox-test:" + StrajaRuntime.get().nowMillis();
            var event = StrajaRuntime.get().v2Outbox().enqueue("MAJOR_INCIDENT", key,
                    new com.dwurdy.straja.application.service.OutboxService.SafePayload(
                            "{\"eventType\":\"MAJOR_INCIDENT\",\"aggregateId\":\"OUTBOX_TEST\",\"title\":\"outbox test\",\"severity\":\"TEST\"}"));
            c.getSource().sendSystemMessage(Component.literal("Outbox test enqueued: " + event.eventId));
            return 1;
        }));
        return node;
    }

    private static int adminActor(CommandContext<CommandSourceStack> ctx,
                                  java.util.function.Consumer<PlayerGateway> op) {
        op.accept(actor(ctx));
        return 1;
    }

    /** Pure policy facade kept separate so command-surface tests need no MC runtime. */
    static final class CommandPolicy {
        private CommandPolicy() {}

        static boolean isAdminOnly(String command) {
            return CommandPermissions.isAdminOnly(command);
        }

        static int permissionLevel(String command) {
            return CommandPermissions.permissionLevel(command);
        }

        /** One advertised command + its lang description key — the pairing is structural, not positional. */
        record PlayerHelpEntry(String command, String descKey) {}

        private static final List<PlayerHelpEntry> PLAYER_HELP_ENTRIES = List.of(
                new PlayerHelpEntry("/straja status", "straja.help.player.cmd.status"),
                new PlayerHelpEntry("/straja rules", "straja.help.player.cmd.rules"),
                new PlayerHelpEntry("/straja license", "straja.help.player.cmd.license"),
                new PlayerHelpEntry("/straja inspect", "straja.help.player.cmd.inspect"),
                new PlayerHelpEntry("/straja frisk", "straja.help.player.cmd.frisk"),
                new PlayerHelpEntry("/straja surrender", "straja.help.player.cmd.surrender"),
                new PlayerHelpEntry("/straja denounce", "straja.help.player.cmd.denounce"),
                new PlayerHelpEntry("/straja dispatch", "straja.help.player.cmd.dispatch"),
                new PlayerHelpEntry("/straja manhunt", "straja.help.player.cmd.manhunt"),
                new PlayerHelpEntry("/straja transfer", "straja.help.player.cmd.transfer"),
                new PlayerHelpEntry("/straja bribe", "straja.help.player.cmd.bribe"),
                new PlayerHelpEntry("/straja search", "straja.help.player.cmd.search"),
                new PlayerHelpEntry("/straja board", "straja.help.player.cmd.board"),
                new PlayerHelpEntry("/straja job", "straja.help.player.cmd.job"),
                new PlayerHelpEntry("/straja trade", "straja.help.player.cmd.trade"),
                new PlayerHelpEntry("/straja iou", "straja.help.player.cmd.iou"),
                new PlayerHelpEntry("/straja parole", "straja.help.player.cmd.parole"),
                new PlayerHelpEntry("/straja stop", "straja.help.player.cmd.stop"));

        /** Commands advertised by the player orientation — all must stay permission-0. */
        static List<PlayerHelpEntry> playerHelpEntries() {
            return PLAYER_HELP_ENTRIES;
        }

        static List<String> playerHelpCommands() {
            return PLAYER_HELP_ENTRIES.stream().map(PlayerHelpEntry::command).toList();
        }

        /** Every lang key the player orientation resolves — pinned for the lang-parity test. */
        static List<String> playerHelpKeys() {
            var keys = new java.util.ArrayList<>(List.of(
                    "straja.help.player.intro",
                    "straja.help.player.first_step"));
            for (var entry : PLAYER_HELP_ENTRIES) keys.add(entry.descKey());
            keys.add("straja.help.player.faq");
            return List.copyOf(keys);
        }

        static List<String> helpLines(boolean admin) {
            if (!admin) {
                return List.of(
                        Tr.t("/straja help: guide for players"),
                        Tr.t("/straja status: your status and rank"),
                        Tr.t("/straja rules: the rules"),
                        Tr.t("/straja stop: end your shift"));
            }
            return List.of(
                    Tr.t("§lStraja: admin help"),
                    Tr.t("Details: /straja <command> help"),
                    Tr.t("OP 3: backup, recruitment, personnel, operations and archive"),
                    Tr.t("OP 4: setup, policy, migration, NPCs, debug and test"),
                    "/straja status | rules | stop",
                    Tr.t("/straja help | this index; /straja <command> help | details"),
                    "/straja invite|recruit|quiz | promote|demote|suspend|fire|reinstate",
                    "/straja start|special|resign|rejoin | salary|coins|food|kit|merit",
                    "/straja report|message|request <text> | inbox",
                    "/straja mission|cuffs|prison|fine|complaint|room|archive|identity",
                    "/straja inspector|transporter grant|revoke|list | artifact check|revoke [OP 3]",
                    "/straja emergency ... | poster add|remove|list [OP 3]",
                    "/straja checkpoint add|remove ... | set-checkpoint | set-mission-time | set-location [OP 4]",
                    "/straja setup ... | policy ... | migrate ... | npc ... | debug ... | test ... [OP 4]");
        }
    }
}
