package com.dwurdy.straja.adapter.in.command;

import com.dwurdy.straja.adapter.in.test.VirtualPlayerGateway;
import com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.domain.model.GuardState;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.BoloAuthority;
import com.dwurdy.straja.domain.model.CustodyState;
import com.dwurdy.straja.domain.model.CustodyStatus;
import com.dwurdy.straja.domain.model.PlayerCondition;
import com.dwurdy.straja.domain.model.RestraintStatus;
import com.dwurdy.straja.domain.model.Sentence;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.network.chat.Component;

/**
 * /straja test * — deterministic, console-first test surface. Hard-gated by
 * testing.enableTestCommands (local environments only) and permission level 4.
 * Virtual players are synthetic {@link PlayerGateway} implementations, so the
 * same application services and permission checks run as for real players.
 */
final class TestCommands {
    private TestCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        // Keep permission in the advertised tree and retain the runtime's
        // configured/local gates in gated() for direct or stale-client calls.
        var test = StrajaCommands.adminOnly(Commands.literal("test"));

        test.then(Commands.literal("create-player")
                .then(Commands.argument("name", StringArgumentType.word())
                        .executes(ctx -> {
                            var runtime = gated(ctx);
                            if (runtime == null) return 0;
                            String name = StringArgumentType.getString(ctx, "name");
                            var player = runtime.testPlayers().create(name);
                            send(ctx, "virtual player " + name + " uuid=" + player.uuid());
                            return 1;
                        })));

        test.then(Commands.literal("remove-player")
                .then(Commands.argument("name", StringArgumentType.word())
                        .executes(ctx -> {
                            var runtime = gated(ctx);
                            if (runtime == null) return 0;
                            boolean removed = runtime.testPlayers().remove(StringArgumentType.getString(ctx, "name"));
                            send(ctx, removed ? "removed" : "unknown virtual player");
                            return removed ? 1 : 0;
                        })));

        test.then(Commands.literal("list-players")
                .executes(ctx -> {
                    var runtime = gated(ctx);
                    if (runtime == null) return 0;
                    var players = runtime.testPlayers().all();
                    if (players.isEmpty()) { send(ctx, "no virtual players"); return 1; }
                    for (var p : players) {
                        send(ctx, p.name() + " uuid=" + p.uuid() + " pos=" + fmt(p.x(), p.y(), p.z()));
                    }
                    return 1;
                }));

        test.then(Commands.literal("reset")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> {
                            var runtime = gated(ctx);
                            if (runtime == null) return 0;
                            var player = player(ctx, runtime);
                            if (player == null) return 0;
                            runtime.players().save(player.uuid(), new GuardState());
                            send(ctx, "state reset for " + player.name());
                            return 1;
                        })));

        test.then(Commands.literal("reset-all")
                .executes(ctx -> {
                    var runtime = gated(ctx);
                    if (runtime == null) return 0;
                    for (var p : runtime.testPlayers().all()) {
                        runtime.players().save(p.uuid(), new GuardState());
                        p.clearLog();
                    }
                    var testStore = runtime.context().test().read();
                    testStore.debugCommissionerUuid = "";
                    runtime.context().test().write(testStore);
                    long now = System.currentTimeMillis();
                    for (var p : runtime.testPlayers().all()) {
                        var rec = runtime.v2Personnel().find(p.uuid().toString());
                        if (rec == null) continue;
                        var activeIds = new java.util.ArrayList<String>();
                        for (var appt : rec.appointments) {
                            if (appt != null
                                    && appt.type == com.dwurdy.straja.domain.model.AppointmentType.COMMISSIONER
                                    && appt.activeAt(now)) {
                                activeIds.add(appt.appointmentId);
                            }
                        }
                        for (String apptId : activeIds) {
                            runtime.v2Personnel().revokeAppointmentInternal(
                                    "reset-all", rec.playerUuid, apptId);
                        }
                    }
                    // Real players keep no state across scenarios either: an
                    // application filed in one would hide it in the next, and a
                    // leftover held item (e.g. an arrest proces-verbal) would
                    // poison the next journey's held-slot and NPC interactions.
                    for (var online : ctx.getSource().getServer().getPlayerList().getPlayers()) {
                        online.getInventory().clearContent();
                        runtime.players().save(online.getUUID(), new GuardState());
                    }
                    // An escape stays on the prisoner's record and blocks parole
                    // for paroleCleanHours, so the next scenario must not see it.
                    var register = runtime.context().prisonerRegister().read();
                    for (var online : ctx.getSource().getServer().getPlayerList().getPlayers()) {
                        var record = register.prisoner(online.getUUID().toString());
                        if (record != null) record.lastEscapeAt = 0;
                    }
                    runtime.context().prisonerRegister().write(register);
                    send(ctx, "all virtual player state reset; online state and inventories cleared");
                    return 1;
                }));

        test.then(Commands.literal("set-rank")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("rank", IntegerArgumentType.integer(0, 4))
                                .executes(ctx -> {
                                    var runtime = gated(ctx);
                                    if (runtime == null) return 0;
                                    if (!runtime.policies().debugAllowGrantRank) {
                                        ctx.getSource().sendFailure(Component.literal(
                                                "Granting ranks via the test surface is disabled (debug.allowGrantRank=false)."));
                                        return 0;
                                    }
                                    var player = player(ctx, runtime);
                                    if (player == null) return 0;
                                    GuardState state = runtime.players().state(player.uuid());
                                    state.rank = IntegerArgumentType.getInteger(ctx, "rank");
                                    state.invited = true;
                                    state.quizPassed = state.rank >= 1;
                                    runtime.players().save(player.uuid(), state);
                                    send(ctx, "rank=" + state.rank + " for " + player.name());
                                    return 1;
                                }))));

        test.then(Commands.literal("desk-actions")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> {
                            var runtime = gated(ctx);
                            if (runtime == null) return 0;
                            var online = ctx.getSource().getServer().getPlayerList()
                                    .getPlayerByName(StringArgumentType.getString(ctx, "id"));
                            if (online == null) {
                                ctx.getSource().sendFailure(Component.literal("not online"));
                                return 0;
                            }
                            if (!(online.containerMenu
                                    instanceof com.dwurdy.straja.adapter.in.menu.DeskGuiMenu desk)) {
                                ctx.getSource().sendFailure(Component.literal("no desk open"));
                                return 0;
                            }
                            for (String line : desk.describePageButtons()) {
                                send(ctx, line);
                            }
                            return 1;
                        })));

        test.then(Commands.literal("give")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("item",
                                        net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggestResource(
                                        net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet(), b))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                        .executes(ctx -> {
                                            var runtime = gated(ctx);
                                            if (runtime == null) return 0;
                                            var player = player(ctx, runtime);
                                            if (player == null) return 0;
                                            var spec = ItemSpec.of(
                                                    net.minecraft.commands.arguments.ResourceLocationArgument
                                                            .getId(ctx, "item").toString(),
                                                    IntegerArgumentType.getInteger(ctx, "count"));
                                            if (!player.giveVerified(spec)) {
                                                ctx.getSource().sendFailure(Component.literal("no room"));
                                                return 0;
                                            }
                                            send(ctx, "gave " + spec.count() + "x " + spec.id() + " to " + player.name());
                                            return 1;
                                        })))));

        test.then(Commands.literal("move")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("x", DoubleArgumentType.doubleArg())
                                .then(Commands.argument("y", DoubleArgumentType.doubleArg())
                                        .then(Commands.argument("z", DoubleArgumentType.doubleArg())
                                                .executes(ctx -> {
                                                    var runtime = gated(ctx);
                                                    if (runtime == null) return 0;
                                                    var player = virtual(ctx, runtime);
                                                    if (player == null) return 0;
                                                    player.moveTo(DoubleArgumentType.getDouble(ctx, "x"),
                                                            DoubleArgumentType.getDouble(ctx, "y"),
                                                            DoubleArgumentType.getDouble(ctx, "z"));
                                                    send(ctx, player.name() + " moved");
                                                    return 1;
                                                }))))));

        test.then(Commands.literal("teleport")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("x", DoubleArgumentType.doubleArg())
                                .then(Commands.argument("y", DoubleArgumentType.doubleArg())
                                        .then(Commands.argument("z", DoubleArgumentType.doubleArg())
                                                .executes(ctx -> {
                                                    var runtime = gated(ctx);
                                                    if (runtime == null) return 0;
                                                    var player = player(ctx, runtime);
                                                    if (player == null) return 0;
                                                    player.teleport("minecraft:overworld",
                                                            DoubleArgumentType.getDouble(ctx, "x"),
                                                            DoubleArgumentType.getDouble(ctx, "y"),
                                                            DoubleArgumentType.getDouble(ctx, "z"));
                                                    send(ctx, player.name() + " teleported");
                                                    return 1;
                                                }))))));

        // Duty lifecycle driven through the real GuardService.
        test.then(Commands.literal("start-duty")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().startDuty(player(ctx, runtime))))));
        test.then(Commands.literal("stop-duty")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().stopDuty(player(ctx, runtime))))));
        test.then(Commands.literal("checkpoint")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("cp", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.guards().checkpoint(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "cp")))))));

        test.then(Commands.literal("recruit")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().recruit(player(ctx, runtime))))));
        test.then(Commands.literal("apply")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().applyForStraja(player(ctx, runtime))))));
        test.then(Commands.literal("join-request")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("profession", StringArgumentType.word())
                                .then(Commands.argument("reason", StringArgumentType.greedyString())
                                        .executes(ctx -> run(ctx, runtime -> {
                                            var req = runtime.v2JoinRequests().submit(
                                                    player(ctx, runtime).uuid().toString(),
                                                    StringArgumentType.getString(ctx, "profession"),
                                                    StringArgumentType.getString(ctx, "reason"));
                                            send(ctx, req == null ? "join-request refused"
                                                    : "join-request=" + req.requestId + " " + req.status);
                                        }))))));
        test.then(Commands.literal("join-list")
                .executes(ctx -> run(ctx, runtime -> {
                    for (var req : runtime.v2JoinRequests().pending())
                        send(ctx, req.requestId + " " + req.subjectUuid + " " + req.profession
                                + " " + req.status + " v" + req.version);
                })));
        test.then(Commands.literal("token")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("action", StringArgumentType.greedyString())
                                .executes(ctx -> run(ctx, runtime -> send(ctx, "token="
                                        + com.dwurdy.straja.adapter.in.npc.NpcInteractionService
                                                .issueToolActionToken(player(ctx, runtime).uuid(),
                                                        StringArgumentType.getString(ctx,
                                                                "action"))))))));
        test.then(Commands.literal("faction")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "faction=" + runtime.guards().declareNativeFaction(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "name"))))))));
        test.then(Commands.literal("specialization")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .then(Commands.argument("op", StringArgumentType.word())
                                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                        "specialization=" + runtime.guards().setSpecialization(
                                                                player(ctx, runtime),
                                                                playerArg(ctx, runtime, "target"),
                                                                StringArgumentType.getString(ctx, "name"),
                                                                "add".equalsIgnoreCase(StringArgumentType
                                                                        .getString(ctx, "op")))))))))));
        test.then(Commands.literal("quiz")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("answer", StringArgumentType.greedyString())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.guards().quiz(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "answer")))))));
        test.then(Commands.literal("set-blocks")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("blocks", IntegerArgumentType.integer(0))
                                .executes(ctx -> {
                                    var runtime = gated(ctx);
                                    if (runtime == null) return 0;
                                    var player = player(ctx, runtime);
                                    if (player == null) return 0;
                                    GuardState state = runtime.players().state(player.uuid());
                                    state.serviceBlocks = IntegerArgumentType.getInteger(ctx, "blocks");
                                    runtime.players().save(player.uuid(), state);
                                    send(ctx, "serviceBlocks=" + state.serviceBlocks + " for " + player.name());
                                    return 1;
                                }))));
        test.then(Commands.literal("training-progress")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().showProgress(player(ctx, runtime))))));
        test.then(Commands.literal("training-promote")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().requestPromotion(player(ctx, runtime))))));
        test.then(Commands.literal("training-manual")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().giveManual(player(ctx, runtime))))));
        test.then(Commands.literal("salary")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().salary(player(ctx, runtime))))));
        test.then(Commands.literal("food")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().food(player(ctx, runtime))))));
        test.then(Commands.literal("kit")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().kit(player(ctx, runtime))))));
        test.then(Commands.literal("resign")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("action", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.guards().resign(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "action")))))));
        test.then(Commands.literal("rejoin")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().rejoin(player(ctx, runtime))))));

        test.then(Commands.literal("advance-time")
                .then(Commands.argument("seconds", IntegerArgumentType.integer(0))
                        .executes(ctx -> {
                            var runtime = gated(ctx);
                            if (runtime == null) return 0;
                            long seconds = IntegerArgumentType.getInteger(ctx, "seconds");
                            runtime.clock().advance(seconds * 1000L);
                            // Immediately tick virtual players so accrual applies now.
                            for (var p : runtime.testPlayers().all()) {
                                runtime.guards().tickPlayerDuty(p);
                            }
                            send(ctx, "clock advanced by " + seconds + "s");
                            return 1;
                        })));

        test.then(Commands.literal("rp-expansion-flow")
                .executes(ctx -> runRpExpansionFlow(ctx)));

        test.then(Commands.literal("dump-state")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> {
                            var runtime = gated(ctx);
                            if (runtime == null) return 0;
                            var player = player(ctx, runtime);
                            if (player == null) return 0;
                            GuardState state = runtime.players().state(player.uuid());
                            send(ctx, "uuid=" + player.uuid()
                                    + " rank=" + state.rank
                                    + " invited=" + state.invited
                                    + " quizPassed=" + state.quizPassed
                                    + " duty=" + state.duty
                                    + " mode=" + state.mode
                                    + " patrol=" + state.patrolState
                                    + " blocks=" + state.serviceBlocks
                                    + " salary=" + state.unpaidSalary
                                    + " requisition=" + state.requisitionPoints
                                    + " suspended=" + state.suspended
                                    + " fired=" + state.fired
                                    + " resigned=" + state.resigned);
                            return 1;
                        })));

        test.then(Commands.literal("inventory")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> {
                            var runtime = gated(ctx);
                            if (runtime == null) return 0;
                            var player = virtual(ctx, runtime);
                            if (player == null) return 0;
                            var contents = player.virtualInventory().contents();
                            if (contents.isEmpty()) { send(ctx, "inventory empty"); return 1; }
                            for (var stack : contents) {
                                send(ctx, stack.count() + "x " + stack.id()
                                        + (stack.customData().isEmpty() ? "" : " " + stack.customData()));
                            }
                            return 1;
                        })));

        test.then(Commands.literal("tell-log")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> {
                            var runtime = gated(ctx);
                            if (runtime == null) return 0;
                            var player = virtual(ctx, runtime);
                            if (player == null) return 0;
                            var log = player.messageLog();
                            if (log.isEmpty()) { send(ctx, "no messages"); return 1; }
                            int shown = 0;
                            for (int i = log.size() - 1; i >= 0 && shown < 20; i--, shown++) {
                                send(ctx, log.get(i));
                            }
                            return 1;
                        })));

        // Setup: delegate to the real commissioner-gated service calls with
        // the virtual player acting through the debug-commissioner override.
        test.then(Commands.literal("set-commissioner")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> {
                            var runtime = gated(ctx);
                            if (runtime == null) return 0;
                            var player = player(ctx, runtime);
                            if (player == null) return 0;
                            var store = runtime.context().test().read();
                            store.debugCommissionerUuid = player.uuid().toString();
                            runtime.context().test().write(store);
                            send(ctx, "debug commissioner = " + player.name());
                            return 1;
                        })));

        test.then(Commands.literal("appoint-commissioner")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.guards().setupCommissioner(
                                                player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "target")))))));

        test.then(Commands.literal("set-checkpoint")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("cp", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.guards().setCheckpoint(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "cp")))))));

        test.then(Commands.literal("set-mission-time")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("cp", StringArgumentType.word())
                                .then(Commands.argument("minutes", IntegerArgumentType.integer())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.guards().setMissionTime(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "cp"),
                                                        IntegerArgumentType.getInteger(ctx, "minutes"))))))));

        test.then(Commands.literal("set-location")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.guards().setLocation(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "name")))))));

        test.then(Commands.literal("setup")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().showSetup(player(ctx, runtime),
                                        runtime.setupProbes())))));

        test.then(Commands.literal("setup-here")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().setupLocationsHere(player(ctx, runtime))))));

        test.then(Commands.literal("setup-patrol")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.guards().setupPatrol(player(ctx, runtime))))));

        test.then(Commands.literal("policy-list")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.policyConfig().list(player(ctx, runtime))))));

        test.then(Commands.literal("policy-get")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("key", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.policyConfig().get(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "key")))))));

        test.then(Commands.literal("policy-set")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("key", StringArgumentType.word())
                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.policyConfig().set(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "key"),
                                                        StringArgumentType.getString(ctx, "value"))))))));

        test.then(Commands.literal("policy-reset")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("key", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.policyConfig().reset(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "key")))))));

        // missions
        test.then(Commands.literal("select-slot")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0))
                                .executes(ctx -> run(ctx, runtime -> {
                                    var p = virtual(ctx, runtime);
                                    if (p != null) p.selectSlot(IntegerArgumentType.getInteger(ctx, "slot"));
                                })))));

        test.then(Commands.literal("mission-create")
                .then(Commands.argument("issuer", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .then(Commands.argument("minutes", IntegerArgumentType.integer())
                                        .then(Commands.argument("reward", IntegerArgumentType.integer(0))
                                                .then(Commands.argument("objective", StringArgumentType.greedyString())
                                                        .executes(ctx -> run(ctx, runtime ->
                                                                runtime.missions().createMission(
                                                                        playerArg(ctx, runtime, "issuer"),
                                                                        resolveVirtual(ctx, runtime, "target"),
                                                                        IntegerArgumentType.getInteger(ctx, "minutes"),
                                                                        StringArgumentType.getString(ctx, "objective"),
                                                                        IntegerArgumentType.getInteger(ctx, "reward"))))))))));

        test.then(Commands.literal("mission-give")
                .then(Commands.argument("issuer", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> {
                                    var ok = runtime.missions().give(playerArg(ctx, runtime, "issuer"),
                                            resolveVirtual(ctx, runtime, "target"));
                                    send(ctx, "give=" + ok);
                                })))));

        test.then(Commands.literal("mission-issue")
                .then(Commands.argument("issuer", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "issue=" + runtime.missionRoleplay().issueDraft(
                                                playerArg(ctx, runtime, "issuer"),
                                                resolveVirtual(ctx, runtime, "target"))))))));
        test.then(Commands.literal("mission-invite")
                .then(Commands.argument("issuer", StringArgumentType.word())
                        .then(Commands.argument("mid", StringArgumentType.word())
                                .then(Commands.argument("target", StringArgumentType.word())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.missions().invite(playerArg(ctx, runtime, "issuer"),
                                                        StringArgumentType.getString(ctx, "mid"),
                                                        resolveVirtual(ctx, runtime, "target"))))))));

        test.then(Commands.literal("mission-draft")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("action", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> {
                                    var p = player(ctx, runtime);
                                    var m = runtime.missions();
                                    switch (StringArgumentType.getString(ctx, "action")) {
                                        case "status" -> m.draftStatus(p);
                                        case "sign" -> m.draftSign(p);
                                        case "package" -> m.draftPackage(p);
                                        default -> send(ctx, "unknown draft action");
                                    }
                                }))
                                .then(Commands.argument("minutes", IntegerArgumentType.integer())
                                        .then(Commands.argument("start", NbtPathArgument.nbtPath())
                                                .then(Commands.argument("reward", IntegerArgumentType.integer(0))
                                                        .then(Commands.argument("objective", StringArgumentType.greedyString())
                                                                .executes(ctx -> run(ctx, runtime ->
                                                                        runtime.missions().draftWrite(player(ctx, runtime),
                                                                                IntegerArgumentType.getInteger(ctx, "minutes"),
                                                                                NbtPathArgument.getPath(ctx, "start").toString(),
                                                                                IntegerArgumentType.getInteger(ctx, "reward"),
                                                                                -1,
                                                                                StringArgumentType.getString(ctx, "objective")))))))))));

        // §13 mission templates
        test.then(Commands.literal("template-list")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.missions().templateList(player(ctx, runtime))))
                        .then(Commands.literal("all")
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.missions().templateListAll(player(ctx, runtime)))))));
        test.then(Commands.literal("template-create")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("name", StringArgumentType.word())
                                .then(Commands.argument("minrank", IntegerArgumentType.integer(1, 4))
                                        .then(Commands.argument("hours", DoubleArgumentType.doubleArg())
                                                .then(Commands.argument("risk", DoubleArgumentType.doubleArg())
                                                        .then(Commands.argument("maxpaid", IntegerArgumentType.integer(1))
                                                                .then(Commands.argument("deadline", IntegerArgumentType.integer(1))
                                                                        .then(Commands.argument("patrol", BoolArgumentType.bool())
                                                                                .then(Commands.argument("objective", StringArgumentType.greedyString())
                                                                                        .executes(ctx -> run(ctx, runtime ->
                                                                                                runtime.missions().templateCreate(player(ctx, runtime),
                                                                                                        StringArgumentType.getString(ctx, "name"),
                                                                                                        IntegerArgumentType.getInteger(ctx, "minrank"),
                                                                                                        DoubleArgumentType.getDouble(ctx, "hours"),
                                                                                                        DoubleArgumentType.getDouble(ctx, "risk"),
                                                                                                        IntegerArgumentType.getInteger(ctx, "maxpaid"),
                                                                                                        IntegerArgumentType.getInteger(ctx, "deadline"),
                                                                                                        StringArgumentType.getString(ctx, "objective"),
                                                                                                        BoolArgumentType.getBool(ctx, "patrol"))))))))))))));
        test.then(Commands.literal("template-set")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("tid", StringArgumentType.word())
                                .then(Commands.argument("field", StringArgumentType.word())
                                        .then(Commands.argument("value", StringArgumentType.greedyString())
                                                .executes(ctx -> run(ctx, runtime ->
                                                        runtime.missions().templateSet(player(ctx, runtime),
                                                                StringArgumentType.getString(ctx, "tid"),
                                                                StringArgumentType.getString(ctx, "field"),
                                                                StringArgumentType.getString(ctx, "value")))))))));
        test.then(Commands.literal("template-toggle")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("tid", StringArgumentType.word())
                                .then(Commands.argument("enabled", BoolArgumentType.bool())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.missions().templateSetEnabled(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "tid"),
                                                        BoolArgumentType.getBool(ctx, "enabled"))))))));
        test.then(Commands.literal("template-duplicate")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("tid", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.missions().templateDuplicate(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "tid")))))));
        test.then(Commands.literal("draft-template")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("tid", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.missions().draftFromTemplate(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "tid")))))));
        test.then(Commands.literal("draft-adjust")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("hours", StringArgumentType.word())
                                .then(Commands.argument("risk", StringArgumentType.word())
                                        .then(Commands.argument("reward", StringArgumentType.word())
                                                .then(Commands.argument("reason", StringArgumentType.greedyString())
                                                        .executes(ctx -> run(ctx, runtime ->
                                                                runtime.missions().draftAdjust(player(ctx, runtime),
                                                                        StringArgumentType.getString(ctx, "hours"),
                                                                        StringArgumentType.getString(ctx, "risk"),
                                                                        StringArgumentType.getString(ctx, "reward"),
                                                                        StringArgumentType.getString(ctx, "reason")))))
                                                .executes(ctx -> run(ctx, runtime ->
                                                        runtime.missions().draftAdjust(player(ctx, runtime),
                                                                StringArgumentType.getString(ctx, "hours"),
                                                                StringArgumentType.getString(ctx, "risk"),
                                                                StringArgumentType.getString(ctx, "reward"), ""))))))));

        for (String op : new String[]{"mission-join", "mission-accept", "mission-decline",
                "mission-claim", "mission-recover"}) {
            test.then(Commands.literal(op)
                    .then(Commands.argument("id", StringArgumentType.word())
                            .then(Commands.argument("mid", StringArgumentType.word())
                                    .executes(ctx -> run(ctx, runtime -> {
                                        var m = runtime.missions();
                                        var p = player(ctx, runtime);
                                        var mid = StringArgumentType.getString(ctx, "mid");
                                        switch (op) {
                                            case "mission-join" -> m.join(p, mid);
                                            case "mission-accept" -> m.accept(p, mid);
                                            case "mission-decline" -> m.decline(p, mid);
                                            case "mission-claim" -> m.claimReward(p, mid);
                                            case "mission-recover" -> m.recoverReward(p, mid);
                                            default -> {}
                                        }
                                    })))));
        }
        test.then(Commands.literal("mission-report")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("mid", StringArgumentType.word())
                                .then(Commands.argument("text", StringArgumentType.greedyString())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.missions().report(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "mid"),
                                                        StringArgumentType.getString(ctx, "text"))))))));
        test.then(Commands.literal("mission-fail")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("mid", StringArgumentType.word())
                                .then(Commands.argument("text", StringArgumentType.greedyString())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.missions().fail(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "mid"),
                                                        StringArgumentType.getString(ctx, "text"))))))));
        test.then(Commands.literal("mission-complete")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("mid", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.missions().complete(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "mid")))))));
        test.then(Commands.literal("mission-list")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.missions().list(player(ctx, runtime))))));
        test.then(Commands.literal("mission-dump")
                .executes(ctx -> run(ctx, runtime -> {
                    var store = runtime.context().missions().read();
                    for (var m : store.missions) {
                        send(ctx, runtime.missions().summary(m));
                    }
                    send(ctx, "missions=" + store.missions.size()
                            + " budgets=" + store.rewardBudgets);
                })));

        // custody / restraints
        test.then(Commands.literal("cuffs-item")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.custody().giveCuffs(player(ctx, runtime))))));
        test.then(Commands.literal("cuffs-request")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.custody().requestCuffs(player(ctx, runtime),
                                                resolveVirtual(ctx, runtime, "target")))))));
        test.then(Commands.literal("surrender-request")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.custody().requestSurrender(player(ctx, runtime),
                                                resolveVirtual(ctx, runtime, "target")))))));
        test.then(Commands.literal("cuffs-accept")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("req", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.custody().accept(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "req")))))));
        test.then(Commands.literal("cuffs-refuse")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("req", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.custody().refuse(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "req")))))));
        test.then(Commands.literal("cuffs-release")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.custody().release(player(ctx, runtime),
                                                resolveVirtual(ctx, runtime, "target")))))));
        test.then(Commands.literal("cuffs-emergency")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.custody().emergencyRelease(player(ctx, runtime),
                                                resolveVirtual(ctx, runtime, "target")))))));
        test.then(Commands.literal("rope")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.custody().applyRope(player(ctx, runtime),
                                                resolveVirtual(ctx, runtime, "target")))))));
        test.then(Commands.literal("head-sack")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.custody().applyHeadSack(player(ctx, runtime),
                                                resolveVirtual(ctx, runtime, "target")))))));
        test.then(Commands.literal("sack-remove")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.custody().removeHeadSack(player(ctx, runtime))))));
        test.then(strikeCommand("baton-strike", "baton"));
        test.then(strikeCommand("whip-strike", "whip"));
        test.then(Commands.literal("custody-dump")
                .executes(ctx -> run(ctx, runtime -> {
                    var s = runtime.context().custody().read();
                    send(ctx, "requests=" + s.cuffRequests.keySet()
                            + " cuffed=" + s.cuffed.keySet()
                            + " bound=" + s.bound.keySet()
                            + " sacks=" + s.headSacks.keySet()
                            + " downed=" + s.downed.keySet()
                            + " pendingKeys=" + s.pendingKeys);
                })));

        // prison
        test.then(Commands.literal("cell-create")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("cell", StringArgumentType.word())
                                .then(Commands.argument("x1", IntegerArgumentType.integer())
                                        .then(Commands.argument("y1", IntegerArgumentType.integer())
                                                .then(Commands.argument("z1", IntegerArgumentType.integer())
                                                        .then(Commands.argument("x2", IntegerArgumentType.integer())
                                                                .then(Commands.argument("y2", IntegerArgumentType.integer())
                                                                        .then(Commands.argument("z2", IntegerArgumentType.integer())
                                                                                .executes(ctx -> run(ctx, runtime -> {
                                                                                    var p = player(ctx, runtime);
                                                                                    if (p == null) return;
                                                                                    runtime.prison().createCell(p,
                                                                                            StringArgumentType.getString(ctx, "cell"),
                                                                                            p.dimension(),
                                                                                            IntegerArgumentType.getInteger(ctx, "x1"),
                                                                                            IntegerArgumentType.getInteger(ctx, "y1"),
                                                                                            IntegerArgumentType.getInteger(ctx, "z1"),
                                                                                            IntegerArgumentType.getInteger(ctx, "x2"),
                                                                                            IntegerArgumentType.getInteger(ctx, "y2"),
                                                                                            IntegerArgumentType.getInteger(ctx, "z2"));
                                                                                })))))))))));
        test.then(Commands.literal("prison-arrest")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .then(Commands.argument("days", IntegerArgumentType.integer(1))
                                        .executes(ctx -> run(ctx, runtime -> {
                                            var s = runtime.prison().arrest(
                                                    resolveVirtual(ctx, runtime, "target"), null,
                                                    IntegerArgumentType.getInteger(ctx, "days"),
                                                    player(ctx, runtime), null);
                                            send(ctx, s == null ? "arrest=refused"
                                                    : "sentence=" + s.id + " status=" + s.status
                                                    + " cell=" + s.cellId + " remainingMs=" + s.remainingActiveMs);
                                        }))))));
        test.then(Commands.literal("prison-release")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.prison().release(player(ctx, runtime),
                                                resolveVirtual(ctx, runtime, "target"), "test"))))));
        test.then(Commands.literal("prison-status")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.prison().status(player(ctx, runtime))))));
        test.then(Commands.literal("prison-tick")
                .executes(ctx -> run(ctx, runtime -> {
                    runtime.prison().tick();
                    send(ctx, "prison ticked");
                })));
        test.then(Commands.literal("prison-dump")
                .executes(ctx -> run(ctx, runtime -> {
                    var s = runtime.context().prison().read();
                    for (var sentence : s.sentences) {
                        send(ctx, sentence.id + " " + sentence.target + " " + sentence.status
                                + " cell=" + sentence.cellId + " remainingMs=" + sentence.remainingActiveMs);
                    }
                    send(ctx, "cells=" + s.cells.size() + " assignments=" + s.assignments.keySet()
                            + " waitlist=" + s.waitlist.size());
                })));

        // -------------------------------------------------- parole (FUN-11)
        // The same verbs the desk rows dispatch — the harness drives the
        // whole journey: file → advocate → open → object → decide → settle
        // → check-in. Clickable-notice links land in the actor's tell-log
        // (VirtualPlayerGateway records them as link:<actionId>).
        test.then(Commands.literal("prison-record")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("field", StringArgumentType.word())
                                .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                        .executes(ctx -> run(ctx, runtime -> {
                                            var target = player(ctx, runtime);
                                            if (target == null || target.uuid() == null) return;
                                            String field = StringArgumentType.getString(ctx, "field");
                                            int value = IntegerArgumentType.getInteger(ctx, "value");
                                            var reg = runtime.context().prisonerRegister().read();
                                            var rec = reg.prisoner(target.uuid().toString());
                                            if (rec == null) {
                                                send(ctx, "no register record");
                                                return;
                                            }
                                            switch (field) {
                                                case "standing" -> rec.standing = value;
                                                case "labor" -> rec.laborAccount = value;
                                                case "servedPercent" -> {
                                                    var data = runtime.context().prison().read();
                                                    var s = data.activeSentenceFor(
                                                            target.uuid().toString());
                                                    if (s == null) {
                                                        send(ctx, "no active sentence");
                                                        return;
                                                    }
                                                    long total = (long) s.sentenceDays
                                                            * Math.max(1, runtime.context().policies()
                                                            .prisonActiveMinutesPerMinecraftDay)
                                                            * 60_000L;
                                                    s.remainingActiveMs = Math.max(0, Math.min(100,
                                                            100 - value)) * total / 100;
                                                    runtime.context().prison().write(data);
                                                }
                                                default -> {
                                                    send(ctx, "unknown field " + field);
                                                    return;
                                                }
                                            }
                                            runtime.context().prisonerRegister().write(reg);
                                            send(ctx, field + "=" + value);
                                        }))))));
        test.then(Commands.literal("parole-status")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.parole().status(player(ctx, runtime))))));
        test.then(Commands.literal("parole-file")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("kind", StringArgumentType.word())
                                .then(Commands.argument("reason", StringArgumentType.greedyString())
                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                "file=" + runtime.parole().file(
                                                        player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "kind"),
                                                        StringArgumentType.getString(ctx, "reason")))))))));
        test.then(Commands.literal("parole-docket")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime -> {
                            runtime.parole().docket(player(ctx, runtime));
                            for (var h : runtime.parole().reviewDocket()) {
                                send(ctx, "docket=" + h.id + " " + h.kind + " "
                                        + h.status + " " + h.prisonerName);
                            }
                        }))));
        test.then(Commands.literal("parole-open")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("hearing", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "open=" + runtime.parole().open(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "hearing"))))))));
        test.then(Commands.literal("parole-object")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("hearing", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "object=" + runtime.parole().object(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "hearing"))))))));
        test.then(Commands.literal("parole-advocate")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("advocate", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "advocate=" + runtime.parole().advocate(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "advocate"))))))));
        test.then(Commands.literal("parole-advocate-answer")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("verdict", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "answer=" + runtime.parole().advocateAnswer(
                                                player(ctx, runtime),
                                                "accept".equalsIgnoreCase(
                                                        StringArgumentType.getString(ctx, "verdict")))))))));
        test.then(Commands.literal("parole-decide")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("hearing", StringArgumentType.word())
                                .then(Commands.argument("outcome", StringArgumentType.word())
                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                "decide=" + runtime.parole().decide(
                                                        player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "hearing"),
                                                        StringArgumentType.getString(ctx, "outcome")))))))));
        test.then(Commands.literal("parole-settle")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                "settle=" + runtime.parole().settle(player(ctx, runtime)))))));
        test.then(Commands.literal("parole-checkin")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.parole().checkIn(player(ctx, runtime))))));
        test.then(Commands.literal("parole-dump")
                .executes(ctx -> run(ctx, runtime -> {
                    var store = runtime.context().paroles().read();
                    for (var h : store.docket) {
                        send(ctx, "hearing=" + h.id + " " + h.kind + " " + h.status
                                + " prisoner=" + h.prisonerName
                                + " objections=" + h.objections
                                + " advocate=" + h.advocateStatus);
                    }
                    for (var e : store.paroles.entrySet()) {
                        send(ctx, "parole=" + e.getKey() + " " + e.getValue().status);
                    }
                    send(ctx, "hearings=" + store.docket.size()
                            + " paroles=" + store.paroles.size());
                })));

        // ---------------------------------------------------------------- fines
        test.then(Commands.literal("fine-write")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .then(Commands.argument("law", StringArgumentType.word())
                                                .then(Commands.argument("desc", StringArgumentType.greedyString())
                                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                                "write=" + runtime.fines().writeDraft(player(ctx, runtime),
                                                                        resolveVirtual(ctx, runtime, "target"),
                                                                        IntegerArgumentType.getInteger(ctx, "amount"),
                                                                        StringArgumentType.getString(ctx, "law"),
                                                                        StringArgumentType.getString(ctx, "desc")))))))))));
        test.then(Commands.literal("fine-issue")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "issue=" + runtime.fines().issueFromDraft(player(ctx, runtime),
                                                resolveVirtual(ctx, runtime, "target"))))))));
        test.then(Commands.literal("fine-pay")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("fine", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "pay=" + runtime.fines().pay(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "fine"))))))));
        test.then(Commands.literal("fine-appeal")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("fine", StringArgumentType.word())
                                .then(Commands.argument("reason", StringArgumentType.greedyString())
                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                "appeal=" + runtime.fines().appeal(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "fine"),
                                                        StringArgumentType.getString(ctx, "reason")))))))));
        test.then(Commands.literal("fine-review")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("fine", StringArgumentType.word())
                                .then(Commands.argument("decision", StringArgumentType.word())
                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                "review=" + runtime.fines().reviewAppeal(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "fine"),
                                                        StringArgumentType.getString(ctx, "decision"), null, null))))))));
        test.then(Commands.literal("fine-accept-task")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("task", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "accept=" + runtime.fines().acceptTask(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "task"))))))));
        test.then(Commands.literal("fine-complete-task")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("task", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "complete=" + runtime.fines().completeTask(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "task"))))))));
        test.then(Commands.literal("fine-refuse")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("task", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "refuse=" + runtime.fines().refusePayment(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "task"))))))));
        test.then(Commands.literal("fine-arrest")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("task", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "arrest=" + runtime.fines().arrest(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "task"), null)))))));
        test.then(Commands.literal("fine-tick")
                .executes(ctx -> run(ctx, runtime -> {
                    runtime.fines().tick();
                    send(ctx, "fines ticked");
                })));
        /** Test-only: shrinks the online grace of a fine so escalation can be exercised live. */
        test.then(Commands.literal("fine-set-grace")
                .then(Commands.argument("fine", StringArgumentType.word())
                        .then(Commands.argument("ms", IntegerArgumentType.integer(0))
                                .executes(ctx -> run(ctx, runtime -> {
                                    var store = runtime.context().fines().read();
                                    var fine = store.fines.stream()
                                            .filter(f -> f.id.equalsIgnoreCase(StringArgumentType.getString(ctx, "fine")))
                                            .findFirst().orElse(null);
                                    if (fine == null) { send(ctx, "fine not found"); return; }
                                    fine.onlineGraceMs = IntegerArgumentType.getInteger(ctx, "ms");
                                    runtime.context().fines().write(store);
                                    send(ctx, "grace=" + fine.onlineGraceMs);
                                })))));
        test.then(Commands.literal("fine-dump")
                .executes(ctx -> run(ctx, runtime -> {
                    var s = runtime.context().fines().read();
                    for (var f : s.fines) {
                        send(ctx, f.id + " " + f.target + " " + f.amount + " " + f.status
                                + " graceMs=" + f.onlineGraceMs + " elapsedMs=" + f.onlineElapsedMs
                                + " task=" + f.taskId);
                    }
                    for (var t : s.tasks) {
                        send(ctx, "task " + t.id + " " + t.kind + " " + t.status + " target=" + t.target
                                + " assignees=" + t.assignees);
                    }
                    send(ctx, "fines=" + s.fines.size() + " tasks=" + s.tasks.size());
                })));

        // ---------------------------------------------------------------- complaints
        test.then(Commands.literal("report-submit")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "submit=" + runtime.reportRoleplay().submit(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "text"),
                                                "", "", "")))))));
        test.then(Commands.literal("report-status")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.reportRoleplay().status(player(ctx, runtime))))));
        test.then(Commands.literal("report-list")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.reportRoleplay().listForReview(player(ctx, runtime))))));
        test.then(Commands.literal("report-review")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("report", StringArgumentType.word())
                                .then(Commands.argument("decision", StringArgumentType.word())
                                        .then(Commands.argument("note", StringArgumentType.greedyString())
                                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                        "review=" + runtime.reportRoleplay().review(
                                                                player(ctx, runtime),
                                                                StringArgumentType.getString(ctx, "report"),
                                                                StringArgumentType.getString(ctx, "decision"),
                                                                StringArgumentType.getString(ctx, "note"))))))))));
        test.then(Commands.literal("audience-request")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "request=" + runtime.audienceRoleplay().request(
                                                player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "reason"))))))));
        test.then(Commands.literal("audience-status")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.audienceRoleplay().status(player(ctx, runtime))))));
        test.then(Commands.literal("audience-list")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.audienceRoleplay().listForReview(player(ctx, runtime))))));
        test.then(Commands.literal("audience-resolve")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("request", StringArgumentType.word())
                                .then(Commands.argument("decision", StringArgumentType.word())
                                        .then(Commands.argument("note", StringArgumentType.greedyString())
                                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                        "resolve=" + runtime.audienceRoleplay().resolve(
                                                                player(ctx, runtime),
                                                                StringArgumentType.getString(ctx, "request"),
                                                                StringArgumentType.getString(ctx, "decision"),
                                                                StringArgumentType.getString(ctx, "note"))))))))));
        // §25 emergency
        test.then(Commands.literal("emergency-alert")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("message", StringArgumentType.greedyString())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.emergencyRoleplay().alert(
                                                player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "message")))))));
        test.then(Commands.literal("emergency-clear")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.emergencyRoleplay().clearUrgency(player(ctx, runtime))))));
        test.then(Commands.literal("emergency-start")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("multiplier", DoubleArgumentType.doubleArg(1.0))
                                .then(Commands.argument("rounds", IntegerArgumentType.integer(1))
                                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                                .executes(ctx -> run(ctx, runtime ->
                                                        runtime.emergencyRoleplay().start(
                                                                player(ctx, runtime),
                                                                DoubleArgumentType.getDouble(ctx, "multiplier"),
                                                                IntegerArgumentType.getInteger(ctx, "rounds"),
                                                                StringArgumentType.getString(ctx, "reason")))))))));
        test.then(Commands.literal("emergency-end")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.emergencyRoleplay().end(player(ctx, runtime))))));
        test.then(Commands.literal("emergency-status")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.emergencyRoleplay().status(player(ctx, runtime))))));
        test.then(Commands.literal("emergency-deliver")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.emergencyRoleplay().deliverUrgency(player(ctx, runtime))))));
        // §14 Comisar admin surface
        test.then(Commands.literal("admin-personnel")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.adminRoleplay().personnel(player(ctx, runtime))))));
        test.then(Commands.literal("admin-roster")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.adminRoleplay().activeRoster(player(ctx, runtime))))));
        test.then(Commands.literal("admin-actions")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                "actions=" + runtime.adminRoleplay()
                                        .availableActions(player(ctx, runtime)).size())))));
        test.then(Commands.literal("admin-dossier")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("member", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.adminRoleplay().dossier(
                                                player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "member")))))));
        test.then(Commands.literal("admin-authorize")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("name", StringArgumentType.word())
                                .then(Commands.argument("rank", StringArgumentType.word())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.adminRoleplay().authorize(
                                                        player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "name"),
                                                        StringArgumentType.getString(ctx, "rank"))))))));
        for (String op : new String[]{"promote", "demote", "suspend", "fire", "reinstate"}) {
            test.then(Commands.literal("admin-" + op)
                    .then(Commands.argument("id", StringArgumentType.word())
                            .then(Commands.argument("member", StringArgumentType.word())
                                    .executes(ctx -> run(ctx, runtime -> {
                                        var admin = runtime.adminRoleplay();
                                        var actor = player(ctx, runtime);
                                        String member = StringArgumentType.getString(ctx, "member");
                                        switch (op) {
                                            case "promote" -> admin.promote(actor, member);
                                            case "demote" -> admin.demote(actor, member);
                                            case "suspend" -> admin.suspend(actor, member);
                                            case "fire" -> admin.fire(actor, member);
                                            case "reinstate" -> admin.reinstate(actor, member);
                                            default -> {}
                                        }
                                    })))));
        }
        test.then(Commands.literal("complaint-submit")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("accused", StringArgumentType.word())
                                .then(Commands.argument("category", StringArgumentType.word())
                                        .then(Commands.argument("text", StringArgumentType.greedyString())
                                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                        "submit=" + runtime.complaints().submit(player(ctx, runtime),
                                                                StringArgumentType.getString(ctx, "accused"),
                                                                StringArgumentType.getString(ctx, "category"),
                                                                StringArgumentType.getString(ctx, "text"))))))))));
        test.then(Commands.literal("complaint-claim")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("complaint", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "claim=" + runtime.complaints().claim(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "complaint"))))))));
        test.then(Commands.literal("complaint-report")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("complaint", StringArgumentType.word())
                                .then(Commands.argument("text", StringArgumentType.greedyString())
                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                "report=" + runtime.complaints().report(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "complaint"),
                                                        StringArgumentType.getString(ctx, "text")))))))));
        test.then(Commands.literal("complaint-decide")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("complaint", StringArgumentType.word())
                                .then(Commands.argument("decision", StringArgumentType.word())
                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                "decide=" + runtime.complaints().complainantDecision(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "complaint"),
                                                        StringArgumentType.getString(ctx, "decision"), null))))))));
        test.then(Commands.literal("complaint-review")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("complaint", StringArgumentType.word())
                                .then(Commands.argument("decision", StringArgumentType.word())
                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                "review=" + runtime.complaints().review(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "complaint"),
                                                        StringArgumentType.getString(ctx, "decision"), null))))))));
        test.then(Commands.literal("complaint-dump")
                .executes(ctx -> run(ctx, runtime -> {
                    var s = runtime.context().complaints().read();
                    for (var c : s.complaints) {
                        send(ctx, c.id + " " + c.complainant + " vs " + c.accused + " " + c.status
                                + " lead=" + c.lead + " reward=" + c.rewardStatus
                                + " claims=" + c.rewardClaims.keySet());
                    }
                    send(ctx, "complaints=" + s.complaints.size());
                })));

        // ---------------------------------------------------------------- rooms
        test.then(Commands.literal("room-discover")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("room", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> {
                                    var room = runtime.rooms().discover(player(ctx, runtime),
                                            StringArgumentType.getString(ctx, "room"));
                                    send(ctx, "room=" + (room == null ? "null" : room.id));
                                })))));
        test.then(Commands.literal("room-assign")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                "assign=" + runtime.rooms().assignAutomatically(player(ctx, runtime)))))));
        test.then(Commands.literal("room-release")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                "release=" + runtime.rooms().releaseFor(player(ctx, runtime)))))));
        test.then(Commands.literal("room-waitlist")
                .executes(ctx -> run(ctx, runtime -> {
                    runtime.rooms().processWaitlist();
                    send(ctx, "waitlist processed");
                })));
        test.then(Commands.literal("room-dump")
                .executes(ctx -> run(ctx, runtime -> {
                    var s = runtime.context().rooms().read();
                    for (var r : s.rooms) {
                        var owner = s.assignments.get(r.id);
                        send(ctx, r.id + " door=" + r.hasDoor + " owner="
                                + (owner == null ? "-" : owner.player) + " sign=" + r.signStatus);
                    }
                    for (var w : s.waitlist) send(ctx, "wait " + w.player + " @" + w.queuedAt);
                    send(ctx, "rooms=" + s.rooms.size() + " waitlist=" + s.waitlist.size());
                })));

        // ---------------------------------------------------------------- archive
        test.then(Commands.literal("archive-grant")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "grant=" + runtime.archive().grantArchivist(player(ctx, runtime),
                                                resolveVirtual(ctx, runtime, "target"), true)))))));
        test.then(Commands.literal("archive-folder")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("title", StringArgumentType.word())
                                .then(Commands.argument("dept", StringArgumentType.word())
                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                "folder=" + runtime.archive().createFolder(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "title"),
                                                        StringArgumentType.getString(ctx, "dept")))))))));
        test.then(Commands.literal("archive-sheet")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("folder", StringArgumentType.word())
                                .then(Commands.argument("type", StringArgumentType.word())
                                        .then(Commands.argument("title", StringArgumentType.greedyString())
                                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                        "sheet=" + runtime.archive().newSheet(player(ctx, runtime),
                                                                StringArgumentType.getString(ctx, "folder"),
                                                                StringArgumentType.getString(ctx, "type"),
                                                                StringArgumentType.getString(ctx, "title"))))))))));
        test.then(Commands.literal("archive-edit")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("sheet", StringArgumentType.word())
                                .then(Commands.argument("content", StringArgumentType.greedyString())
                                        .executes(ctx -> run(ctx, runtime -> send(ctx,
                                                "edit=" + runtime.archive().editSheet(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "sheet"),
                                                        StringArgumentType.getString(ctx, "content")))))))));
        test.then(Commands.literal("archive-submit")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("sheet", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "submit=" + runtime.archive().submitSheet(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "sheet"))))))));
        test.then(Commands.literal("archive-sign")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("sheet", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> send(ctx,
                                        "sign=" + runtime.archive().signSheet(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "sheet"), "test")))))));
        test.then(Commands.literal("archive-dump")
                .executes(ctx -> run(ctx, runtime -> {
                    var s = runtime.context().archive().read();
                    for (var f : s.folders.values()) send(ctx, "folder " + f.id + " " + f.title + " " + f.status);
                    for (var sh : s.sheets.values()) {
                        send(ctx, "sheet " + sh.id + " " + sh.folderId + " " + sh.status
                                + " r" + sh.revision + " signed="
                                + (sh.signedBy == null ? "-" : sh.signedBy.uuid));
                    }
                    send(ctx, "folders=" + s.folders.size() + " sheets=" + s.sheets.size());
                })));

        test.then(Commands.literal("assert")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("field", StringArgumentType.word())
                                .then(Commands.argument("expected", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            var runtime = gated(ctx);
                                            if (runtime == null) return 0;
                                            var player = player(ctx, runtime);
                                            if (player == null) return 0;
                                            GuardState state = runtime.players().state(player.uuid());
                                            String field = StringArgumentType.getString(ctx, "field");
                                            String expected = StringArgumentType.getString(ctx, "expected");
                                            String actual = field(runtime, player, state, field);
                                            if (expected.equals(actual)) {
                                                send(ctx, "ASSERT PASS " + field + "=" + actual);
                                                return 1;
                                            }
                                            send(ctx, "ASSERT FAIL " + field + " expected=" + expected + " actual=" + actual);
                                            return 0;
                                        })))));

        // ------------------------------------------------------------ perf sampling
        // CI-007: one machine-readable line per call — tick count, average
        // tick nanos, the raw recent-tick ring (so the harness computes its
        // own percentiles), heap, player counts, and Straja workload sizes.
        // Same local/test/perms gate as every other `straja test` command.
        test.then(Commands.literal("perf-sample")
                .executes(ctx -> run(ctx, runtime -> {
                    var server = runtime.server();
                    var rt = Runtime.getRuntime();
                    var custody = runtime.context().custody().read();
                    var ticks = server.getTickTimesNanos();
                    var sb = new StringBuilder(ticks.length * 8);
                    for (int i = 0; i < ticks.length; i++) {
                        if (i > 0) sb.append(',');
                        sb.append(ticks[i]);
                    }
                    send(ctx, "perf"
                            + " tick=" + server.getTickCount()
                            + " avgTickNanos=" + server.getAverageTickTimeNanos()
                            + " heapUsedBytes=" + (rt.totalMemory() - rt.freeMemory())
                            + " heapMaxBytes=" + rt.maxMemory()
                            + " onlinePlayers=" + server.getPlayerList().getPlayers().size()
                            + " virtualPlayers=" + runtime.testPlayers().all().size()
                            + " fines=" + runtime.context().fines().read().fines.size()
                            + " missions=" + runtime.context().missions().read().missions.size()
                            + " custody=" + (custody.cuffed.size() + custody.bound.size()
                                            + custody.downed.size() + custody.headSacks.size())
                            + " cells=" + runtime.context().prison().read().cells.size()
                            + " tickNanos=" + sb);
                })));

        // ------------------------------------------------------------ admin tools
        // Drives the same AdminToolsUseCase the physical items reach through
        // interact events — a click is (player, position/target), which the
        // test surface supplies directly. Lets RCON exercise the full tool
        // flow: kit, wand menu/actions, patrol recording, survey stamping,
        // cell bounding, cloner capture/spawn.
        test.then(Commands.literal("tool-kit")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.adminTools().giveToolKit(player(ctx, runtime))))));
        test.then(Commands.literal("tool-clear")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime -> {
                            runtime.adminTools().clearState(player(ctx, runtime));
                            send(ctx, "tool state cleared");
                        }))));

        // NPC wand
        test.then(Commands.literal("tool-wand")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("entity", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime -> {
                                    String entityArg = StringArgumentType.getString(ctx, "entity");
                                    net.minecraft.world.entity.Entity target = null;
                                    try {
                                        var uuid = java.util.UUID.fromString(entityArg);
                                        for (var lvl : ctx.getSource().getServer().getAllLevels()) {
                                            target = lvl.getEntity(uuid);
                                            if (target != null) break;
                                        }
                                    } catch (IllegalArgumentException ignored) {}
                                    var menu = runtime.adminTools().npcWandMenu(player(ctx, runtime),
                                            entityArg,
                                            !(target instanceof net.minecraft.server.level.ServerPlayer),
                                            target instanceof com.dwurdy.straja.adapter.in.npc.StrajaNpcEntity);
                                    if (menu == null) { send(ctx, "wand menu refused"); return; }
                                    send(ctx, menu.title());
                                    for (var a : menu.actions()) send(ctx, "  " + a.label() + " -> " + a.actionId());
                                })))));
        test.then(Commands.literal("tool-wand-assign")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("entity", StringArgumentType.word())
                                .then(Commands.argument("role", StringArgumentType.word())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.adminTools().npcAssign(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "entity"),
                                                        StringArgumentType.getString(ctx, "role"))))))));
        test.then(Commands.literal("tool-wand-rename")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("entity", StringArgumentType.word())
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.adminTools().npcRename(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "entity"),
                                                        StringArgumentType.getString(ctx, "name"))))))));
        test.then(Commands.literal("tool-wand-skin")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("entity", StringArgumentType.word())
                                .then(Commands.argument("skin", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                        .executes(ctx -> run(ctx, runtime ->
                                                runtime.adminTools().npcSetSkin(player(ctx, runtime),
                                                        StringArgumentType.getString(ctx, "entity"),
                                                        NpcCommands.skinName(ctx))))))));
        test.then(Commands.literal("tool-wand-remove")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("entity", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.adminTools().npcRemove(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "entity")))))));
        test.then(Commands.literal("tool-wand-record")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("entity", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.adminTools().npcShowRecord(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "entity")))))));

        // patrol wand — a block click supplies the clicked position
        test.then(Commands.literal("tool-patrol")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(ctx -> run(ctx, runtime -> {
                                                    var p = player(ctx, runtime);
                                                    if (p == null) return;
                                                    runtime.adminTools().patrolClick(p, p.dimension(),
                                                            IntegerArgumentType.getInteger(ctx, "x"),
                                                            IntegerArgumentType.getInteger(ctx, "y"),
                                                            IntegerArgumentType.getInteger(ctx, "z"));
                                                })))))));
        test.then(Commands.literal("tool-patrol-finish")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.adminTools().patrolFinish(player(ctx, runtime))))));
        test.then(Commands.literal("tool-patrol-status")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.adminTools().patrolStatus(player(ctx, runtime))))));

        // survey rod
        test.then(Commands.literal("tool-survey")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(ctx -> run(ctx, runtime -> {
                                                    var p = player(ctx, runtime);
                                                    if (p == null) return;
                                                    var menu = runtime.adminTools().surveyMenu(p, p.dimension(),
                                                            IntegerArgumentType.getInteger(ctx, "x"),
                                                            IntegerArgumentType.getInteger(ctx, "y"),
                                                            IntegerArgumentType.getInteger(ctx, "z"));
                                                    if (menu == null) { send(ctx, "survey menu refused"); return; }
                                                    send(ctx, menu.title());
                                                    for (var a : menu.actions()) send(ctx, "  " + a.label());
                                                })))))));
        test.then(Commands.literal("tool-survey-stamp")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("key", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.adminTools().surveyStamp(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "key")))))));
        test.then(Commands.literal("tool-survey-all")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.adminTools().surveyStampAllMissing(player(ctx, runtime))))));

        // prison marker — two block clicks, then the confirm token
        test.then(Commands.literal("tool-cell")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(ctx -> run(ctx, runtime -> {
                                                    var p = player(ctx, runtime);
                                                    if (p == null) return;
                                                    boolean ready = runtime.adminTools().cellClick(p, p.dimension(),
                                                            IntegerArgumentType.getInteger(ctx, "x"),
                                                            IntegerArgumentType.getInteger(ctx, "y"),
                                                            IntegerArgumentType.getInteger(ctx, "z"));
                                                    if (ready) send(ctx, "both corners set — confirm offered");
                                                })))))));
        test.then(Commands.literal("tool-cell-confirm")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.adminTools().cellConfirm(player(ctx, runtime))))));

        // NPC cloner — capture from a registered NPC, spawn a real copy
        test.then(Commands.literal("tool-clone")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("entity", StringArgumentType.word())
                                .executes(ctx -> run(ctx, runtime ->
                                        runtime.adminTools().cloneCapture(player(ctx, runtime),
                                                StringArgumentType.getString(ctx, "entity")))))));
        test.then(Commands.literal("tool-clone-spawn")
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(ctx -> run(ctx, runtime -> {
                                                    var p = player(ctx, runtime);
                                                    if (p == null) return;
                                                    int x = IntegerArgumentType.getInteger(ctx, "x");
                                                    int y = IntegerArgumentType.getInteger(ctx, "y");
                                                    int z = IntegerArgumentType.getInteger(ctx, "z");
                                                    var template = runtime.adminTools()
                                                            .cloneSpawnAt(p, p.dimension(), x, y, z);
                                                    if (template == null) return;
                                                    var level = ctx.getSource().getServer()
                                                            .getLevel(net.minecraft.resources.ResourceKey
                                                                    .create(net.minecraft.core.registries.Registries.DIMENSION,
                                                                            net.minecraft.resources.ResourceLocation
                                                                                    .parse(p.dimension())));
                                                    if (level == null) { send(ctx, "unknown dimension"); return; }
                                                    var entity = com.dwurdy.straja.adapter.in.npc.StrajaNpcEntity
                                                            .spawn(level, x + 0.5, y, z + 0.5,
                                                                    template.role(), template.skin(),
                                                                    template.displayName());
                                                    runtime.adminTools().registerClone(p, entity.getStringUUID());
                                                    send(ctx, "clone spawned uuid=" + entity.getStringUUID());
                                                })))))));
        test.then(Commands.literal("tool-clone-clear")
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> run(ctx, runtime ->
                                runtime.adminTools().cloneClear(player(ctx, runtime))))));
        test.then(Commands.literal("tool-state")
                .executes(ctx -> run(ctx, runtime -> {
                    var store = runtime.context().adminTools().read();
                    for (var e : store.holders.entrySet()) {
                        var h = e.getValue();
                        send(ctx, e.getKey() + " route=" + h.route.size()
                                + " survey=" + (h.surveyTarget != null)
                                + " cell=" + (h.cellCornerA != null) + "/" + (h.cellCornerB != null)
                                + " clone=" + (h.cloneTemplate != null));
                    }
                    send(ctx, "holders=" + store.holders.size());
                })));

        return test;
    }

    private static String field(StrajaRuntime runtime, PlayerGateway player, GuardState state, String field) {
        return switch (field) {
            case "rank" -> String.valueOf(state.rank);
            case "duty" -> String.valueOf(state.duty);
            case "mode" -> state.mode;
            case "patrol" -> state.patrolState;
            case "salary" -> String.valueOf(state.unpaidSalary);
            case "requisition" -> String.valueOf(state.requisitionPoints);
            case "lifecycle" -> state.lifecycle;
            case "suspended" -> String.valueOf(state.suspended);
            case "fired" -> String.valueOf(state.fired);
            case "resigned" -> String.valueOf(state.resigned);
            case "health" -> String.valueOf(player.health());
            case "coins" -> String.valueOf(runtime.context().currency().balanceOf(player));
            case "specializations" -> state.specializations == null ? "null"
                    : String.join(",", state.specializations);
            case "prefix" -> {
                String prefix = runtime.playerQueries().rankPrefixFor(player);
                yield prefix == null ? "none" : prefix;
            }
            default -> "?";
        };
    }

    @FunctionalInterface
    private interface Op {
        void run(StrajaRuntime runtime)
                throws com.mojang.brigadier.exceptions.CommandSyntaxException;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> strikeCommand(
            String command, String outputLabel) {
        return Commands.literal(command)
                .then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("target", StringArgumentType.word())
                                .then(Commands.argument("damage", IntegerArgumentType.integer(1))
                                        .executes(ctx -> run(ctx, runtime -> {
                                            var issuer = player(ctx, runtime);
                                            var target = resolveVirtual(ctx, runtime, "target");
                                            if (issuer == null || target == null) return;
                                            var outcome = runtime.custody().batonStrike(issuer, target,
                                                    target.health(), target.absorption(),
                                                    IntegerArgumentType.getInteger(ctx, "damage"));
                                            if (outcome.action()
                                                    == com.dwurdy.straja.application.port.in.CustodyRoleplayUseCase
                                                            .DamageAction.ALLOW_NONLETHAL) {
                                                double capped = runtime.custody().capBatonDamage(
                                                        target.health(), target.absorption());
                                                target.setHealth(Math.max(1, target.health() - Math.min(capped,
                                                        IntegerArgumentType.getInteger(ctx, "damage"))));
                                            }
                                            send(ctx, outputLabel + "=" + outcome.action()
                                                    + " " + outcome.reason());
                                        })))));
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Op op)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var runtime = gated(ctx);
        if (runtime == null) return 0;
        op.run(runtime);
        return 1;
    }

    /** RCON-safe smoke flow for incident → BOLO → custody search → case links. */
    private static int runRpExpansionFlow(CommandContext<CommandSourceStack> command) {
        var runtime = gated(command);
        if (runtime == null) return 0;
        String suffix = Long.toString(Math.abs(System.nanoTime()));
        var citizen = runtime.testPlayers().create("rpflow_citizen_" + suffix);
        var guard = runtime.testPlayers().create("rpflow_guard_" + suffix);
        var support = runtime.testPlayers().create("rpflow_support_" + suffix);
        var subject = runtime.testPlayers().create("rpflow_subject_" + suffix);
        var archivist = runtime.testPlayers().create("rpflow_archivist_" + suffix);
        var jailer = runtime.testPlayers().create("dwurdy");
        var failures = new java.util.ArrayList<String>();
        configureFlowGuard(runtime, guard, 3);
        configureFlowGuard(runtime, support, 2);
        var guardState = runtime.players().state(guard);
        guardState.duty = false;
        runtime.players().save(guard.uuid(), guardState);
        runtime.guardDuty().startDuty(guard);

        var incident = runtime.incidents().createCitizenReport(
                citizen, "intrusion", "An intruder entered the staff area.");
        boolean incidentOk = incident != null
                && runtime.expansionRoleplay().acceptIncident(guard, incident.id)
                && runtime.expansionRoleplay().joinIncident(support, incident.id);
        if (!incidentOk) failures.add("incident");
        boolean ok = incidentOk;
        boolean hasCallsign = runtime.expansionRoleplay().dutyRoster(guard).stream()
                .anyMatch(entry -> guard.name().equals(entry.name())
                        && entry.callsign().matches("S-\\d{3,6}"));
        if (!hasCallsign) failures.add("callsign");
        ok &= hasCallsign;

        var bolo = runtime.bolos().create(guard, subject, "Wanted for a statement",
                "", BoloAuthority.INFORMATION_ONLY, incident == null ? "" : incident.id);
        boolean boloOk = bolo != null && !runtime.bolos().hasArrestAuthority(bolo);
        if (!boloOk) failures.add("bolo");
        ok &= boloOk;

        var custodyStore = runtime.context().custody().read();
        var custody = new CustodyState();
        custody.playerId = subject.uuid().toString();
        custody.playerUuid = subject.uuid().toString();
        custody.playerName = subject.name();
        custody.condition = PlayerCondition.CONSCIOUS_RESTRAINED;
        custody.custody = CustodyStatus.ARRESTED;
        custody.restraint = RestraintStatus.CUFFED;
        custody.jailDeliveryDeadlineAt = runtime.context().clock().nowMillis() + 60_000L;
        custodyStore.states.put(custody.playerUuid, custody);
        runtime.context().custody().write(custodyStore);
        subject.give(ItemSpec.of("minecraft:emerald", 3).withData("rpflow", suffix));

        var sentence = new Sentence();
        sentence.id = "RP-FLOW-S-" + suffix;
        sentence.target = subject.name();
        sentence.targetUuid = subject.uuid().toString();
        sentence.status = "ACTIVE";
        sentence.sentenceDays = 1;
        sentence.createdAt = runtime.context().clock().nowMillis();
        var caseFile = runtime.arrestRecords().startForSentence(sentence);
        var prisonStore = runtime.context().prison().read();
        prisonStore.sentences.add(sentence);
        runtime.context().prison().write(prisonStore);
        var search = runtime.expansionRoleplay().beginSearch(guard, subject);
        boolean confiscationOk = caseFile != null && search != null && !search.slots().isEmpty()
                && runtime.expansionRoleplay().confiscate(guard, search.token(),
                        search.slots().get(0).slot(), search.slots().get(0).item().count(),
                        "Test evidence", incident == null ? "" : incident.id);
        if (!confiscationOk) failures.add("search-confiscation");
        ok &= confiscationOk;
        var evidence = search == null ? null
                : runtime.evidence().find(runtime.context().evidence().read().records.keySet().stream()
                        .reduce((first, second) -> second).orElse(""));
        var storedCase = caseFile == null ? null : runtime.arrestRecords().find(caseFile.id);
        boolean linkOk = evidence != null && storedCase != null && storedCase.id.equals(evidence.caseId)
                && storedCase.evidenceIds.contains(evidence.id);
        if (!linkOk) failures.add("case-link(evidence="
                + (evidence == null ? "null" : evidence.id + "/" + evidence.caseId)
                + ",case=" + (storedCase == null ? "null" : storedCase.id
                + "/" + storedCase.detaineeUuid + "/" + storedCase.evidenceIds) + ")");
        ok &= linkOk;
        var archive = runtime.context().archive().read();
        archive.ensureArchivists();
        archive.archivists.put(archivist.uuid().toString(), archivist.name());
        runtime.context().archive().write(archive);
        boolean depositOk = evidence != null
                && runtime.expansionRoleplay().depositEvidence(archivist, evidence.id);
        if (!depositOk) failures.add("deposit");
        ok &= depositOk;
        boolean handoffOk = runtime.expansionRoleplay().finalizeArrest(jailer, subject.name(),
                sentence.id, "Handed over to the Jailer.");
        if (!handoffOk) failures.add("handoff");
        ok &= handoffOk;
        var refusal = runtime.reputation().recordFineRefusal(subject, "RP-FLOW-REFUSAL-" + suffix);
        var rehab = runtime.reputation().completeSentence(subject, sentence.id);
        var rehabRetry = runtime.reputation().completeSentence(subject, sentence.id);
        boolean reputationOk = refusal != null && rehab != null && rehabRetry != null
                && rehab.id.equals(rehabRetry.id);
        if (!reputationOk) failures.add("reputation");
        ok &= reputationOk;
        if (incident != null) {
            boolean resolutionOk = runtime.expansionRoleplay().resolveIncident(guard, incident.id,
                    "ARRESTED", "Handed over for a check.");
            if (!resolutionOk) failures.add("resolution");
            ok &= resolutionOk;
        }
        send(command, ok ? "RP_EXPANSION_FLOW PASS"
                : "RP_EXPANSION_FLOW FAIL " + String.join(",", failures));
        return ok ? 1 : 0;
    }

    private static void configureFlowGuard(StrajaRuntime runtime,
                                           VirtualPlayerGateway player, int rank) {
        GuardState state = runtime.players().state(player);
        state.rank = rank;
        state.duty = true;
        state.invited = true;
        state.quizPassed = true;
        runtime.players().save(player.uuid(), state);
    }

    private static StrajaRuntime gated(CommandContext<CommandSourceStack> ctx) {
        var runtime = StrajaRuntime.get();
        // Test commands exist for local environments only — the flag can never
        // lift the surface outside local, regardless of configuration.
        if (runtime == null || !runtime.policies().testCommandsEnabled
                || !runtime.policies().isLocalEnvironment()
                || !CommandAccess.may(ctx.getSource(), "test")) {
            ctx.getSource().sendFailure(Component.literal(
                    "Test commands disabled (testing.enableTestCommands, local environment only)."));
            return null;
        }
        return runtime;
    }

    /** Resolves an id to a virtual player first, then an online player by name. */
    private static PlayerGateway player(CommandContext<CommandSourceStack> ctx, StrajaRuntime runtime)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return playerArg(ctx, runtime, "id");
    }

    private static PlayerGateway playerArg(CommandContext<CommandSourceStack> ctx,
                                           StrajaRuntime runtime, String arg)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String id = StringArgumentType.getString(ctx, arg);
        var virtual = runtime.testPlayers().get(id);
        if (virtual != null) return virtual;
        var online = ctx.getSource().getServer().getPlayerList().getPlayerByName(id);
        if (online != null) return new MinecraftPlayerGateway(ctx.getSource().getServer(), online.getUUID());
        throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(
                Component.literal("Unknown player '" + id + "'.")).create();
    }

    /** Resolves a named argument (virtual player first, then online). */
    private static PlayerGateway resolveVirtual(CommandContext<CommandSourceStack> ctx,
                                                StrajaRuntime runtime, String arg)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return playerArg(ctx, runtime, arg);
    }

    private static VirtualPlayerGateway virtual(CommandContext<CommandSourceStack> ctx, StrajaRuntime runtime) {
        var player = runtime.testPlayers().get(StringArgumentType.getString(ctx, "id"));
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown virtual player."));
        }
        return player;
    }

    private static String fmt(double x, double y, double z) {
        return String.format("%.1f,%.1f,%.1f", x, y, z);
    }

    private static void send(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSystemMessage(Component.literal(text));
    }
}
