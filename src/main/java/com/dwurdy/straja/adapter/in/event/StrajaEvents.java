package com.dwurdy.straja.adapter.in.event;

import com.dwurdy.straja.StrajaMod;
import com.dwurdy.straja.adapter.in.npc.NpcInteractionService;
import com.dwurdy.straja.adapter.in.npc.NpcRoles;
import com.dwurdy.straja.adapter.in.npc.StrajaNpcEntity;
import com.dwurdy.straja.adapter.in.compat.OptionalCustodyProvider;
import com.dwurdy.straja.adapter.in.compat.OptionalModCompatibility;
import com.dwurdy.straja.adapter.in.compat.VampirismOwnershipPolicy;
import com.dwurdy.straja.adapter.in.item.AdminToolSurface;
import com.dwurdy.straja.adapter.in.item.PhysicalItemSurface;
import com.dwurdy.straja.adapter.in.form.FormSessionBridge;
import com.dwurdy.straja.adapter.in.form.StrajaFormMenu;
import com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway;
import com.dwurdy.straja.adapter.out.minecraft.WhipItem;
import com.dwurdy.straja.adapter.out.network.CustodyVisualSync;
import com.dwurdy.straja.application.port.in.FormSessionUseCase;
import com.dwurdy.straja.application.port.out.ItemView;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.bootstrap.NpcPresentationRuntime;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.bootstrap.StrajaItems;
import com.dwurdy.straja.domain.model.Capability;
import com.dwurdy.straja.domain.model.Tr;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.dwurdy.straja.domain.model.Text;


/**
 * NeoForge event adapter: server lifecycle, per-tick duty timers, and
 * login-time restart recovery. No business rules live here — everything is
 * delegated to application services. The give-up form is a one-off
 * presentation of the custody port's read-only eligibility result.
 */
public final class StrajaEvents {
    /**
     * gameTime of the last admin-tool click handled per player. A non-consuming
     * block or entity interact makes the client send an item-use packet right
     * after — that follow-up must not fire the air gesture (patrol finish,
     * template clear) on top of the action that was just handled.
     */
    private final java.util.Map<java.util.UUID, Long> toolClickHandledAt = new java.util.HashMap<>();
    private final java.util.Set<java.util.UUID> giveUpOffered = new java.util.HashSet<>();
    private final java.util.Map<java.util.UUID, String> giveUpSessionIds = new java.util.HashMap<>();
    private final OptionalCustodyProvider optionalCustodyProvider;

    public StrajaEvents() {
        this.optionalCustodyProvider = OptionalModCompatibility.loadProvider().orElse(null);
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null) return;
        runtime.serverGateway().tick();
        runtime.missionRoleplay().tick();
        runtime.custodyRoleplay().tick();
        CustodyVisualSync.sync(runtime.custodyRoleplay().visualStates());
        runtime.prisonRoleplay().tick();
        runtime.fineRoleplay().tick();
        runtime.expansionRoleplay().tick();
        runtime.storage().tick();
        runtime.letters().tick();
        runtime.payroll().tick();
        runtime.checkpoints().tick();
        runtime.bounties().tick();
        runtime.marks().tick();
        // FUN-1: the delegation engine sweeps pending request queues at its own
        // configured cadence (delegation.sweepSeconds); the call itself is cheap.
        runtime.delegation().tick();
        if (runtime.serverGateway().tickCount() % 20 != 0) return;
        // FUN-6: unanswered calls widen through the band ladder or expire.
        // Once per second: re-notice wanted players with the [Predă-te] link.
        runtime.surrenders().tick();
        runtime.dispatch().tick();
        runtime.transfers().tick();
        runtime.escapes().tick();
        // POSTER-1: wanted faces cycle while nobody reads the board.
        runtime.posters().tick();
        runtime.prisonJobs().tick();
        runtime.parole().tick();
        // FUN-7: hunts decay to warrants; hunters get fading hints.
        runtime.manhunts().tick();
        // FUN-4: unsigned reports past deadline auto-file from the ledger.
        runtime.reportService().autoFileSweep();
        runtime.v2Mobilizations().expireDue();
        runtime.v2Campaigns().expireDue();
        runtime.v2Missions().expireDue();
        // Armata: unit operations schedule, muster, complete and pay themselves.
        runtime.army().tick();
        var appointed = runtime.v2Personnel().commissioner();
        String commissioner = appointed != null ? appointed.playerUuid
                : runtime.policies().commissionerUuid == null
                        || runtime.policies().commissionerUuid.isBlank()
                ? "commissioner" : runtime.policies().commissionerUuid;
        runtime.v2ComplaintEscalation().escalateDue(commissioner, "");
        runtime.dispatchOutbox();
        runtime.formSessions().purgeExpired();
        com.dwurdy.straja.adapter.in.npc.NpcInteractionService.purgeExpiredTokens();
        for (var player : runtime.serverGateway().onlinePlayers()) {
            runtime.guardDuty().tickPlayerDuty(player);
            if (runtime.serverGateway().tickCount() % 20 == 0) runtime.guardDuty().guidePatrol(player);
        }
        // Once a minute is plenty for a weekly payment, and a full inventory gets time to empty.
        if (runtime.serverGateway().tickCount() % 1200 == 0) {
            runtime.serverGateway().onlinePlayers().forEach(runtime::settleWeeklyStipend);
        }
        for (var sp : event.getServer().getPlayerList().getPlayers()) {
            refreshRankNameplate(runtime, sp);
            refreshGiveUpOffer(runtime, sp);
        }
        if (runtime.policies().testCommandsEnabled && runtime.policies().isLocalEnvironment()) {
            for (var virtual : runtime.testPlayers().all()) {
                runtime.guardDuty().tickPlayerDuty(virtual);
            }
        }
    }

    /**
     * Opens the give-up confirmation once for an eligible downed period. The
     * offer marker survives a client Cancel, while becoming ineligible clears
     * both the marker and any still-open give-up session so a later ordinary
     * downed period can offer it again.
     */
    private void refreshGiveUpOffer(StrajaRuntime runtime,
                                    net.minecraft.server.level.ServerPlayer player) {
        java.util.UUID playerId = player.getUUID();
        var gateway = new MinecraftPlayerGateway(player.getServer(), playerId);
        if (!runtime.custodyRoleplay().giveUpEligibility(gateway).eligible()) {
            clearGiveUpOffer(player);
            return;
        }

        if (!giveUpOffered.contains(playerId)) {
            var opened = FormSessionBridge.open(player, new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.GIVE_UP, "",
                    "@straja.give_up.title",
                    "@straja.give_up.confirmation",
                    java.util.List.of()));
            if (opened.isPresent()) {
                giveUpOffered.add(playerId);
                giveUpSessionIds.put(playerId, opened.get().sessionId());
                player.displayClientMessage(Component.translatable("straja.give_up.available"), true);
            }
        } else {
            String sessionId = giveUpSessionIds.get(playerId);
            if (sessionId != null
                    && (!(player.containerMenu instanceof StrajaFormMenu menu)
                    || !sessionId.equals(menu.view().sessionId()))) {
                // The native form's removed callback already consumed the
                // session on Cancel; forget only the live-menu bookkeeping.
                giveUpSessionIds.remove(playerId);
            }
        }
    }

    private void clearGiveUpOffer(net.minecraft.server.level.ServerPlayer player) {
        java.util.UUID playerId = player.getUUID();
        String sessionId = giveUpSessionIds.remove(playerId);
        if (sessionId != null) {
            FormSessionBridge.cancelSession(playerId, sessionId);
            if (player.containerMenu instanceof StrajaFormMenu menu
                    && sessionId.equals(menu.view().sessionId())) {
                player.closeContainer();
            }
        }
        giveUpOffered.remove(playerId);
    }

    /** §4: bracketed rank prefix on chat sender names. */
    @SubscribeEvent
    public void onNameFormat(PlayerEvent.NameFormat event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || !runtime.policies().rankPrefixChat) return;
        if (event.getEntity().getServer() == null) return; // client-side Player (e.g. rendering), no server to query
        var gateway = new MinecraftPlayerGateway(event.getEntity().getServer(), event.getEntity().getUUID());
        String prefix = runtime.playerQueries().rankPrefixFor(gateway);
        if (prefix != null) {
            event.setDisplayname(Component.literal(prefix + " ").append(event.getDisplayname()));
        }
    }

    /** §4: bracketed rank prefix in the TAB player list. */
    @SubscribeEvent
    public void onTabListNameFormat(PlayerEvent.TabListNameFormat event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || !runtime.policies().rankPrefixTab) return;
        if (event.getEntity().getServer() == null) return; // client-side Player (e.g. rendering), no server to query
        var gateway = new MinecraftPlayerGateway(event.getEntity().getServer(), event.getEntity().getUUID());
        String prefix = runtime.playerQueries().rankPrefixFor(gateway);
        if (prefix != null) {
            Component base = event.getDisplayName();
            if (base == null) {
                base = Component.literal(event.getEntity().getGameProfile().getName());
            }
            event.setDisplayName(Component.literal(prefix + " ").append(base));
        }
    }

    /**
     * §4 nameplate surface (opt-in): applies the "[Rank] Name" custom name and
     * clears it only while it is ours — a foreign custom name is left alone.
     * Runs once a second per online player.
     */
    private void refreshRankNameplate(StrajaRuntime runtime, net.minecraft.server.level.ServerPlayer sp) {
        String profile = sp.getGameProfile().getName();
        var current = sp.getCustomName();
        String owned = current != null ? current.getString() : null;
        boolean ours = owned != null && owned.startsWith("[") && owned.endsWith(" " + profile);
        if (!runtime.policies().rankPrefixNameplate) {
            if (ours) { sp.setCustomName(null); sp.setCustomNameVisible(false); }
            return;
        }
        var gateway = new MinecraftPlayerGateway(sp.getServer(), sp.getUUID());
        String prefix = runtime.playerQueries().rankPrefixFor(gateway);
        String expected = prefix != null ? prefix + " " + profile : null;
        if (expected == null) {
            if (ours) { sp.setCustomName(null); sp.setCustomNameVisible(false); }
            return;
        }
        if (!expected.equals(owned)) sp.setCustomName(Component.literal(expected));
        if (!sp.isCustomNameVisible()) sp.setCustomNameVisible(true);
    }

    /** Re-applies registry name/skin when a persisted NPC entity loads. */
    @SubscribeEvent
    public void onNpcJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()
                || !(event.getEntity() instanceof StrajaNpcEntity npc)) return;
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null) return;
        var registration = runtime.npcRegistry().registration(npc.getStringUUID());
        if (registration == null) {
            // Re-adopt persisted entities that outlived the registry; the port
            // rejects unknown roles rather than creating junk records.
            runtime.npcRegistry().adopt(npc.getStringUUID(), npc.getRoleId());
            return;
        }
        if (registration.role() != null && !registration.role().isEmpty()) {
            npc.setRoleId(registration.role());
        }
        if (registration.skin() != null && !registration.skin().isEmpty()) {
            npc.setSkin(registration.skin());
        }
        if (registration.displayName() != null && !registration.displayName().isEmpty()) {
            npc.setCustomName(Component.literal(registration.displayName()));
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var gateway = new MinecraftPlayerGateway(event.getEntity().getServer(), player.getUUID());
        runtime.recoverV2(gateway);
        runtime.guardDuty().recoverOnLogin(gateway);
        runtime.custodyRoleplay().recoverOnLogin(gateway);
        CustodyVisualSync.syncToPlayer(player, runtime.custodyRoleplay().visualStates());
        runtime.prisonRoleplay().recoverOnLogin(gateway);
        runtime.complaintRoleplay().claimPendingRewards(gateway);
        runtime.missionRoleplay().deliverPendingRewards(gateway);
        runtime.fineRoleplay().recoverOnLogin(gateway);
        runtime.bounties().recoverOnLogin(gateway);
        runtime.archiveRoleplay().deliverPending(gateway);
        runtime.expansionRoleplay().deliverPendingEvidence(gateway);
        runtime.emergencyRoleplay().deliverUrgency(gateway);
        runtime.roomRoleplay().assignAutomatically(gateway);
        runtime.roomRoleplay().processWaitlist();
        runtime.audienceRoleplay().deliverOutcome(gateway);
        runtime.v2Promotions().deliverOutcome(gateway);
        runtime.v2JoinRequests().deliverOutcome(gateway);
        runtime.storage().onLogin(gateway);
        runtime.letters().deliverTo(gateway);
        // Stale crossing/board state from a previous session must not seed M2.
        runtime.checkpoints().clearPlayer(gateway.uuid());
        String setupHint = runtime.playerQueries().setupHintFor(gateway, runtime.setupProbes());
        if (setupHint != null) {
            gateway.tell(Tr.t("%sSetup is incomplete. %s Run /straja setup for the full checklist.", Text.STRAJA_PREFIX, setupHint));
        }
    }

    /** A closed deposit chest hands in what the player left for their missions. */
    @SubscribeEvent
    public void onContainerClose(net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Close event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        runtime.missionBoard().onContainerClosed(
                new MinecraftPlayerGateway(player.getServer(), player.getUUID()));
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        clearGiveUpOffer(player);
        // Disarm any storage pick — a relogged admin's next click shouldn't
        // silently overwrite the picked configuration.
        runtime.storage().setPickMode(
                new MinecraftPlayerGateway(player.getServer(), player.getUUID()), "off");
        runtime.prisonRoleplay().setPickMode(
                new MinecraftPlayerGateway(player.getServer(), player.getUUID()), "off");
        runtime.checkpoints().setPickMode(
                new MinecraftPlayerGateway(player.getServer(), player.getUUID()), null, "off");
        runtime.desks().disarmPick(player.getUUID());
        runtime.payroll().onLogout(player.getUUID());
        runtime.missionBoard().onLogout(player.getUUID());
        var gateway = new MinecraftPlayerGateway(event.getEntity().getServer(), player.getUUID());
        runtime.checkpoints().clearPlayer(gateway.uuid());
        runtime.custodyRoleplay().recoverOnLogout(gateway);
        // Shift pause: stamp the disconnect so next login can resume a
        // short break or auto-end a long one.
        runtime.guardDuty().noteLogout(gateway);
        // Pending admin-tool state (routes, corners, templates) never survives logout.
        runtime.adminTools().clearState(gateway);
        toolClickHandledAt.remove(player.getUUID());
        NpcPresentationRuntime.forgetCustomNpcAdminAttack(player.getUUID());
        CustodyVisualSync.sync(runtime.custodyRoleplay().visualStates());
    }

    @SubscribeEvent
    public void onChat(net.neoforged.neoforge.event.ServerChatEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null) return;
        // A talking member is not AFK — on an RP server the patrol *is* the
        // talking. Chat closes the salary activity gap like movement does.
        runtime.guardDuty().noteChat(
                new MinecraftPlayerGateway(event.getPlayer().getServer(), event.getPlayer().getUUID()));
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        // Respawn moves the player without a walking crossing — stale prev
        // position would otherwise evaluate the death→spawn jump.
        runtime.checkpoints().clearPlayer(player.getUUID());
        var gateway = new MinecraftPlayerGateway(player.getServer(), player.getUUID());
        runtime.custodyRoleplay().recoverOnRespawn(gateway);
        runtime.prisonRoleplay().onRespawn(gateway);
    }

    @SubscribeEvent
    public void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        runtime.custodyRoleplay().recoverOnDimensionChange(
                new MinecraftPlayerGateway(player.getServer(), player.getUUID()));
    }

    /**
     * Classifies damage before it can resolve. The custody service owns the
     * one-outcome decision; this adapter only translates the NeoForge event
     * into domain inputs and cancels the event when a non-vanilla provider
     * owns it.
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public void onIncomingDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer target)) return;
        // /kill and the void always kill, also in custody.
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var targetGateway = new MinecraftPlayerGateway(target.getServer(), target.getUUID());
        var attackerEntity = event.getSource().getEntity();
        var attacker = attackerEntity instanceof net.minecraft.server.level.ServerPlayer player
                ? player : null;
        var attackerGateway = attacker == null
                ? null : new MinecraftPlayerGateway(attacker.getServer(), attacker.getUUID());
        if (attackerGateway != null
                && runtime.custodyRoleplay().actionBlocked(attackerGateway, "combat")) {
            event.setCanceled(true);
            return;
        }
        if (attackerGateway != null) {
            runtime.expansionRoleplay().recordHostileDamage(attackerGateway, targetGateway);
        }

        // Baton/whip behavior remains a distinct non-lethal weapon flow. It owns
        // its event before the general lethal resolver can see it.
        if (attackerGateway != null) {
            var enforcementWeapon = runtime.custodyRoleplay().batonStrike(attackerGateway, targetGateway,
                    target.getHealth(), target.getAbsorptionAmount(), event.getAmount());
            switch (enforcementWeapon.action()) {
                case CANCEL -> {
                    if (isSuccessfulWhipHit(attacker, enforcementWeapon.reason())) {
                        WhipItem.animateHit(attacker, target);
                    }
                    event.setCanceled(true);
                    return;
                }
                case ALLOW_NONLETHAL -> {
                    if (isWhip(attacker)) {
                        WhipItem.animateHit(attacker, target);
                        event.setAmount(Math.min(event.getAmount(), WhipItem.maxDamage()));
                    } else {
                        event.setAmount((float) runtime.custodyRoleplay()
                                .capBatonDamage(target.getHealth(), target.getAbsorptionAmount()));
                    }
                    return;
                }
                default -> {}
            }
        }

        boolean downed = runtime.custodyRoleplay().isDowned(targetGateway);
        boolean weaponHit = attacker != null && isWeaponHit(attacker);
        boolean explicitHardKill = attacker != null && isExplicitHardKill(attacker);
        OptionalCustodyProvider.ProviderState providerState = optionalCustodyProvider == null
                ? OptionalCustodyProvider.ProviderState.NONE
                : optionalCustodyProvider.inspect(target);
        var providerAction = VampirismOwnershipPolicy.incomingDamageAction(
                providerState, explicitHardKill);
        if (providerAction
                == VampirismOwnershipPolicy.IncomingDamageAction.CANCEL_PROVIDER_DBNO_FOLLOW_UP) {
            event.setCanceled(true);
            return;
        }
        boolean lethal = target.getHealth() > 0
                && event.getAmount() >= target.getHealth() + target.getAbsorptionAmount();
        if (!downed && !lethal && !explicitHardKill) return;

        var category = explicitHardKill ? com.dwurdy.straja.domain.model.DamageCategory.EXCEPTIONAL
                : downed && weaponHit
                ? com.dwurdy.straja.domain.model.DamageCategory.SECOND_WEAPON_HIT
                : weaponHit
                ? com.dwurdy.straja.domain.model.DamageCategory.ORDINARY
                : com.dwurdy.straja.domain.model.DamageCategory.NON_WEAPON;
        // DC-005 supplies the optional provider flags. False is the safe
        // absence case and guarantees no accidental Straja/Vampirism overlap.
        var decision = runtime.custodyRoleplay().resolveLethalEvent(
                targetGateway, attackerGateway, category, explicitHardKill,
                providerState.eligibleForDbno(), providerState.dbnoActive(),
                attacker != null || attackerEntity != null && npcRoleOf(runtime, attackerEntity) != null);
        if (VampirismOwnershipPolicy.cancelIncomingDamage(decision.outcome())) {
            event.setCanceled(true);
        } else {
            switch (decision.outcome()) {
            case HARD_KILL, STRAJA_DEATH -> event.setAmount((float) Math.max(
                    event.getAmount(), target.getHealth() + target.getAbsorptionAmount()));
            case VANILLA_DEATH -> { /* vanilla death proceeds */ }
                case VAMPIRISM_DBNO -> { /* allow Vampirism's LivingDeath DBNO handoff */ }
                default -> { /* cancellation handled above */ }
            }
        }
    }

    private static boolean isWeaponHit(net.minecraft.server.level.ServerPlayer attacker) {
        return !attacker.getMainHandItem().isEmpty()
                && attacker.getMainHandItem().isDamageableItem();
    }

    private static boolean isWhip(net.minecraft.server.level.ServerPlayer attacker) {
        return attacker != null && attacker.getMainHandItem().is(StrajaItems.WHIP.get());
    }

    private static boolean isSuccessfulWhipHit(net.minecraft.server.level.ServerPlayer attacker, String reason) {
        return isWhip(attacker)
                && ("surrender_requested".equals(reason) || "no_cuffs_available".equals(reason));
    }

    private static boolean isExplicitHardKill(net.minecraft.server.level.ServerPlayer attacker) {
        String itemId = BuiltInRegistries.ITEM.getKey(attacker.getMainHandItem().getItem()).toString();
        return itemId.endsWith(":stake") || itemId.equals("straja:execution_weapon");
    }

    /**
     * Right-clicking a player with a restraint tool routes to the custody
     * service: cuffs request, rope bind, head sack, key/cutters release.
     */
    @SubscribeEvent
    public void onEntityInteract(
            net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getLevel().isClientSide()
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var gateway = new MinecraftPlayerGateway(player.getServer(), player.getUUID());
        if (runtime.custodyRoleplay().actionBlocked(gateway, "interact")) {
            event.setCanceled(true);
            return;
        }
        // Admin tools claim the entity click before any roleplay routing: the
        // wand opens the NPC menu, the cloner captures the template. A
        // non-Straja target (or wrong holder) is denied inside the service.
        // The interact packet fires once per hand — claim the offhand
        // follow-up too so a second menu or the roleplay surface cannot leak.
        var heldTool = AdminToolSurface.tool(gateway.mainHand());
        if (heldTool == AdminToolSurface.Tool.NPC_WAND
                || heldTool == AdminToolSurface.Tool.NPC_CLONER) {
            // CustomNPCs owns its own interaction event bus. Let the provider
            // adapter receive the target so the NPC wand opens the real
            // CustomNPCs provisioning GUI instead of the legacy chat menu.
            if (heldTool == AdminToolSurface.Tool.NPC_WAND
                    && NpcPresentationRuntime.isCustomNpcTarget(event.getTarget())) {
                return;
            }
            event.setCanceled(true);
            if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
                // The item-use packet trailing this interact must not also
                // fire the air gesture (patrol finish / template clear).
                toolClickHandledAt.put(player.getUUID(), player.level().getGameTime());
                String targetUuid = event.getTarget().getStringUUID();
                if (heldTool == AdminToolSurface.Tool.NPC_WAND) {
                    NpcRoles.sendToolMenu(player, runtime.adminTools().npcWandMenu(
                            gateway, targetUuid,
                            !(event.getTarget() instanceof net.minecraft.server.level.ServerPlayer),
                            event.getTarget() instanceof StrajaNpcEntity));
                } else {
                    runtime.adminTools().cloneCapture(gateway, targetUuid);
                }
            }
            return;
        }
        // A registry-bound NPC routes its role surface here regardless of
        // entity type — bound foreign NPCs (villagers, pre-existing
        // CustomNPCs, any other mod's entity) never run
        // StrajaNpcEntity.mobInteract, yet still land on the same desk
        // menu through NpcRoles.interact below. Consuming the packet makes
        // the Straja role own the click: the host entity's own interaction
        // is suppressed. Unregistered targets fall through untouched, so a
        // foreign NPC keeps its native dialog and an unregistered
        // StrajaNpcEntity still reaches mobInteract.
        if (!(event.getTarget() instanceof net.minecraft.server.level.ServerPlayer target)) {
            String boundHostId = event.getTarget().getStringUUID();
            // ITEM-1: the coin gesture outranks every desk surface — a
            // jailed prisoner holding coins on a sworn officer is a bribe,
            // not a menu click. The role resolves through the canonical
            // binding first, then the legacy registry record.
            if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
                String officerRole = NpcPresentationRuntime
                        .assignedRoleForHost(boundHostId).orElse(null);
                if (officerRole == null || officerRole.isBlank()) {
                    var reg = runtime.npcRegistry().registration(boundHostId);
                    officerRole = reg == null ? null : reg.role();
                }
                if (NpcInteractionService.coinBribeGesture(gateway, boundHostId,
                        event.getTarget().getName().getString(), officerRole,
                        gateway.mainHand().id())) {
                    event.setCanceled(true);
                    toolClickHandledAt.put(player.getUUID(),
                            player.level().getGameTime());
                    return;
                }
            }
            // desk-menu-bound hosts have no provider event bus of their own —
            // the vanilla right-click opens the chest surface here, ahead of
            // the generic binding check that would otherwise swallow the
            // packet for a provider's own listener.
            if (NpcPresentationRuntime.deskProviderOwns(boundHostId)) {
                event.setCanceled(true);
                if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
                    // Same trailing-packet guard as the tool claim above.
                    toolClickHandledAt.put(player.getUUID(), player.level().getGameTime());
                    NpcPresentationRuntime.openBoundDeskSurface(player, boundHostId);
                }
                return;
            }
            // Canonical provider bindings own their interaction ahead of
            // legacy role records. Unassigning preserves any older legacy
            // record, which resumes without destructive migration.
            if (NpcPresentationRuntime.hasBindingForHost(event.getTarget().getStringUUID())) return;
            var registration = runtime.npcRegistry().registration(event.getTarget().getStringUUID());
            if (registration != null && registration.role() != null
                    && NpcRoles.isKnown(registration.role())
                    && event.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
                event.setCanceled(true);
                if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
                    // Same trailing-packet guard as the tool claim: a held
                    // patrol wand must not see this click as an air gesture.
                    toolClickHandledAt.put(player.getUUID(), player.level().getGameTime());
                    // A held book still earns its copy, but the copy is an
                    // affordance, not a gate — the desk/chat surface must
                    // always open so institution tasks stay reachable through
                    // the GUI while holding a book.
                    NpcRoles.trySecretaryBookCopy(registration.role(), gateway);
                    NpcRoles.interact(registration.role(), player, level);
                }
            }
            return;
        }
        var targetGateway = new MinecraftPlayerGateway(target.getServer(), target.getUUID());
        if (runtime.compatibility().nativeCarryAllowed()
                && player.isCrouching() && gateway.mainHand().isEmpty()) {
            boolean handled = runtime.custodyRoleplay().dropCarry(gateway, targetGateway, "manual_drop");
            if (!handled) handled = runtime.custodyRoleplay().startCarry(gateway, targetGateway);
            if (handled) event.setCanceled(true);
            return;
        }
        if (!player.isCrouching() && gateway.mainHand().isEmpty()) {
            boolean handled = runtime.custodyRoleplay().advanceResuscitation(
                    gateway, targetGateway, 100);
            if (!handled) handled = runtime.custodyRoleplay().startResuscitation(gateway, targetGateway);
            if (handled) event.setCanceled(true);
            return;
        }
        String held = gateway.mainHand().id();
        if ("straja:evidence_bag".equals(held)) {
            var search = runtime.expansionRoleplay().beginSearch(gateway, targetGateway);
            if (search != null) {
                NpcRoles.openEvidenceForm(player, search, runtime);
                event.setCanceled(true);
            }
            return;
        }
        if ("straja:order_book".equals(held) || "straja:mission_carnet".equals(held)) {
            if (runtime.missionRoleplay().issueDraft(gateway, targetGateway)) event.setCanceled(true);
            return;
        }
        if ("straja:fine_book".equals(held)) {
            if (runtime.fineRoleplay().issueFromDraft(gateway, targetGateway)) event.setCanceled(true);
            return;
        }
        // ITEM-1: coins in hand on an on-duty guard = the bribe gesture.
        // Only a jailed player can make it — everyone else just hands over
        // nothing and keeps the normal interact surface. MAIN_HAND only —
        // the off-hand packet must not re-fire the same offer.
        if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                && held != null && runtime.policies().coinItemIds.containsValue(held)
                && runtime.playerQueries().isOnDutyGuard(targetGateway)) {
            if (runtime.prisonRoleplay().registerStatus(gateway)
                    == com.dwurdy.straja.domain.model.PrisonerStatus.IN_CELL
                    && runtime.escapes().bribeAt(gateway, targetGateway)) {
                event.setCanceled(true);
            }
            return;
        }
        boolean handled = switch (held) {
            case "straja:cuffs" -> player.isCrouching()
                    && runtime.custodyRoleplay().isCuffed(targetGateway)
                    ? runtime.custodyRoleplay().toggleRestraintMode(gateway, targetGateway)
                    : runtime.custodyRoleplay().requestCuffs(gateway, targetGateway);
            case "straja:rope" -> runtime.custodyRoleplay().applyRope(gateway, targetGateway);
            case "straja:head_sack" -> runtime.custodyRoleplay().applyHeadSack(gateway, targetGateway);
            case "straja:cuff_key", "straja:crowbar", "straja:bolt_cutters", "straja:keychain" ->
                    runtime.custodyRoleplay().release(gateway, targetGateway);
            default -> false;
        };
        if (handled) event.setCanceled(true);
    }

    /**
     * The CustomNPCs damage event is too late for authoring: that provider
     * only emits it after an attack has become damage. Capture the Minecraft
     * attack boundary first so an operator's NPC Wand always opens the
     * provider-native provisioning GUI and never damages the target.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onAttackEntity(
            net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) {
        if (event.getEntity().level().isClientSide()
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        if (NpcPresentationRuntime.handleCustomNpcAdminAttack(player, event.getTarget())) {
            toolClickHandledAt.put(player.getUUID(), player.level().getGameTime());
            event.setCanceled(true);
        }
    }

    /** Restrained players cannot use items, blocks or entities. */
    @SubscribeEvent
    public void onRightClickItem(
            net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getLevel().isClientSide()
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var gateway = new MinecraftPlayerGateway(player.getServer(), player.getUUID());
        if (runtime.custodyRoleplay().actionBlocked(gateway, "item_use")) event.setCanceled(true);
        else if (useAdminTool(runtime, player, gateway, event.getHand())) event.setCanceled(true);
        else if (usePhysicalItem(runtime, gateway)) event.setCanceled(true);
    }

    /**
     * Air clicks with admin tools: sneak + click finishes the patrol route or
     * clears the cloner template; a plain patrol-wand click reports progress.
     * Main hand only — the offhand follow-up packet must not fire it twice.
     */
    private boolean useAdminTool(StrajaRuntime runtime,
                                 net.minecraft.server.level.ServerPlayer player,
                                 PlayerGateway gateway,
                                 net.minecraft.world.InteractionHand hand) {
        if (hand != net.minecraft.world.InteractionHand.MAIN_HAND) return false;
        // The item-use packet also trails every non-consuming block/entity
        // click with the tool — that follow-up is not an air click.
        Long handledAt = toolClickHandledAt.get(player.getUUID());
        if (handledAt != null && player.level().getGameTime() - handledAt <= 1) return false;
        return switch (AdminToolSurface.tool(gateway.mainHand())) {
            case PATROL_WAND -> {
                if (player.isShiftKeyDown()) runtime.adminTools().patrolFinish(gateway);
                else runtime.adminTools().patrolStatus(gateway);
                yield true;
            }
            case NPC_CLONER -> {
                if (!player.isShiftKeyDown()) yield false;
                runtime.adminTools().cloneClear(gateway);
                yield true;
            }
            default -> false;
        };
    }

    /**
     * Prisoners are in adventure mode, where the client swings the arm but
     * never reports the block it hit, so {@link #onLeftClickBlock} stays
     * silent. The dig is read from the swing itself: {@code swingTime} is -1
     * only between the swing packet and the player's next tick.
     */
    @SubscribeEvent
    public void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)
                || !player.swinging || player.swingTime != -1
                || player.swingingArm != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null) return;
        var pos = blockHitWithoutPacket(player);
        if (pos == null) return;
        runtime.escapes().onDigSwing(new MinecraftPlayerGateway(player.getServer(), player.getUUID()),
                player.level().dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    /** The block a swing lands on when the client keeps the hit to itself, else null. */
    private static net.minecraft.core.BlockPos blockHitWithoutPacket(
            net.minecraft.server.level.ServerPlayer player) {
        double reach = player.blockInteractionRange();
        if (!(player.pick(reach, 1f, false) instanceof net.minecraft.world.phys.BlockHitResult hit)
                || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        var pos = hit.getBlockPos();
        if (!player.blockActionRestricted(player.level(), pos, player.gameMode.getGameModeForPlayer())) return null;
        // A swing at someone standing in front of the wall is not a dig.
        var eye = player.getEyePosition();
        var body = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(player, eye,
                hit.getLocation(), player.getBoundingBox().inflate(reach),
                entity -> !entity.isSpectator() && entity.isPickable(), eye.distanceToSqr(hit.getLocation()));
        return body == null ? pos : null;
    }

    @SubscribeEvent
    public void onLeftClickBlock(
            net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getLevel().isClientSide()
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var gateway = new MinecraftPlayerGateway(player.getServer(), player.getUUID());
        var pos = event.getPos();
        String dimension = player.level().dimension().location().toString();
        // FUN-9: a prisoner's swing on a tunnel block counts as dig work —
        // jailed players are not "blocked" from interacting, only chained ones.
        if (runtime.escapes().onDigSwing(gateway, dimension,
                pos.getX(), pos.getY(), pos.getZ())) {
            event.setCanceled(true);
            return;
        }
        if (runtime.custodyRoleplay().actionBlocked(gateway, "interact")) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onRightClickBlock(
            net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getLevel().isClientSide()
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var gateway = new MinecraftPlayerGateway(player.getServer(), player.getUUID());
        if (runtime.custodyRoleplay().actionBlocked(gateway, "interact")) {
            event.setCanceled(true);
            return;
        }
        var pos = event.getPos();
        String dimension = player.level().dimension().location().toString();
        if (runtime.roomRoleplay().protectBlock(gateway, dimension, pos.getX(), pos.getY(), pos.getZ())) {
            event.setCanceled(true);
            return;
        }
        // An armed storage pick consumes the click before any chest can open.
        // RightClickBlock fires once per hand — main hand only, like the wand
        // tools below, or a single zone click would complete both corners.
        if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                && (runtime.storage().onPickClick(gateway, dimension, pos.getX(), pos.getY(), pos.getZ())
                || runtime.missionBoard().onClick(gateway, dimension, pos.getX(), pos.getY(), pos.getZ())
                || runtime.prisonRoleplay().onPickClick(gateway, dimension, pos.getX(), pos.getY(), pos.getZ())
                || runtime.checkpoints().onPickClick(gateway, dimension, pos.getX(), pos.getY(), pos.getZ())
                || runtime.desks().onPickClick(gateway, dimension, pos.getX(), pos.getY(), pos.getZ())
                // FUN-7: bolt cutters / crowbar on a cell door starts the
                // tamper channel — consumed only when a door was found.
                || runtime.prisonRoleplay().onCellTamper(gateway, dimension,
                        pos.getX(), pos.getY(), pos.getZ())
                // FUN-10: a declared work point is the job surface — the click
                // reads the quota or settles the goods already in the bag.
                || runtime.prisonJobs().onPostClick(gateway, dimension,
                        pos.getX(), pos.getY(), pos.getZ()))) {
            event.setCanceled(true);
            return;
        }
        // The block-interact packet fires once per hand; routing the main-hand
        // packet only keeps a single click from toggling a waypoint on and
        // straight back off, while an item in the offhand still works.
        if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
            var tool = AdminToolSurface.tool(gateway.mainHand());
            switch (tool) {
            case PRISON_MARKER -> {
                // Two-click corner selection; once both corners exist the
                // confirm token registers the cell through the normal path.
                if (runtime.adminTools().cellClick(gateway, dimension,
                        pos.getX(), pos.getY(), pos.getZ())) {
                    NpcRoles.sendToolPrompt(player,
                            Tr.t("%sThe cell is marked out.", Text.STRAJA_PREFIX),
                            Tr.t("Confirm the cell"), "tool-cell-confirm");
                }
            }
            case PATROL_WAND -> runtime.adminTools().patrolClick(gateway, dimension,
                    pos.getX(), pos.getY(), pos.getZ());
            case SURVEY_ROD -> NpcRoles.sendToolMenu(player, runtime.adminTools().surveyMenu(
                    gateway, dimension, pos.getX(), pos.getY(), pos.getZ()));
            case NPC_CLONER -> {
                // Click a block face: spawn a registered copy of the captured
                // template one block off the face, like /straja npc spawn.
                var spawnPos = event.getFace() == null ? pos.above() : pos.relative(event.getFace());
                var template = runtime.adminTools().cloneSpawnAt(gateway, dimension,
                        spawnPos.getX(), spawnPos.getY(), spawnPos.getZ());
                if (template != null) {
                    var entity = StrajaNpcEntity.spawn(player.serverLevel(),
                            spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5,
                            template.role(), template.skin(), template.displayName());
                    runtime.adminTools().registerClone(gateway, entity.getStringUUID());
                }
            }
            case ROOM_MARKER ->
                    runtime.roomRoleplay().markerSelect(gateway, dimension,
                            pos.getX(), pos.getY(), pos.getZ());
            default -> {}
            }
            if (tool != AdminToolSurface.Tool.NONE) {
                // The client sends an item-use packet after any non-consuming
                // block result — the air gesture must not double-fire here.
                toolClickHandledAt.put(player.getUUID(), player.level().getGameTime());
                event.setCanceled(true);
                return;
            }
        }
        if (usePhysicalItem(runtime, gateway)) event.setCanceled(true);
    }

    /**
     * Routes only the already-registered paper items to safe player-facing
     * service reads.  Item custom data is untrusted input: record IDs are
     * bounded before they reach a service, which then performs the persisted
     * existence and access checks.
     */
    public static boolean usePhysicalItem(StrajaRuntime runtime, PlayerGateway player) {
        ItemView item = player.mainHand();
        switch (PhysicalItemSurface.action(item)) {
            case MISSION_CARNET -> {
                // A delivered order is visible through the normal mission
                // projection; an issuer's reusable carnet shows its own draft.
                if (PhysicalItemSurface.validRecordId(item.data("StrajaMissionId")) != null) {
                    runtime.missionRoleplay().list(player);
                } else if (runtime.playerQueries().isCommissioner(player)
                        || runtime.playerQueries().hasCapability(player, Capability.CREATE_MISSIONS)) {
                    runtime.missionRoleplay().draftStatus(player);
                } else {
                    runtime.missionRoleplay().list(player);
                }
                return true;
            }
            case ARCHIVE_FOLDER -> {
                String folderId = PhysicalItemSurface.validRecordId(item.data("ArchiveFolderId"));
                if (folderId == null) runtime.archiveRoleplay().listFolders(player);
                else runtime.archiveRoleplay().readFolder(player, folderId);
                return true;
            }
            case ARCHIVE_DOCUMENT -> {
                String documentId = PhysicalItemSurface.firstValidRecordId(
                        item.data("ArchiveDocumentId"), item.data("ArchiveCopyOf"));
                if (documentId == null) {
                    player.refuse("straja.item.archive_ref", "straja.remedy.archivist");
                } else {
                    runtime.archiveRoleplay().readSheet(player, documentId);
                }
                return true;
            }
            case ARCHIVE_TOOL -> {
                // Carbon paper, the archive stamp and official envelopes are
                // consumables/tools: they never act on item metadata. The
                // archivist's projected actions appear while carrying them.
                player.tell(Tr.t("Use this item at the Archivist; the actions depend on what you carry."));
                return true;
            }
            case FINE_BOOK -> {
                if (runtime.playerQueries().hasCapability(player, Capability.ISSUE_FINES)) {
                    player.tell(runtime.fineRoleplay().draftText(player));
                } else {
                    player.refuse("straja.item.fine_book_reserved", "straja.remedy.duty");
                }
                return true;
            }
            case FINE_NOTICE -> {
                // listFines filters to the holder's own fines or commissioner
                // visibility; the notice ID is intentionally not trusted as a
                // payment authorization.
                runtime.fineRoleplay().listFines(player);
                return true;
            }
            case TRAINING_MANUAL -> {
                // TrainingManualItem owns the vanilla written-book interaction.
                return false;
            }
            case ALARM_WHISTLE -> {
                // AlarmWhistleItem owns the server-authoritative use action.
                return false;
            }
            case EVIDENCE_BAG, CONFISCATION_RECEIPT -> {
                player.tell(Tr.t("Reference item. The server registry holds the authority."));
                return true;
            }
            case IDENTITY_CARD -> {
                String cardId = PhysicalItemSurface.validRecordId(item.data("IdentityCardId"));
                if (cardId == null || !cardId.startsWith("ID-")) {
                    player.refuse("straja.item.id_ref", "straja.remedy.archivist");
                } else {
                    runtime.identityCards().read(player, cardId,
                            item.data("IdentityCardHolder"), item.data("IdentityCardAuthenticity"));
                }
                return true;
            }
            case OFFICIAL_DOCUMENT -> {
                String documentId = PhysicalItemSurface.validRecordId(item.data("DocumentId"));
                var document = documentId == null ? null : runtime.v2Documents().inspect(documentId);
                if (document == null) player.refuse("straja.item.doc_ref", "straja.remedy.archivist");
                else player.tell(Tr.t("Official document %s | %s | %s", document.documentId, document.type,
                        document.status));
                return true;
            }
            case OFFICIAL_INSTRUMENT -> {
                String instrumentId = PhysicalItemSurface.validRecordId(item.data("InstrumentId"));
                var instrument = runtime.v2Documents().instruments().stream()
                        .filter(value -> value != null && value.instrumentId.equals(instrumentId))
                        .findFirst().orElse(null);
                if (instrument == null || (!player.uuid().toString().equals(instrument.holder)
                        && !runtime.playerQueries().isCommissioner(player))) {
                    player.refuse("straja.item.tool_ref", "straja.remedy.retry");
                } else {
                    player.tell(Tr.t("Instrument %s | %s | quantity %s/%s", instrument.instrumentId,
                            instrument.instrumentType, instrument.remainingQuantity,
                            instrument.initialQuantity));
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** #247 — anvil stamp strike preview: regulated item + seal_stamp. */
    @SubscribeEvent
    public void onAnvilUpdate(net.neoforged.neoforge.event.AnvilUpdateEvent event) {
        com.dwurdy.straja.adapter.in.crafting.AnvilForgeSurface.onAnvilUpdate(event);
    }

    /** #247 — anvil strike take: the only moment a forgery roll is legal. */
    @SubscribeEvent
    public void onAnvilRepair(net.neoforged.neoforge.event.entity.player.AnvilRepairEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        com.dwurdy.straja.adapter.in.crafting.AnvilForgeSurface.onAnvilRepair(event);
    }

    /** Occupied room blocks cannot be modified by placed blocks. */
    @SubscribeEvent
    public void onBlockPlace(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getLevel().isClientSide()
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var gateway = new MinecraftPlayerGateway(player.getServer(), player.getUUID());
        var pos = event.getPos();
        String dimension = player.level().dimension().location().toString();
        if (!runtime.playerQueries().isCommissioner(gateway)
                && runtime.roomRoleplay().protectBlock(gateway, dimension, pos.getX(), pos.getY(), pos.getZ())) {
            event.setCanceled(true);
            return;
        }
        String placedId = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(event.getPlacedBlock().getBlock()).toString();
        // FUN-9: placing a block over a dig site fills the tunnel.
        runtime.escapes().onBlockPlaced(gateway, dimension, pos.getX(), pos.getY(), pos.getZ());
        runtime.storage().onBlockPlaced(gateway, dimension, pos.getX(), pos.getY(), pos.getZ(), placedId);
    }

    /** Explosions cannot destroy occupied room blocks or their managed signs. */
    @SubscribeEvent
    public void onExplosion(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getLevel().isClientSide()) return;
        String dimension = event.getLevel().dimension().location().toString();
        event.getAffectedBlocks().removeIf(pos -> runtime.roomRoleplay().isProtectedBlock(
                dimension, pos.getX(), pos.getY(), pos.getZ()));
    }

    /** Blocks inside a configured cell are protected from non-admin players. */
    @SubscribeEvent
    public void onBlockBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getLevel().isClientSide()
                || !(event.getPlayer() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var gateway = new MinecraftPlayerGateway(player.getServer(), player.getUUID());
        if (runtime.playerQueries().isCommissioner(gateway)) return;
        var pos = event.getPos();
        String dimension = player.level().dimension().location().toString();
        if (runtime.prisonRoleplay().insideCell(dimension, pos.getX(), pos.getY(), pos.getZ())) {
            event.setCanceled(true);
            gateway.refuse("straja.cell.protected", "straja.remedy.ask_commissioner");
            return;
        }
        if (runtime.roomRoleplay().protectBlock(gateway, dimension, pos.getX(), pos.getY(), pos.getZ())) {
            event.setCanceled(true);
            return;
        }
        if (runtime.roomRoleplay().roomAtSign(dimension, pos.getX(), pos.getY(), pos.getZ()) != null) {
            event.setCanceled(true);
            gateway.tell(Tr.t("Straja manages this room sign automatically."));
            return;
        }
        String brokenId = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(event.getState().getBlock()).toString();
        runtime.storage().onBlockBroken(gateway, dimension, pos.getX(), pos.getY(), pos.getZ(), brokenId);
    }

    /** Watched goods picked up inside a protected zone flag the taker. */
    @SubscribeEvent
    public void onItemPickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || !(event.getPlayer() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var itemEntity = event.getItemEntity();
        if (itemEntity.level().isClientSide()) return;
        // Post fires after the pickup: current is the *remaining* stack, so the
        // amount taken is original − current.
        int taken = event.getOriginalStack().getCount() - event.getCurrentStack().getCount();
        if (taken <= 0) return;
        var gateway = new MinecraftPlayerGateway(player.getServer(), player.getUUID());
        String itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(event.getOriginalStack().getItem()).toString();
        var pos = itemEntity.blockPosition();
        runtime.storage().onItemPickedUp(gateway,
                itemEntity.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(), itemId, taken);
    }

    /**
     * On-duty guards must not damage the jailer when
     * {@code jailerGuardImmunity} is on. Native Straja NPCs enforce that in
     * {@code officerMayTakeDamage}; a registry-bound foreign NPC never runs
     * those overrides, so the same rule is applied here. Non-jailer bound
     * NPCs keep the host mod's damage rules untouched.
     */
    @SubscribeEvent
    public void onBoundNpcIncomingDamage(
            net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getEntity().level().isClientSide()
                || event.getEntity() instanceof StrajaNpcEntity) return;
        if (!com.dwurdy.straja.adapter.in.npc.NpcRoles.isOfficerRole(
                npcRoleOf(runtime, event.getEntity()))) return;
        if (!(event.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer attacker)) return;
        var gateway = new MinecraftPlayerGateway(attacker.getServer(), attacker.getUUID());
        if (!runtime.policies().jailerDamageAllowed(
                runtime.playerQueries().isOnDutyGuard(gateway))) {
            event.setCanceled(true);
        }
    }

    /**
     * Armament is the engagement license: an unarmed faction NPC never picks
     * a fight. Canceling the target acquisition in the setTarget hook covers
     * CustomNPCs' own retaliation AI — the periodic aggro sweep alone would
     * leave up to a full sweep of fight-back after every hit taken.
     */
    @SubscribeEvent
    public void onUnarmedGuardTarget(
            net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getEntity().level().isClientSide()
                || !(event.getNewAboutToBeSetTarget()
                        instanceof net.minecraft.world.entity.player.Player)) return;
        if (runtime.wantedRoleplay().unarmedGuardTargetBlocked(event.getEntity().getUUID())) {
            event.setCanceled(true);
        }
    }

    /**
     * LAW-007 escort protection: a wanted suspect cuffed and tethered to a
     * reachable officer is already caught — guard NPCs (CustomNPCs faction
     * members or native guard-role entities) must never damage them. This is
     * the hard wall behind the scan's soft suspension: it cancels the hit
     * even in the window before the next aggro tick clears the target.
     */
    @SubscribeEvent
    public void onGuardVsEscortedDamage(
            net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getEntity().level().isClientSide()
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer target)) {
            return;
        }
        var attacker = event.getSource().getEntity();
        if (attacker == null || attacker instanceof net.minecraft.server.level.ServerPlayer) {
            return;
        }
        var targetGateway = new MinecraftPlayerGateway(target.getServer(), target.getUUID());
        if (runtime.wantedRoleplay().guardDamageBlocked(attacker.getUUID(),
                npcRoleOf(runtime, attacker), targetGateway)) {
            event.setCanceled(true);
        }
    }

    /** Hurting or killing an institutional officer spawns an assault mission. */
    @SubscribeEvent
    public void onNpcDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getEntity().level().isClientSide()
                || !com.dwurdy.straja.adapter.in.npc.NpcRoles.isOfficerRole(
                        npcRoleOf(runtime, event.getEntity()))) return;
        if (!(event.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer attacker)) return;
        var gateway = new MinecraftPlayerGateway(attacker.getServer(), attacker.getUUID());
        String outcome = event.getEntity().getHealth() <= 0.5f ? "KILLED" : "WOUNDED";
        runtime.fineRoleplay().createJailerAssaultMission(gateway,
                event.getEntity().getStringUUID(), outcome);
        runtime.incidents().createJailerAssault(gateway,
                event.getEntity().getStringUUID(), outcome);
        if (!"KILLED".equals(outcome)) {
            runtime.reputation().recordJailerAssault(gateway,
                    event.getEntity().getStringUUID(), false);
        }
    }

    /**
     * Jailer death escalates the assault mission; a wanted suspect's death at a
     * guard's hand closes the arrest task with the reduced death bounty.
     */
    @SubscribeEvent
    public void onEntityDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getEntity().level().isClientSide()) return;
        net.minecraft.server.level.ServerPlayer attacker = event.getSource().getEntity()
                instanceof net.minecraft.server.level.ServerPlayer player ? player : null;
        // Attribute reputation before custody death recovery clears restraint state.
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer victim) {
            var victimGateway = new MinecraftPlayerGateway(victim.getServer(), victim.getUUID());
            if (attacker != null) {
                var killerGateway = new MinecraftPlayerGateway(attacker.getServer(), attacker.getUUID());
                runtime.expansionRoleplay().recordFinalDeath(killerGateway, victimGateway);
                // INST-3: the mark is written while the victim's wanted state
                // is still live — a lawful kill reads as lawful.
                runtime.marks().recordKill(killerGateway, victimGateway);
            }
            runtime.custodyRoleplay().recoverAfterDeath(victimGateway);
            // FUN-8: an escort's death breaks the chain anywhere; a prisoner's
            // death voids the ride — custody recovery owns the body.
            String victimUuid = victimGateway.uuid() == null ? "" : victimGateway.uuid().toString();
            runtime.transfers().escortDied(victimUuid);
            runtime.transfers().prisonerDied(victimUuid);
            // A flagged thief dying (hunt resolution) clears the debt flag.
            runtime.storage().onPlayerDeath(victimGateway);
        }
        if (attacker == null) return;
        var gateway = new MinecraftPlayerGateway(attacker.getServer(), attacker.getUUID());
        if (event.getEntity() != attacker) {
            runtime.missionRoleplay().onKill(gateway,
                    net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                            .getKey(event.getEntity().getType()).toString(),
                    event.getEntity().getName().getString(),
                    event.getEntity() instanceof net.minecraft.server.level.ServerPlayer);
        }
        if (com.dwurdy.straja.adapter.in.npc.NpcRoles.isOfficerRole(
                npcRoleOf(runtime, event.getEntity()))) {
            runtime.reputation().recordJailerAssault(gateway,
                    event.getEntity().getStringUUID(), true);
            runtime.fineRoleplay().createJailerAssaultMission(gateway,
                    event.getEntity().getStringUUID(), "KILLED");
            return;
        }
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer victim) {
            var victimGateway = new MinecraftPlayerGateway(victim.getServer(), victim.getUUID());
            runtime.fineRoleplay().suspectKilled(gateway, victimGateway);
        }
    }

    @SubscribeEvent
    public void onUseItem(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null || event.getEntity().level().isClientSide()
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var gateway = new MinecraftPlayerGateway(player.getServer(), player.getUUID());
        if (runtime.custodyRoleplay().actionBlocked(gateway, "item_use")) {
            event.setCanceled(true);
        }
    }

    /**
     * The registry is the source of truth for an entity's Straja role —
     * bound foreign NPCs exist only as records. An unregistered
     * {@link StrajaNpcEntity} falls back to its persisted entity field.
     */
    private static String npcRoleOf(StrajaRuntime runtime, net.minecraft.world.entity.Entity entity) {
        var assignedRole = NpcPresentationRuntime.assignedRoleForHost(entity.getStringUUID());
        if (assignedRole.isPresent()) return assignedRole.get();
        var registration = runtime.npcRegistry().registration(entity.getStringUUID());
        if (registration != null && registration.role() != null
                && !registration.role().isEmpty()) {
            return registration.role();
        }
        return entity instanceof StrajaNpcEntity npc ? npc.getRoleId() : null;
    }
}
