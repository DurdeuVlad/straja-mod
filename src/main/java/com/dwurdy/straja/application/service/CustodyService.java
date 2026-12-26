package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.CustodyRoleplayUseCase;
import com.dwurdy.straja.application.port.out.ItemView;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.Capability;
import com.dwurdy.straja.domain.model.CustodyDeadlineEngine;
import com.dwurdy.straja.domain.model.CustodyState;
import com.dwurdy.straja.domain.model.CustodyStore;
import com.dwurdy.straja.domain.model.CustodyStatus;
import com.dwurdy.straja.domain.model.CustodyTransition;
import com.dwurdy.straja.domain.model.CustodyTransitionEngine;
import com.dwurdy.straja.domain.model.DamageCategory;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.LethalEventResolver;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.PlayerCondition;
import com.dwurdy.straja.domain.model.RecoveryEvent;
import com.dwurdy.straja.domain.model.RestraintStatus;
import com.dwurdy.straja.domain.model.RestraintMode;
import com.dwurdy.straja.domain.model.StateProvider;
import com.dwurdy.straja.domain.model.Tr;
import com.dwurdy.straja.domain.model.TransportStatus;
import com.dwurdy.straja.domain.model.VisionStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.dwurdy.straja.domain.model.Text;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/**
 * Enforcement mechanics: cuff consent flow, surrender, direct cuffs, cuff keys,
 * rope binding, head sack, distance break, non-lethal baton/whip knockout, downed
 * state and release. Ported from the reference runtime; all checks are
 * server-side and every state transition is persisted + audited.
 */
public class CustodyService implements CustodyRoleplayUseCase {
    public static final String CUFFS = "straja:cuffs";
    public static final String CUFF_KEY = "straja:cuff_key";
    public static final String CROWBAR = "straja:crowbar";
    public static final String BOLT_CUTTERS = "straja:bolt_cutters";
    public static final String KEYCHAIN = "straja:keychain";
    public static final String ROPE = "straja:rope";
    public static final String HEAD_SACK = "straja:head_sack";
    public static final String BATON = "straja:baton";
    public static final String WHIP = "straja:whip";

    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;
    private final CustodyMessageProjector messageProjector = new CustodyMessageProjector();
    private java.util.function.BiConsumer<PlayerGateway, PlayerGateway> custodyEscapeHook =
            (actor, target) -> {};
    private java.util.function.BiConsumer<PlayerGateway, PlayerGateway> restraintReleasedHook =
            (actor, target) -> {};
    private BountyService bounties;

    public CustodyService(StrajaContext ctx, PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
    }

    /** #231: the bounty service supplies the downed-or-surrendered rule and
     *  the bounty-escort reason marker on bound records. */
    public void useBounties(BountyService service) { this.bounties = service; }

    public void onCustodyEscape(java.util.function.BiConsumer<PlayerGateway, PlayerGateway> hook) {
        this.custodyEscapeHook = hook == null ? (actor, target) -> {} : hook;
    }

    /**
     * Fired whenever a cuff restraint is removed by any path (manual release,
     * distance break, issuer recovery). M4 uses it for the uncuff boundary
     * rule: inside custody keeps the prisoner, outside marks them fugitive.
     */
    public void onRestraintReleased(java.util.function.BiConsumer<PlayerGateway, PlayerGateway> hook) {
        this.restraintReleasedHook = hook == null ? (actor, target) -> {} : hook;
    }

    /**
     * Fired whenever a cuff record is applied. M4 uses it to mark a cuffed
     * prisoner as ESCORTED so cell-bounds checks stop counting them as
     * escaped while the escort is valid.
     */
    private java.util.function.BiConsumer<PlayerGateway, PlayerGateway> restraintAppliedHook =
            (actor, target) -> {};
    public void onRestraintApplied(java.util.function.BiConsumer<PlayerGateway, PlayerGateway> hook) {
        this.restraintAppliedHook = hook == null ? (actor, target) -> {} : hook;
    }

    /**
     * FUN-8: consulted before a cuff's distance-timeout break — chained
     * transfer prisoners break only inside declared risk zones. Default
     * allows every break (pre-FUN-8 semantics).
     */
    private java.util.function.Function<String, Boolean> transferBreakGate = uuid -> true;
    public void useTransferBreakGate(java.util.function.Function<String, Boolean> gate) {
        this.transferBreakGate = gate == null ? uuid -> true : gate;
    }

    private long now() { return ctx.clock().nowMillis(); }
    private CustodyStore store() { return ctx.custody().read(); }

    private static String key(PlayerGateway p) {
        String uuid = p.uuid() == null ? "" : p.uuid().toString();
        return !uuid.isEmpty() ? uuid : PlayerService.canon(p.name());
    }

    private static boolean matches(PlayerGateway p, String uuid, String name) {
        return PlayerService.identityMatches(p, uuid, name);
    }

    private PlayerGateway findStored(String uuid, String name) {
        for (var p : ctx.server().onlinePlayers()) {
            if (matches(p, uuid, name)) return p;
        }
        return null;
    }

    private record CarrySnapshot(String targetKey, String targetUuid,
                                 String targetName, String carrierId) {}

    private void notify(String uuid, String name, String text) {
        var p = findStored(uuid, name);
        if (p != null) p.tell(text);
    }

    // ------------------------------------------------------------ queries

    public boolean isCuffed(PlayerGateway p) { return store().cuffed.containsKey(key(p)); }

    /**
     * M4 escort query: returns the escorting officer when the target is
     * cuffed and the issuer is online, same dimension, and within
     * {@code radius}. Null otherwise — a cuffed player whose officer walked
     * away is not "under escort" for gate bypass or hunt suspension.
     */
    public PlayerGateway escortOfficerWithin(PlayerGateway target, double radius) {
        if (target == null) return null;
        var record = store().cuffed.get(key(target));
        if (record == null) return null;
        var issuer = findStored(record.issuerUuid, record.issuer);
        if (issuer == null || !issuer.dimension().equals(target.dimension())) return null;
        double dx = target.x() - issuer.x();
        double dy = target.y() - issuer.y();
        double dz = target.z() - issuer.z();
        return dx * dx + dy * dy + dz * dz <= radius * radius ? issuer : null;
    }

    public boolean isBound(PlayerGateway p) { return store().bound.containsKey(key(p)); }
    public boolean isDowned(PlayerGateway p) { return store().downed.containsKey(key(p)); }
    public boolean hasHeadSack(PlayerGateway p) { return store().headSacks.containsKey(key(p)); }

    /**
     * Builds the server-authoritative visual projection used by the client.
     * The projection deliberately contains no permissions or gameplay
     * controls: it only tells the renderer which visual has precedence.
     */
    @Override
    public List<VisualState> visualStates() {
        var store = store();
        importLegacyProjections(store);
        var result = new java.util.LinkedHashMap<String, VisualState>();
        for (var player : ctx.server().onlinePlayers()) {
            if (player == null || player.uuid() == null) continue;
            var state = store.states.get(key(player));
            result.put(key(player), new VisualState(player.uuid(), visualMode(state), restraintVisual(state),
                    state != null && state.vision == VisionStatus.BLINDFOLDED));
        }
        return List.copyOf(result.values());
    }

    private static RestraintVisual restraintVisual(CustodyState state) {
        if (state == null || state.restraint == null) return RestraintVisual.NONE;
        return switch (state.restraint) {
            case ROPE_BOUND -> RestraintVisual.ROPE;
            case CUFFED -> RestraintVisual.CUFFS;
            case NONE -> RestraintVisual.NONE;
        };
    }

    private static VisualMode visualMode(CustodyState state) {
        if (state == null) return VisualMode.NORMAL;
        if (state.custody == CustodyStatus.JAILED
                || state.restraint != RestraintStatus.NONE
                || state.condition == PlayerCondition.CONSCIOUS_RESTRAINED
                || state.condition == PlayerCondition.UNCONSCIOUS_CUSTODY) {
            return VisualMode.RESTRAINED;
        }
        if (state.transport == TransportStatus.CARRIED) return VisualMode.CARRIED;
        if (state.condition == PlayerCondition.DOWNED
                || state.condition == PlayerCondition.RESUSCITATING) {
            return VisualMode.FAINT;
        }
        return VisualMode.NORMAL;
    }

    public CustodyStore.DownedRecord downedRecord(PlayerGateway p) { return store().downed.get(key(p)); }

    /** Read-only projection of the custody actions this player can take right now. */
    public List<AvailableAction> availableActions(PlayerGateway player) {
        var store = store();
        var actions = new ArrayList<AvailableAction>();
        String playerKey = key(player);
        for (var request : store.cuffRequests.values()) {
            if (request == null || request.expiresAt <= now()
                    || request.id == null || request.id.isEmpty()
                    || !matches(player, request.targetUuid, request.target)) continue;
            actions.add(new AvailableAction(Action.ACCEPT_REQUEST, request.id));
            actions.add(new AvailableAction(Action.REFUSE_REQUEST, request.id));
        }
        if (store.headSacks.containsKey(playerKey) && !store.downed.containsKey(playerKey)) {
            actions.add(new AvailableAction(Action.REMOVE_HEAD_SACK, ""));
        }
        var downed = store.downed.get(playerKey);
        if (downed != null && now() >= downed.wakesAt) {
            actions.add(new AvailableAction(Action.WAKE_DOWNED, ""));
        }
        if (canIssueCuffs(player)) {
            actions.add(new AvailableAction(Action.GIVE_CUFFS, ""));
        }
        if (!"NONE".equals(releaseToolKind(player.mainHand()))) {
            var emitted = new java.util.HashSet<String>();
            for (var record : store.cuffed.values()) {
                if (record != null) {
                    addReleaseTarget(actions, emitted, record.targetUuid, record.target, player);
                }
            }
            for (var record : store.bound.values()) {
                if (record != null) {
                    addReleaseTarget(actions, emitted, record.targetUuid, record.target, player);
                }
            }
        }
        return List.copyOf(actions);
    }

    private void addReleaseTarget(List<AvailableAction> actions, java.util.Set<String> emitted,
                                  String targetUuid, String targetName, PlayerGateway actor) {
        var target = findStored(targetUuid, targetName);
        if (target == null || target.uuid() == null) return;
        String id = target.uuid().toString();
        if (id.equals(uuidOf(actor)) || !emitted.add(id)) return;
        actions.add(new AvailableAction(Action.RELEASE_TARGET, id));
    }

    private static boolean hasItem(PlayerGateway p, String itemId) {
        return p.inventory().contains(itemId);
    }

    /** Removes one unit of {@code itemId} anywhere in the inventory. */
    private static boolean consumeOne(PlayerGateway p, String itemId) {
        var inv = p.inventory();
        for (int i = 0; i < inv.slots(); i++) {
            var stack = inv.stackAt(i);
            if (!stack.isEmpty() && itemId.equals(stack.id())) {
                return !inv.extract(i, 1).isEmpty();
            }
        }
        return false;
    }

    /** Removes one unit of the current main-hand stack; returns its id. */
    private static String consumeMainHand(PlayerGateway p) {
        var held = p.mainHand();
        if (held.isEmpty()) return "";
        var taken = p.inventory().extract(p.selectedSlot(), 1);
        return taken.isEmpty() ? "" : held.id();
    }

    /**
     * Active-roster member at enforcement rank (Străjer+). Deliberately
     * duty-independent: the capability matrix grants USE_CUFFS/USE_BATON by
     * rank, mirroring the reference — on-duty status is a separate concept
     * (see FineService.onDutyGuard).
     */
    private boolean enforcementGuard(PlayerGateway p) {
        if (p == null) return false;
        var state = players.state(p.uuid());
        return !state.suspended && !state.fired && !state.resigned && !state.resignationPending
                && state.rank >= Rank.GUARD.level();
    }

    /** Cuffs may be issued by an active guard or the configured commissioner. */
    private boolean canIssueCuffs(PlayerGateway p) {
        return p != null && (players.isCommissioner(p) || enforcementGuard(p));
    }

    /** Reference policy: guards may not cuff fellow guards without lt+/commissioner. */
    private record Policy(boolean ok, String reason) {}
    private static boolean sameIdentity(PlayerGateway first, PlayerGateway second) {
        if (first == null || second == null) return false;
        if (first.uuid() != null && second.uuid() != null) {
            return first.uuid().equals(second.uuid());
        }
        return PlayerService.canon(first.name()).equals(PlayerService.canon(second.name()));
    }

    private Policy cuffTargetPolicy(PlayerGateway issuer, PlayerGateway target) {
        if (target == null || sameIdentity(issuer, target)) {
            return new Policy(false, "self_target");
        }
        var targetState = players.state(target.uuid());
        var issuerState = players.state(issuer.uuid());
        if (targetState.rank >= Rank.TRAINEE.level()
                && !players.isCommissioner(issuer)
                && issuerState.rank < Rank.LIEUTENANT.level()) {
            return new Policy(false, "guard_target_policy");
        }
        return new Policy(true, "");
    }

    private void policyDeny(PlayerGateway issuer, Policy policy) {
        boolean self = "self_target".equals(policy.reason());
        issuer.refuse(self ? "straja.custody.policy_self" : "straja.custody.policy_guard",
                self ? "straja.remedy.fix_retry" : "straja.remedy.ask_commissioner");
    }

    // ------------------------------------------------------------ requests

    private void pruneRequests(CustodyStore store) {
        store.cuffRequests.values().removeIf(r -> r.expiresAt <= now());
    }

    private boolean hasPendingFor(CustodyStore store, String targetKey) {
        return store.cuffRequests.values().stream().anyMatch(r -> r.targetKey.equals(targetKey));
    }

    public boolean requestCuffs(PlayerGateway issuer, PlayerGateway target) {
        if (!canIssueCuffs(issuer)) {
            issuer.refuse("straja.custody.cuffs_rank", "straja.remedy.instructor");
            return false;
        }
        if (!hasItem(issuer, CUFFS)) {
            issuer.refuse("straja.custody.no_cuffs_request", "straja.remedy.jailer");
            return false;
        }
        return issueRequest(issuer, target, "CUFF", AuditActions.CUFF_REQUEST);
    }

    public boolean requestSurrender(PlayerGateway issuer, PlayerGateway target) {
        if (!canIssueCuffs(issuer)) {
            issuer.refuse("straja.custody.surrender_rank", "straja.remedy.instructor");
            return false;
        }
        if (!hasItem(issuer, CUFFS)) {
            issuer.refuse("straja.custody.no_cuffs_surrender", "straja.remedy.jailer");
            return false;
        }
        return issueRequest(issuer, target, "SURRENDER", AuditActions.SURRENDER_REQUEST);
    }

    private boolean issueRequest(PlayerGateway issuer, PlayerGateway target, String kind, String auditAction) {
        var policy = cuffTargetPolicy(issuer, target);
        var store = store();
        if (!policy.ok()) {
            policyDeny(issuer, policy);
            audit.record(auditAction, issuer.name(), uuidOf(issuer),
                    target == null ? "" : target.name(), uuidOrEmpty(target), AuditResults.REFUSED, policy.reason());
            return false;
        }
        String targetKey = key(target);
        if (store.cuffed.containsKey(targetKey)) {
            issuer.refuse("straja.custody.already_cuffed", "straja.remedy.retry", target.name());
            return false;
        }
        if (store.bound.containsKey(targetKey)) {
            issuer.refuse("straja.custody.already_bound", "straja.remedy.retry", target.name());
            return false;
        }
        pruneRequests(store);
        if (hasPendingFor(store, targetKey)) {
            issuer.refuse("straja.custody.request_pending", "straja.remedy.wait");
            return false;
        }
        var request = new CustodyStore.CuffRequest();
        request.id = ("SURRENDER".equals(kind) ? "S" : "C") + store.nextRequestId++;
        request.kind = kind;
        request.issuer = issuer.name();
        request.issuerUuid = uuidOf(issuer);
        request.target = target.name();
        request.targetUuid = uuidOrEmpty(target);
        request.targetKey = targetKey;
        request.issuerRank = players.state(issuer.uuid()).rank;
        request.issuerCapability = "useCuffs";
        request.createdAt = now();
        long timeoutSec = "SURRENDER".equals(kind)
                ? Math.max(5, ctx.policies().surrenderTimeoutSeconds)
                : Math.max(10, ctx.policies().cuffRequestTimeoutSeconds);
        request.expiresAt = now() + timeoutSec * 1000;
        store.cuffRequests.put(request.id, request);
        ctx.custody().write(store);
        long linkTtl = Math.max(0, request.expiresAt - now());
        var links = List.of(
                new PlayerGateway.ActionLink(Tr.t("Accept"), "custody-accept:" + request.id, linkTtl),
                new PlayerGateway.ActionLink(Tr.t("Refuse"), "custody-refuse:" + request.id, linkTtl));
        if ("SURRENDER".equals(kind)) {
            target.tellAction("straja.custody.request_surrender", links,
                    issuer.name(), request.id);
            issuer.tell(Tr.t("The surrender request was sent to %s.", target.name()));
        } else {
            target.tellAction("straja.custody.request_cuffs", links,
                    issuer.name(), request.id);
            issuer.tell(Tr.t("The cuff request was sent to %s. Wait for them to accept or refuse.",
                    target.name()));
        }
        audit.record(auditAction, issuer.name(), request.issuerUuid,
                target.name(), request.targetUuid, AuditResults.SUCCESS,
                ("SURRENDER".equals(kind) ? "knockout_consent_requested" : "consent_requested")
                        + " requestId=" + request.id);
        return true;
    }

    private CustodyStore.CuffRequest findRequest(CustodyStore store, PlayerGateway player, String requestedId) {
        String id = requestedId == null ? "" : requestedId.trim().toUpperCase(java.util.Locale.ROOT);
        var request = store.cuffRequests.get(id);
        if (request == null || !matches(player, request.targetUuid, request.target)) return null;
        return request;
    }

    /**
     * Reserved issuer identity for institutional restraints — the patrol
     * officer's cuffs are backed by the institution itself, not a player's
     * rank. Deliberately not a parseable UUID: it can never collide with a
     * player identity and {@code findStored} resolves it to null through the
     * uuid path, so no online player is ever mistaken for the issuer.
     */
    public static final String SYSTEM_CUFF_ISSUER = "straja:system";

    /**
     * Persisted issuer authority: the UUID must be present, parseable, and still
     * belong to an enforcement-capable member (commissioner or active Străjer+).
     * Institutional restraints carry the system sentinel instead — the
     * institution's authority never decays.
     */
    private boolean issuerEligible(String issuer, String issuerUuid) {
        if (SYSTEM_CUFF_ISSUER.equals(issuerUuid)) return true;
        if (issuerUuid == null || issuerUuid.isBlank()) return false;
        UUID uuid;
        try {
            uuid = UUID.fromString(issuerUuid);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (players.isCommissioner(issuer, uuid)) return true;
        var state = players.state(uuid);
        return !state.suspended && !state.fired && !state.resigned && !state.resignationPending
                && state.rank >= Rank.GUARD.level();
    }

    /** Criminal restraint provenance needs a stable actor identity, not police rank. */
    private static boolean validRestraintIdentity(String issuer, String issuerUuid) {
        if (blank(issuer) || blank(issuerUuid)) return false;
        try {
            UUID.fromString(issuerUuid);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /** Re-checks persisted issuer authority when a request is accepted offline. */
    private boolean storedIssuerEligible(CustodyStore.CuffRequest request) {
        return issuerEligible(request.issuer, request.issuerUuid);
    }

    public boolean accept(PlayerGateway player, String requestId) {
        var store = store();
        pruneRequests(store);
        var request = findRequest(store, player, requestId);
        if (request == null) {
            player.refuse("straja.custody.request_stale", "straja.remedy.retry");
            return false;
        }
        if ("SURRENDER".equals(request.kind)) {
            return acceptSurrender(player, store, request);
        }
        var issuer = findStored(request.issuerUuid, request.issuer);
        boolean issuerEligible = issuer != null
                ? canIssueCuffs(issuer) && hasItem(issuer, CUFFS)
                : storedIssuerEligible(request);
        if (!issuerEligible) {
            store.cuffRequests.remove(request.id);
            ctx.custody().write(store);
            player.refuse("straja.custody.cuff_invalid", "straja.remedy.retry");
            if (issuer != null) issuer.refuse("straja.custody.cuff_cancelled", "straja.remedy.retry");
            audit.record(AuditActions.CUFF_ACCEPT, issuer != null ? issuer.name() : player.name(),
                    issuer != null ? uuidOf(issuer) : uuidOf(player),
                    player.name(), uuidOf(player), AuditResults.REFUSED, "issuer_no_longer_eligible requestId=" + request.id);
            return false;
        }
        if (store.cuffed.containsKey(key(player))) {
            store.cuffRequests.remove(request.id);
            ctx.custody().write(store);
            player.refuse("straja.custody.self_cuffed", "straja.remedy.retry");
            return false;
        }
        if (!applyRecord(store, player, request.issuer, request.issuerUuid, "accepted")) {
            player.refuse("straja.custody.cuff_state", "straja.remedy.retry");
            return false;
        }
        store.cuffRequests.remove(request.id);
        ctx.custody().write(store);
        applyCuffSlowness(player);
        boolean keyDelivered = grantCuffKey(issuer, request);
        player.tell(Tr.t("You accepted. You are handcuffed and slowed down. The guard received the key."));
        if (!keyDelivered) player.tell(Tr.t("The guard is offline; the key will be delivered when they return."));
        if (issuer != null) issuer.tell(Tr.t("%s accepted the handcuffs.", player.name()));
        audit.record(AuditActions.CUFF_ACCEPT, request.issuer, request.issuerUuid,
                player.name(), uuidOf(player), AuditResults.SUCCESS, "accepted requestId=" + request.id);
        return true;
    }

    private boolean acceptSurrender(PlayerGateway player, CustodyStore store, CustodyStore.CuffRequest request) {
        var issuer = findStored(request.issuerUuid, request.issuer);
        if (issuer == null || !canIssueCuffs(issuer) || !hasItem(issuer, CUFFS)) {
            store.cuffRequests.remove(request.id);
            ctx.custody().write(store);
            player.refuse("straja.custody.surrender_invalid", "straja.remedy.retry");
            if (issuer != null) issuer.refuse("straja.custody.surrender_expired", "straja.remedy.duty");
            return false;
        }
        var result = applyCuffsDirect(issuer, player, "baton_surrender");
        if (!result.ok()) {
            store.cuffRequests.remove(request.id);
            ctx.custody().write(store);
            return false;
        }
        resolveDowned(player, "CUFFED");
        audit.record(AuditActions.SURRENDER_ACCEPT, player.name(), uuidOf(player),
                player.name(), uuidOf(player), AuditResults.SUCCESS,
                "accepted requestId=" + request.id + " issuer=" + request.issuer);
        return true;
    }

    public boolean refuse(PlayerGateway player, String requestId) {
        var store = store();
        pruneRequests(store);
        var request = findRequest(store, player, requestId);
        if (request == null) {
            player.refuse("straja.custody.request_stale", "straja.remedy.retry");
            return false;
        }
        store.cuffRequests.remove(request.id);
        if (!"SURRENDER".equals(request.kind)) {
            ctx.custody().write(store);
            notify(request.issuerUuid, request.issuer, Tr.t("%s resisted and refused the handcuffs.",
                    Text.STRAJA_PREFIX + player.name()));
            player.tell(Tr.t("You refused the handcuffs."));
            return true;
        }
        ctx.custody().write(store);
        var issuer = findStored(request.issuerUuid, request.issuer);
        if (issuer != null) issuer.tell(Tr.t("%s refused to surrender and is still unconscious.", player.name()));
        startDowned(player, issuer != null ? issuer : player, "surrender_refused");
        player.tell(Tr.t("You refused to surrender. You passed out and will recover after the cooldown."));
        audit.record(AuditActions.SURRENDER_REFUSE, player.name(), uuidOf(player),
                request.issuer, request.issuerUuid, AuditResults.SUCCESS,
                "target_refused_and_unconscious requestId=" + request.id);
        return true;
    }

    // ------------------------------------------------------------ cuffs

    /** Applies cuffs without consent (post-surrender/knockout path). */
    public record ApplyResult(boolean ok, String reason) {}

    public ApplyResult applyCuffsDirect(PlayerGateway issuer, PlayerGateway target, String reason) {
        if (!canIssueCuffs(issuer)) {
            return new ApplyResult(false, "issuer_not_active_guard");
        }
        if (!hasItem(issuer, CUFFS)) {
            issuer.refuse("straja.custody.no_cuffs_apply", "straja.remedy.jailer");
            return new ApplyResult(false, "no_cuffs_available");
        }
        var policy = cuffTargetPolicy(issuer, target);
        if (!policy.ok()) {
            policyDeny(issuer, policy);
            audit.record(AuditActions.CUFF_APPLY, issuer.name(), uuidOf(issuer),
                    target.name(), uuidOf(target), AuditResults.REFUSED, policy.reason());
            return new ApplyResult(false, policy.reason());
        }
        var store = store();
        if (store.cuffed.containsKey(key(target))) {
            issuer.refuse("straja.custody.already_cuffed", "straja.remedy.retry", target.name());
            return new ApplyResult(true, "already_cuffed");
        }
        if (!applyRecord(store, target, issuer.name(), uuidOf(issuer),
                reason == null ? "direct" : reason)) {
            return new ApplyResult(false, "canonical_state_invalid");
        }
        store.cuffRequests.values().removeIf(r -> matches(target, r.targetUuid, r.target));
        ctx.custody().write(store);
        applyCuffSlowness(target);
        boolean keyDelivered = grantCuffKey(issuer, null);
        boolean surrendered = "baton_surrender".equals(reason);
        target.tell(surrendered
                ? Tr.t("You surrendered. You are handcuffed and slowed down.")
                : Tr.t("The baton knocked you down. You are handcuffed and slowed down."));
        if (!keyDelivered) target.tell(Tr.t("The guard has no space; the key will be delivered when their inventory allows."));
        issuer.tell(target.name() + (surrendered ? Tr.t(" surrendered and was handcuffed.") : Tr.t(" was handcuffed automatically."))
                + (keyDelivered ? "" : Tr.t(" The key is on hold until there is inventory space.")));
        audit.record(AuditActions.CUFF_APPLY, issuer.name(), uuidOf(issuer),
                target.name(), uuidOf(target), AuditResults.SUCCESS, reason == null ? "direct" : reason);
        return new ApplyResult(true, "");
    }

    /**
     * Institutional restraint: the institution's cuffs need no on-duty issuer
     * or cuff item — a patrol officer restrains by authority. Mirrors
     * {@link #applyCuffsDirect} minus the issuer requirements; the canonical
     * transition engine still validates the state change.
     */
    public ApplyResult applyCuffsSystem(PlayerGateway target, String reason) {
        if (target == null) return new ApplyResult(false, "no_target");
        var store = store();
        if (store.cuffed.containsKey(key(target))) {
            return new ApplyResult(true, "already_cuffed");
        }
        String appliedReason = reason == null ? "institutional" : reason;
        if (!applyRecord(store, target, "Straja", SYSTEM_CUFF_ISSUER, appliedReason)) {
            return new ApplyResult(false, "canonical_state_invalid");
        }
        store.cuffRequests.values().removeIf(r -> matches(target, r.targetUuid, r.target));
        ctx.custody().write(store);
        applyCuffSlowness(target);
        target.tell(Tr.t("The institution's force handcuffed you."));
        audit.record(AuditActions.CUFF_APPLY, "Straja", "", target.name(), uuidOf(target),
                AuditResults.SUCCESS, appliedReason);
        return new ApplyResult(true, "");
    }

    private boolean applyRecord(CustodyStore store, PlayerGateway target,
                                String issuerName, String issuerUuid, String reason) {
        String targetKey = key(target);
        CustodyState canonical = store.states.get(targetKey);
        if (canonical == null) {
            var legacyDowned = store.downed.get(targetKey);
            canonical = legacyDowned == null
                    ? newCanonicalState(target)
                    : canonicalFromLegacyDowned(targetKey, legacyDowned);
        }
        if (canonical.condition == PlayerCondition.RESUSCITATING) {
            var rescuer = findStored(canonical.resuscitatorId, "");
            if (!interruptResuscitation(store, canonical, target, rescuer, "restraint_applied")) {
                return false;
            }
        }
        long at = now();
        var canonicalResult = CustodyTransitionEngine.apply(canonical,
                new CustodyTransition("rp007:cuffs:" + targetKey + ":" + at,
                        CustodyTransition.Action.APPLY_CUFFS, at,
                        issuerUuid == null || issuerUuid.isBlank() ? issuerName : issuerUuid,
                        "", "", StateProvider.NATIVE,
                        reason == null ? "direct" : reason, 0),
                ctx.policies());
        if (!canonicalResult.ok() && !canonicalResult.idempotent()) return false;
        store.states.put(targetKey, canonical);
        canonical.restraintMode = RestraintMode.ESCORT;
        var record = new CustodyStore.CuffRecord();
        record.target = target.name();
        record.targetUuid = uuidOf(target);
        record.issuer = issuerName;
        record.issuerUuid = issuerUuid;
        record.cuffedAt = now();
        record.maxDistance = Math.max(8, ctx.policies().cuffBreakDistance);
        record.reason = reason;
        record.originalSelectedSlot = target.selectedSlot();
        hideCuffedHand(target, record);
        store.cuffed.put(targetKey, record);
        if (canonical.condition != PlayerCondition.DOWNED) store.downed.remove(targetKey);
        restraintAppliedHook.accept(findStored(issuerUuid, issuerName), target);
        return true;
    }

    /** Moves the cuffed player's held stack into the record; restored on release. */
    private void hideCuffedHand(PlayerGateway target, CustodyStore.CuffRecord record) {
        if (!ctx.policies().hideHeldItemWhenPossible) return;
        int slot = target.selectedSlot();
        if (slot < 0) return;
        var stack = target.inventory().stackAt(slot);
        if (stack.isEmpty()) return;
        if (record.hiddenItemId == null || record.hiddenItemId.isEmpty()) {
            var taken = target.inventory().extract(slot, stack.count());
            if (taken.isEmpty()) return;
            record.hiddenItemId = taken.id();
            record.hiddenItemCount = taken.count();
            record.hiddenItemData = taken.customData();
            record.originalSelectedSlot = slot;
        }
    }

    private void restoreCuffedHand(CustodyStore store, PlayerGateway target,
                                   CustodyStore.CuffRecord record) {
        if (record.hiddenItemId == null || record.hiddenItemId.isEmpty()) return;
        var spec = new ItemSpec(record.hiddenItemId, record.hiddenItemCount,
                record.hiddenItemData == null ? java.util.Map.of() : record.hiddenItemData,
                record.hiddenItemName == null || record.hiddenItemName.isEmpty() ? null : record.hiddenItemName);
        if (!target.giveVerified(spec)) {
            // Inventory full: keep the item persisted so it is never lost.
            var pending = new CustodyStore.PendingItem();
            pending.itemId = record.hiddenItemId;
            pending.count = record.hiddenItemCount;
            pending.data = record.hiddenItemData;
            pending.name = record.hiddenItemName;
            store.pendingItems.computeIfAbsent(key(target), k -> new ArrayList<>()).add(pending);
            target.refuse("straja.custody.hand_full", "straja.remedy.wait");
        }
        record.hiddenItemId = "";
        record.hiddenItemCount = 0;
        record.hiddenItemData = new java.util.LinkedHashMap<>();
        record.hiddenItemName = "";
    }

    private boolean grantCuffKey(PlayerGateway holder, CustodyStore.CuffRequest request) {
        if (holder != null && holder.isOnline()) {
            if (holder.giveVerified(ItemSpec.of(CUFF_KEY, 1))) {
                holder.tell(Tr.t("You received a Cuff Key. Hold it and right-click the handcuffed person to free them."));
                return true;
            }
        }
        String holderKey = holder != null ? key(holder)
                : (request != null && !request.issuerUuid.isEmpty() ? request.issuerUuid : "");
        if (holderKey.isEmpty()) return false;
        var store = store();
        store.pendingKeys.merge(holderKey, 1, Integer::sum);
        ctx.custody().write(store);
        return false;
    }

    /** Delivers queued cuff keys; call on player login and inventory-free moments. */
    public void deliverPendingKeys(PlayerGateway player) {
        var store = store();
        Integer count = store.pendingKeys.get(key(player));
        if (count == null || count <= 0) return;
        int delivered = 0;
        while (delivered < count && player.giveVerified(ItemSpec.of(CUFF_KEY, 1))) delivered++;
        if (delivered <= 0) return;
        int remaining = count - delivered;
        if (remaining <= 0) store.pendingKeys.remove(key(player));
        else store.pendingKeys.put(key(player), remaining);
        ctx.custody().write(store);
        player.tell(Tr.t("You received %s Cuff Key(s) that were on hold.", delivered));
    }

    /** Delivers items withheld at cuff release; call on login and from tick. */
    public void deliverPendingItems(PlayerGateway player) {
        var store = store();
        if (deliverPendingItems(store, player)) ctx.custody().write(store);
    }

    private boolean deliverPendingItems(CustodyStore store, PlayerGateway player) {
        var items = store.pendingItems.get(key(player));
        if (items == null || items.isEmpty()) return false;
        boolean changed = false;
        int delivered = 0;
        var iterator = items.iterator();
        while (iterator.hasNext()) {
            var item = iterator.next();
            if (item == null || blank(item.itemId) || item.count <= 0) {
                iterator.remove();
                changed = true;
                audit.record(AuditActions.CUSTODY_RECOVERY, null, null,
                        player.name(), uuidOf(player), AuditResults.SUCCESS, "malformed_pending_item");
                continue;
            }
            var spec = new ItemSpec(item.itemId, item.count,
                    item.data == null ? java.util.Map.of() : item.data,
                    item.name == null || item.name.isEmpty() ? null : item.name);
            if (!player.giveVerified(spec)) break;
            iterator.remove();
            delivered++;
        }
        if (items.isEmpty()) store.pendingItems.remove(key(player));
        if (delivered > 0) {
            player.tell(Tr.t("You got back %s item(s) held while you were handcuffed.", delivered));
            return true;
        }
        return changed;
    }

    // ------------------------------------------------------------ recovery

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private CustodyState newCanonicalState(PlayerGateway target) {
        var state = new CustodyState();
        state.playerId = key(target);
        state.playerUuid = uuidOf(target);
        state.playerName = target.name();
        return state;
    }

    /** Builds a canonical state from an older RP-007 downed projection. */
    private CustodyState canonicalFromLegacyDowned(String playerKey,
                                                    CustodyStore.DownedRecord record) {
        var state = new CustodyState();
        state.playerId = playerKey;
        state.playerUuid = record.targetUuid == null ? "" : record.targetUuid;
        state.playerName = record.target == null ? "" : record.target;
        state.condition = PlayerCondition.DOWNED;
        state.custody = CustodyStatus.FREE;
        state.transport = TransportStatus.NONE;
        state.restraint = RestraintStatus.NONE;
        state.restraintMode = RestraintMode.ESCORT;
        state.vision = VisionStatus.NORMAL;
        state.provider = StateProvider.MIGRATION;
        state.source = record.source == null ? "rp-007" : record.source;
        state.sourceUuid = record.sourceUuid == null ? "" : record.sourceUuid;
        state.enteredAt = record.startedAt > 0 ? record.startedAt : now();
        state.downedDeadlineAt = record.wakesAt;
        state.transitionId = "legacy:downed:" + playerKey + ":" + record.startedAt;
        return state;
    }

    /** Builds a canonical state from an older RP-007 restraint projection. */
    private CustodyState canonicalFromLegacyCuff(String playerKey,
                                                  CustodyStore.CuffRecord record,
                                                  CustodyStore.DownedRecord downed) {
        var state = new CustodyState();
        state.playerId = playerKey;
        state.playerUuid = record.targetUuid == null ? "" : record.targetUuid;
        state.playerName = record.target == null ? "" : record.target;
        state.condition = downed == null
                ? PlayerCondition.CONSCIOUS_RESTRAINED : PlayerCondition.UNCONSCIOUS_CUSTODY;
        state.custody = CustodyStatus.ARRESTED;
        state.transport = TransportStatus.NONE;
        state.restraint = RestraintStatus.CUFFED;
        state.vision = VisionStatus.NORMAL;
        state.provider = StateProvider.MIGRATION;
        state.source = "rp-007:cuffs";
        state.sourceUuid = record.issuerUuid == null ? "" : record.issuerUuid;
        state.enteredAt = record.cuffedAt > 0 ? record.cuffedAt : now();
        state.restraintActorId = record.issuerUuid == null ? record.issuer : record.issuerUuid;
        state.custodyActorId = state.restraintActorId;
        state.jailDeliveryDeadlineAt = deadlineAt(state.enteredAt,
                ctx.policies().jailDeliveryDeadlineSeconds);
        if (downed != null) {
            state.unconsciousCustodyDeadlineAt = deadlineAt(state.enteredAt,
                    ctx.policies().unconsciousCustodyDurationSeconds);
        }
        state.transitionId = "legacy:cuffs:" + playerKey + ":" + record.cuffedAt;
        return state;
    }

    /** Imports old projections once; new flows write canonical state directly. */
    private boolean importLegacyProjections(CustodyStore store) {
        store.ensureStates();
        boolean changed = false;
        for (var entry : new ArrayList<>(store.downed.entrySet())) {
            if (store.states.containsKey(entry.getKey()) || malformedDowned(entry.getValue())) continue;
            store.states.put(entry.getKey(), canonicalFromLegacyDowned(entry.getKey(), entry.getValue()));
            changed = true;
        }
        for (var entry : new ArrayList<>(store.cuffed.entrySet())) {
            var record = entry.getValue();
            if (record == null || (blank(record.targetUuid) && blank(record.target))) continue;
            if (!store.states.containsKey(entry.getKey())) {
                store.states.put(entry.getKey(), canonicalFromLegacyCuff(
                        entry.getKey(), record, store.downed.get(entry.getKey())));
                changed = true;
            }
        }
        for (var entry : new ArrayList<>(store.bound.entrySet())) {
            var record = entry.getValue();
            if (store.states.containsKey(entry.getKey())
                    || record == null || (blank(record.targetUuid) && blank(record.target))) continue;
            var state = newCanonicalStateForLegacy(entry.getKey(), record.targetUuid, record.target);
            state.condition = PlayerCondition.CONSCIOUS_RESTRAINED;
            state.custody = CustodyStatus.HOSTAGE;
            state.restraint = RestraintStatus.ROPE_BOUND;
            state.provider = StateProvider.MIGRATION;
            state.source = "rp-007:rope";
            state.sourceUuid = record.issuerUuid == null ? "" : record.issuerUuid;
            state.enteredAt = record.boundAt > 0 ? record.boundAt : now();
            state.restraintActorId = record.issuerUuid == null ? record.issuer : record.issuerUuid;
            state.custodyActorId = state.restraintActorId;
            state.transitionId = "legacy:rope:" + entry.getKey() + ":" + record.boundAt;
            store.states.put(entry.getKey(), state);
            changed = true;
        }
        for (var entry : new ArrayList<>(store.headSacks.entrySet())) {
            var record = entry.getValue();
            var state = store.states.get(entry.getKey());
            if (record == null || state == null || state.restraint == RestraintStatus.NONE
                    || !validRestraintIdentity(record.issuer, record.issuerUuid)) continue;
            if (state.vision != VisionStatus.BLINDFOLDED) {
                state.vision = VisionStatus.BLINDFOLDED;
                state.transitionId = "legacy:sack:" + entry.getKey() + ":" + record.appliedAt;
                state.enteredAt = Math.max(state.enteredAt, record.appliedAt);
                changed = true;
            }
        }
        return changed;
    }

    private CustodyState newCanonicalStateForLegacy(String playerKey, String targetUuid,
                                                      String targetName) {
        var state = new CustodyState();
        state.playerId = playerKey;
        state.playerUuid = targetUuid == null ? "" : targetUuid;
        state.playerName = targetName == null ? "" : targetName;
        state.transport = TransportStatus.NONE;
        state.restraint = RestraintStatus.NONE;
        state.custody = CustodyStatus.FREE;
        state.vision = VisionStatus.NORMAL;
        return state;
    }

    private long deadlineAt(long at, int seconds) {
        long duration = Math.max(1, seconds) * 1000L;
        return Long.MAX_VALUE - at < duration ? Long.MAX_VALUE : at + duration;
    }

    private Map<String, CarrySnapshot> carriedSnapshots(CustodyStore store) {
        importLegacyProjections(store);
        var result = new java.util.LinkedHashMap<String, CarrySnapshot>();
        for (var entry : store.states.entrySet()) {
            var state = entry.getValue();
            if (state != null && state.transport == TransportStatus.CARRIED) {
                result.put(entry.getKey(), new CarrySnapshot(entry.getKey(),
                        state.playerUuid, state.playerName, state.carrierId));
            }
        }
        return result;
    }

    /** Applies the canonical STOP_CARRY transition without touching entities. */
    private boolean stopCarriedState(CustodyStore store, CustodyState state,
                                     String actorId, String reason) {
        long at = now();
        var result = CustodyTransitionEngine.apply(state,
                new CustodyTransition("carry:stop:" + state.playerId + ":" + at + ":"
                        + (reason == null ? "recovery" : reason),
                        CustodyTransition.Action.STOP_CARRY, at,
                        actorId == null || actorId.isBlank() ? "system" : actorId,
                        "", "", StateProvider.SYSTEM,
                        reason == null ? "recovery" : reason, 0),
                ctx.policies());
        return result.ok() && !result.idempotent();
    }

    private boolean stopAllCarried(CustodyStore store, String reason) {
        boolean changed = false;
        for (var entry : new ArrayList<>(store.states.entrySet())) {
            var state = entry.getValue();
            if (state == null || state.transport != TransportStatus.CARRIED) continue;
            var target = findStored(state.playerUuid, state.playerName);
            if (target != null) target.stopRiding();
            if (stopCarriedState(store, state, "system", reason)) {
                audit.record(AuditActions.CARRY_RECOVERY, "system", "",
                        state.playerName, state.playerUuid, AuditResults.SUCCESS, reason);
                changed = true;
            }
        }
        return changed;
    }

    private boolean stopCarriesInvolving(CustodyStore store, PlayerGateway player, String reason) {
        if (player == null) return false;
        String playerKey = key(player);
        String playerUuid = uuidOf(player);
        boolean changed = false;
        for (var entry : new ArrayList<>(store.states.entrySet())) {
            var state = entry.getValue();
            if (state == null || state.transport != TransportStatus.CARRIED
                    || (!playerKey.equals(entry.getKey()) && !playerUuid.equals(state.carrierId))) {
                continue;
            }
            var target = findStored(state.playerUuid, state.playerName);
            if (target != null) target.stopRiding();
            if (stopCarriedState(store, state, playerUuid, reason)) {
                audit.record(AuditActions.CARRY_RECOVERY, player.name(), playerUuid,
                        state.playerName, state.playerUuid, AuditResults.SUCCESS, reason);
                changed = true;
            }
        }
        return changed;
    }

    /** Reconciles canonical carry state with the physical passenger relation. */
    private boolean reconcileCarried(CustodyStore store, Map<String, CarrySnapshot> before) {
        boolean changed = false;
        for (var snapshot : before.values()) {
            var state = store.states.get(snapshot.targetKey());
            var target = findStored(snapshot.targetUuid(), snapshot.targetName());
            if (state == null || state.transport != TransportStatus.CARRIED) {
                if (target != null) target.stopRiding();
                continue;
            }
            var carrier = findStored(state.carrierId, "");
            boolean physical = target != null && carrier != null
                    && target.dimension().equals(carrier.dimension())
                    && target.isPassengerOf(carrier.uuid())
                    && carrier.hasPassenger(target.uuid());
            if (physical) continue;
            if (target != null) target.stopRiding();
            if (stopCarriedState(store, state, "system", "physical_desync")) {
                audit.record(AuditActions.CARRY_RECOVERY, "system", "",
                        state.playerName, state.playerUuid, AuditResults.SUCCESS, "physical_desync");
                changed = true;
            }
        }
        return changed;
    }

    /** Projects canonical terminal/control changes back to RP-007 records. */
    private boolean projectCanonicalStates(CustodyStore store) {
        boolean changed = false;
        for (var entry : new ArrayList<>(store.states.entrySet())) {
            var state = entry.getValue();
            if (state == null) continue;
            if (state.restraint == RestraintStatus.NONE) {
                var target = findStored(state.playerUuid, state.playerName);
                if (store.cuffed.containsKey(entry.getKey())) {
                    clearLegacyCuff(store, entry.getKey(), target);
                    changed = true;
                }
                if (store.bound.remove(entry.getKey()) != null) changed = true;
                if (store.headSacks.remove(entry.getKey()) != null) changed = true;
            }
            var downed = store.downed.get(entry.getKey());
            if (state.condition == PlayerCondition.DEAD) {
                if (downed != null) {
                    var target = findStored(state.playerUuid, state.playerName);
                    // Logging out must not save them: the record waits for the next login.
                    if (target == null || !target.isOnline()) continue;
                    if (target.health() > 0) target.kill();
                    store.downed.remove(entry.getKey());
                    changed = true;
                }
            } else if (state.condition != PlayerCondition.DOWNED
                    && state.condition != PlayerCondition.RESUSCITATING && downed != null) {
                store.downed.remove(entry.getKey());
                changed = true;
            }
        }
        return changed;
    }

    private void clearLegacyCuff(CustodyStore store, String playerKey, PlayerGateway target) {
        var record = store.cuffed.remove(playerKey);
        if (record == null || blank(record.hiddenItemId)) return;
        if (target != null && target.health() > 0) {
            restoreCuffedHand(store, target, record);
            return;
        }
        var pending = new CustodyStore.PendingItem();
        pending.itemId = record.hiddenItemId;
        pending.count = record.hiddenItemCount;
        pending.data = record.hiddenItemData;
        pending.name = record.hiddenItemName;
        String owner = blank(record.targetUuid) ? playerKey : record.targetUuid;
        store.pendingItems.computeIfAbsent(owner, k -> new ArrayList<>()).add(pending);
    }

    /**
     * Runs the canonical deadline evaluator through the existing custody
     * service tick. Repeating passes are bounded so a persisted state with
     * several overdue independent deadlines converges without creating a
     * second scheduler or timer loop.
     */
    private boolean processCanonicalDeadlines(CustodyStore store) {
        boolean changed = importLegacyProjections(store);
        var activeResuscitations = new java.util.HashSet<String>();
        for (var entry : store.states.entrySet()) {
            if (entry.getValue() != null
                    && entry.getValue().condition == PlayerCondition.RESUSCITATING) {
                activeResuscitations.add(entry.getKey());
            }
        }
        for (int pass = 0; pass < 8; pass++) {
            var entries = new ArrayList<>(store.states.entrySet());
            var sweep = CustodyDeadlineEngine.tick(store, now(), ctx.policies());
            for (int i = 0; i < Math.min(entries.size(), sweep.evaluations().size()); i++) {
                var evaluation = sweep.evaluations().get(i);
                if (evaluation.changed() && evaluation.type() != null
                        && evaluation.type() != CustodyDeadlineEngine.DeadlineType.RESUSCITATION_TIMEOUT) {
                    announceDeadlineResolution(entries.get(i).getValue(), evaluation.type());
                }
            }
            changed |= projectCanonicalStates(store);
            if (!sweep.changed()) break;
            changed = true;
        }
        changed |= projectCanonicalStates(store);
        for (String playerKey : activeResuscitations) {
            var state = store.states.get(playerKey);
            if (state != null && state.condition == PlayerCondition.DOWNED
                    && store.downed.containsKey(playerKey)) {
                var target = findStored(state.playerUuid, state.playerName);
                if (target != null) {
                    target.setHealth(1);
                    target.tell(Tr.t("The revival timed out. You are still unconscious."));
                }
                audit.record(AuditActions.RESUSCITATION_TIMEOUT, "system", "",
                        state.playerName, state.playerUuid, AuditResults.SUCCESS, "timeout");
            }
        }
        return changed;
    }

    private void announceDeadlineResolution(CustodyState state,
                                             CustodyDeadlineEngine.DeadlineType type) {
        if (state == null) return;
        var target = findStored(state.playerUuid, state.playerName);
        if (target == null) return;
        switch (type) {
            case DOWNED_DEATH -> target.tell(
                    Tr.t("You were unconscious for too long. You died."));
            case TRANSPORT -> target.tell(
                    Tr.t("The carry timed out. You were put down and your timer continues."));
            case UNCONSCIOUS_CUSTODY -> target.tell(
                    Tr.t("You are in control again. The restraint stays until another player frees you."));
            case JAIL_DELIVERY -> target.tell(
                    Tr.t("The deadline to hand over at the prison passed. The arrest was canceled."));
            case JAIL_REVIVAL -> target.tell(
                    Tr.t("You were brought back to consciousness in prison. The restraint is still active."));
            case RESUSCITATION_TIMEOUT -> { /* emitted by the resuscitation path above */ }
        }
    }

    /** Restart recovery preserves absolute deadlines and resolves anything
     * already due before the first player login event. */
    public void recoverOnRestart() {
        var store = store();
        boolean changed = importLegacyProjections(store);
        for (var state : store.ensureStates().values()) {
            var recovery = CustodyDeadlineEngine.recover(
                    state, RecoveryEvent.RESTART, now(), ctx.policies());
            changed |= recovery.changed();
        }
        changed |= processCanonicalDeadlines(store);
        changed |= interruptAllResuscitations(store, "restart");
        changed |= stopAllCarried(store, "restart");
        if (changed) ctx.custody().write(store);
    }

    /**
     * Login recovery: revalidates the issuer of any persisted cuff, drops
     * malformed restraint records, reapplies restraint effects through the
     * normal helpers and delivers queued keys/items exactly once.
     */
    public void recoverOnLogin(PlayerGateway player) {
        var store = store();
        String playerKey = key(player);
        var carried = carriedSnapshots(store);
        boolean changed = processCanonicalDeadlines(store);
        changed |= endRecordedDeath(store, player);
        changed |= reconcileCarried(store, carried);
        changed |= processResuscitations(store);
        var record = store.cuffed.get(playerKey);
        if (record != null && !issuerStillEligible(record)) {
            recoverCuff(store, record, player);
            changed = true;
        }
        var bound = store.bound.get(playerKey);
        if (bound != null) {
            boolean malformed = blank(bound.targetUuid) && blank(bound.target);
            if (malformed || !validRestraintIdentity(bound.issuer, bound.issuerUuid)) {
                store.bound.remove(playerKey);
                audit.record(AuditActions.CUSTODY_RECOVERY, bound.issuer, bound.issuerUuid,
                        player.name(), uuidOf(player), AuditResults.SUCCESS,
                        malformed ? "malformed_record kind=bound" : "ineligible_issuer kind=bound");
                changed = true;
            }
        }
        var sack = store.headSacks.get(playerKey);
        if (sack != null) {
            boolean malformed = blank(sack.targetUuid) && blank(sack.target);
            boolean badIssuer = !validRestraintIdentity(sack.issuer, sack.issuerUuid);
            boolean orphan = !store.cuffed.containsKey(playerKey)
                    && !store.bound.containsKey(playerKey);
            if (malformed || badIssuer || orphan) {
                store.headSacks.remove(playerKey);
                audit.record(AuditActions.CUSTODY_RECOVERY, sack.issuer, sack.issuerUuid,
                        player.name(), uuidOf(player), AuditResults.SUCCESS,
                        malformed ? "malformed_record kind=head_sack"
                                : badIssuer ? "ineligible_issuer kind=head_sack"
                                : "orphan_head_sack");
                changed = true;
            }
        }
        var downed = store.downed.get(playerKey);
        if (malformedDowned(downed)) {
            store.downed.remove(playerKey);
            audit.record(AuditActions.CUSTODY_RECOVERY, null, null,
                    player.name(), uuidOf(player), AuditResults.SUCCESS, "malformed_record kind=downed");
            changed = true;
        }
        if (changed) ctx.custody().write(store);
        if (store.cuffed.containsKey(playerKey)) applyCuffSlowness(player);
        if (store.bound.containsKey(playerKey)) {
            player.applyEffect("minecraft:slowness",
                    Math.max(20, ctx.policies().ropeSlownessTicks), ctx.policies().ropeSlownessAmplifier);
        }
        if (store.headSacks.containsKey(playerKey)) {
            player.applyEffect("minecraft:blindness",
                    Math.max(20, ctx.policies().headSackBlindnessTicks), 0);
        }
        if (store.downed.containsKey(playerKey)) {
            player.applyEffect("minecraft:slowness",
                    Math.max(20, ctx.policies().downedSlownessTicks), ctx.policies().downedSlownessAmplifier);
        }
        deliverPendingKeys(player);
        deliverPendingItems(player);
        messageProjector.sync(List.of(player), store(), now());
    }

    /** Logout recovery: drops only transient cuff/surrender requests. */
    public void recoverOnLogout(PlayerGateway player) {
        var store = store();
        boolean changed = importLegacyProjections(store);
        changed |= interruptResuscitationsInvolving(store, player, "logout");
        changed |= stopCarriesInvolving(store, player, "logout");
        var state = store.ensureStates().get(key(player));
        if (state != null) {
            var recovery = CustodyDeadlineEngine.recover(
                    state, RecoveryEvent.LOGOUT, now(), ctx.policies());
            changed |= recovery.changed();
        }
        var discarded = new ArrayList<String>();
        store.cuffRequests.values().removeIf(request -> {
            if (request == null) return false;
            boolean mine = matches(player, request.targetUuid, request.target)
                    || matches(player, request.issuerUuid, request.issuer);
            if (mine) discarded.add(request.id);
            return mine;
        });
        changed |= !discarded.isEmpty();
        if (!changed) return;
        ctx.custody().write(store);
        for (String id : discarded) {
            audit.record(AuditActions.CUSTODY_REQUEST_DISCARD, player.name(), uuidOf(player),
                    "", "", AuditResults.SUCCESS, "logout requestId=" + id);
        }
    }

    /** A dimension transfer ends carry and restores the target's own timer. */
    public void recoverOnDimensionChange(PlayerGateway player) {
        var store = store();
        boolean changed = importLegacyProjections(store);
        changed |= interruptResuscitationsInvolving(store, player, "dimension_change");
        changed |= stopCarriesInvolving(store, player, "dimension_change");
        changed |= processCanonicalDeadlines(store);
        if (changed) ctx.custody().write(store);
    }

    @Override
    public void recoverOnRespawn(PlayerGateway player) {
        var store = store();
        if (endRecordedDeath(store, player)) ctx.custody().write(store);
    }

    /**
     * A living player must not stay recorded as dead: every later lethal hit
     * would be dropped as a duplicate and they could never die again. Besides
     * the respawn this covers saves from before 0.8.0 and mods that cancel or
     * undo a death after Straja recorded it.
     */
    private boolean endRecordedDeath(CustodyStore store, PlayerGateway player) {
        String playerKey = key(player);
        var state = store.states.get(playerKey);
        if (state == null || state.condition != PlayerCondition.DEAD || player.health() <= 0) {
            return false;
        }
        long at = now();
        return CustodyTransitionEngine.apply(state,
                new CustodyTransition("respawn:" + playerKey + ":" + at,
                        CustodyTransition.Action.RESPAWN, at, uuidOf(player),
                        "", "", StateProvider.NATIVE, "respawn", 0),
                ctx.policies()).ok();
    }

    /**
     * Death recovery: ends all restraint state for the victim and queues any
     * hidden item by UUID — nothing is injected into the dying inventory.
     * Idempotent: a second call finds nothing to change.
     */
    public void recoverAfterDeath(PlayerGateway player) {
        var store = store();
        String playerKey = key(player);
        boolean changed = interruptResuscitationsInvolving(store, player, "death");
        changed |= stopCarriesInvolving(store, player, "death");
        var canonical = store.states.get(playerKey);
        if (canonical != null && canonical.condition != PlayerCondition.DEAD) {
            long at = now();
            var result = CustodyTransitionEngine.apply(canonical,
                    new CustodyTransition("rp007:death:" + playerKey + ":" + at,
                            CustodyTransition.Action.DIE, at, uuidOf(player),
                            "", "", StateProvider.NATIVE, "death_event", 0),
                    ctx.policies());
            if (result.ok()) changed = true;
        }
        var record = store.cuffed.remove(playerKey);
        if (record != null) {
            changed = true;
            if (!blank(record.hiddenItemId)) {
                var pending = new CustodyStore.PendingItem();
                pending.itemId = record.hiddenItemId;
                pending.count = record.hiddenItemCount;
                pending.data = record.hiddenItemData;
                pending.name = record.hiddenItemName;
                store.pendingItems.computeIfAbsent(
                        !blank(record.targetUuid) ? record.targetUuid : playerKey,
                        k -> new ArrayList<>()).add(pending);
            }
        }
        if (store.bound.remove(playerKey) != null) changed = true;
        if (store.headSacks.remove(playerKey) != null) changed = true;
        if (store.downed.remove(playerKey) != null) changed = true;
        var discarded = new ArrayList<String>();
        if (store.cuffRequests.values().removeIf(request -> {
            if (request == null) return false;
            boolean mine = matches(player, request.targetUuid, request.target)
                    || matches(player, request.issuerUuid, request.issuer);
            if (mine) discarded.add(request.id);
            return mine;
        })) {
            changed = true;
        }
        if (!changed) return;
        ctx.custody().write(store);
        audit.record(AuditActions.CUSTODY_DEATH_RECOVERY, player.name(), uuidOf(player),
                player.name(), uuidOf(player), AuditResults.SUCCESS,
                "restraint_cleared discardedRequests=" + discarded);
    }

    // ------------------------------------------------------------ release

    private boolean isGenericKey(ItemView stack) {
        if (stack.isEmpty()) return false;
        String id = stack.id().toLowerCase(java.util.Locale.ROOT);
        for (String token : ctx.policies().genericKeyTokens) {
            if (id.contains(token.toLowerCase(java.util.Locale.ROOT))) return true;
        }
        return false;
    }

    private String releaseToolKind(ItemView held) {
        if (held == null || held.isEmpty()) return "NONE";
        if (CUFF_KEY.equals(held.id())) return "KEY";
        if (CROWBAR.equals(held.id()) || BOLT_CUTTERS.equals(held.id())) return "FANTASY_CUTTERS";
        if (KEYCHAIN.equals(held.id())) return "KEYCHAIN";
        if (ctx.policies().universalKeyEnabled && isGenericKey(held)) return "GENERIC_KEY";
        return "NONE";
    }

    public boolean releaseById(PlayerGateway issuer, String targetId) {
        if (targetId == null || targetId.isBlank()) {
            issuer.refuse("straja.custody.pick_cuffed_online", "straja.remedy.fix_retry");
            return false;
        }
        var target = ctx.server().findPlayer(targetId);
        if (target == null) {
            issuer.refuse("straja.custody.pick_cuffed_online", "straja.remedy.fix_retry");
            return false;
        }
        return release(issuer, target);
    }

    /** Keeps canonical custody in lockstep with the legacy release projection. */
    private boolean releaseCanonicalRestraint(CustodyStore store, PlayerGateway actor,
                                              PlayerGateway target, boolean leaveRope) {
        importLegacyProjections(store);
        var state = store.states.get(key(target));
        if (state == null || state.restraint == RestraintStatus.NONE) return true;
        if (leaveRope && !ctx.policies().criminalRopeEnabled) return false;
        long at = now();
        var released = CustodyTransitionEngine.apply(state,
                new CustodyTransition("rp007:release:" + key(target) + ":" + at,
                        CustodyTransition.Action.RELEASE_RESTRAINT, at,
                        uuidOf(actor), "", "", StateProvider.NATIVE, "release", 0),
                ctx.policies());
        if (!released.ok() && !released.idempotent()) return false;
        state.restraintMode = RestraintMode.ESCORT;
        if (!leaveRope) return true;
        var rope = store.bound.get(key(target));
        if (rope == null) return true;
        var roped = CustodyTransitionEngine.apply(state,
                new CustodyTransition("rp007:rope-after-release:" + key(target) + ":" + at,
                        CustodyTransition.Action.APPLY_ROPE, at,
                        uuidOf(actor), "", "", StateProvider.NATIVE, "release", 0),
                ctx.policies());
        return roped.ok() || roped.idempotent();
    }

    private void recoverCanonicalRestraint(CustodyStore store, String playerKey, String source) {
        var state = store.states.get(playerKey);
        if (state == null || state.restraint == RestraintStatus.NONE) return;
        long at = now();
        CustodyTransitionEngine.apply(state,
                new CustodyTransition("rp007:recover-restraint:" + playerKey + ":"
                        + (source == null ? "recovery" : source),
                        CustodyTransition.Action.RECOVER_RELEASE_RESTRAINTS, at,
                        "system", "", "", StateProvider.SYSTEM,
                        source == null ? "recovery" : source, 0),
                ctx.policies());
    }

    public boolean release(PlayerGateway issuer, PlayerGateway target) {
        if (target == null) {
            issuer.refuse("straja.custody.pick_cuffed", "straja.remedy.fix_retry");
            return false;
        }
        if (sameIdentity(issuer, target)) {
            issuer.refuse("straja.custody.break_self", "straja.remedy.fix_retry");
            return false;
        }
        String kind = releaseToolKind(issuer.mainHand());
        if ("NONE".equals(kind)) {
            issuer.refuse("straja.custody.hold_tool", "straja.remedy.fix_retry");
            return false;
        }
        if ("FANTASY_CUTTERS".equals(kind) && !ctx.policies().criminalCutterEnabled) {
            issuer.refuse("straja.feature.off", "straja.remedy.ask_commissioner");
            return false;
        }
        var store = store();
        String targetKey = key(target);
        var record = store.cuffed.get(targetKey);
        var boundRecord = store.bound.get(targetKey);
        if (record == null && boundRecord == null) {
            issuer.refuse("straja.custody.not_cuffed", "straja.remedy.fix_retry", target.name());
            return false;
        }
        if ("FANTASY_CUTTERS".equals(kind) && boundRecord == null) {
            issuer.refuse("straja.custody.scissors_wrong", "straja.remedy.fix_retry");
            return false;
        }
        if ("FANTASY_CUTTERS".equals(kind) && record != null) {
            issuer.refuse("straja.custody.release_both", "straja.remedy.fix_retry");
            return false;
        }
        if (("KEY".equals(kind) || "GENERIC_KEY".equals(kind) || "KEYCHAIN".equals(kind)) && record == null) {
            issuer.refuse("straja.custody.key_wrong", "straja.remedy.fix_retry");
            return false;
        }
        if (("KEY".equals(kind) || "GENERIC_KEY".equals(kind)) && consumeMainHand(issuer).isEmpty()) {
            issuer.refuse("straja.custody.key_consume", "straja.remedy.retry");
            return false;
        }
        boolean openedCuffs = record != null && !"FANTASY_CUTTERS".equals(kind);
        boolean cutRope = boundRecord != null && "FANTASY_CUTTERS".equals(kind);
        if (!releaseCanonicalRestraint(store, issuer, target, boundRecord != null && !cutRope)) {
            issuer.refuse("straja.custody.release_state", "straja.remedy.retry");
            return false;
        }
        if (record != null) {
            restoreCuffedHand(store, target, record);
            store.cuffed.remove(targetKey);
        }
        if (cutRope) store.bound.remove(targetKey);
        ctx.custody().write(store);
        if (openedCuffs) restraintReleasedHook.accept(issuer, target);
        if (cutRope && !players.isOnDutyGuard(issuer)) {
            custodyEscapeHook.accept(issuer, target);
        }
        target.tell(openedCuffs && cutRope ? Tr.t("The handcuffs and the rope were cut by %s.", issuer.name())
                : cutRope ? Tr.t("The rope was cut by %s.", issuer.name())
                : Tr.t("The handcuffs were opened by %s with %s.", issuer.name(), kind.toLowerCase(java.util.Locale.ROOT)));
        issuer.tell(target.name() + (openedCuffs && cutRope ? Tr.t(" was completely freed.")
                : cutRope ? Tr.t(" is no longer tied up.") : Tr.t(" is no longer handcuffed.")));
        audit.record(AuditActions.RESTRAINT_RELEASE, issuer.name(), uuidOf(issuer),
                target.name(), uuidOf(target), AuditResults.SUCCESS,
                kind.toLowerCase(java.util.Locale.ROOT) + " openedCuffs=" + openedCuffs + " cutRope=" + cutRope);
        return true;
    }

    /** Sneak-interact toggle for an already cuffed target; authoritative and audited. */
    public boolean toggleRestraintMode(PlayerGateway issuer, PlayerGateway target) {
        if (issuer == null || target == null || !canIssueCuffs(issuer)) {
            if (issuer != null) issuer.refuse("straja.custody.mode_auth", "straja.remedy.duty");
            return false;
        }
        if (sameIdentity(issuer, target)) {
            issuer.refuse("straja.custody.pick_other", "straja.remedy.fix_retry");
            return false;
        }
        double dx = issuer.x() - target.x(), dy = issuer.y() - target.y(), dz = issuer.z() - target.z();
        if (!issuer.dimension().equals(target.dimension())
                || dx * dx + dy * dy + dz * dz > 4 * 4) {
            issuer.refuse("straja.custody.target_far", "straja.remedy.retry");
            return false;
        }
        var store = store();
        importLegacyProjections(store);
        if (!store.cuffed.containsKey(key(target))) {
            issuer.refuse("straja.custody.not_cuffed", "straja.remedy.fix_retry", target.name());
            return false;
        }
        var state = store.states.get(key(target));
        if (state == null || state.restraint != RestraintStatus.CUFFED) {
            issuer.refuse("straja.custody.cuff_state_invalid", "straja.remedy.retry");
            return false;
        }
        if (state.restraintMode == null) state.restraintMode = RestraintMode.ESCORT;
        state.restraintMode = state.restraintMode == RestraintMode.HARD
                ? RestraintMode.ESCORT : RestraintMode.HARD;
        store.states.put(key(target), state);
        ctx.custody().write(store);
        String mode = state.restraintMode.name();
        target.tell(Tr.t("The handcuffs mode is now %s.", mode));
        issuer.tell(Tr.t("%s: handcuffs mode: %s.", target.name(), mode));
        audit.record(AuditActions.RESTRAINT_MODE, issuer.name(), uuidOf(issuer),
                target.name(), uuidOf(target), AuditResults.SUCCESS, mode);
        return true;
    }

    public boolean emergencyRelease(PlayerGateway actor, PlayerGateway target) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.custody.emergency_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        if (target == null) {
            actor.refuse("straja.custody.pick_cuffed", "straja.remedy.fix_retry");
            return false;
        }
        var store = store();
        String targetKey = key(target);
        var record = store.cuffed.get(targetKey);
        if (record == null) {
            actor.refuse("straja.custody.not_cuffed", "straja.remedy.fix_retry", target.name());
            return false;
        }
        if (!releaseCanonicalRestraint(store, actor, target, false)) {
            actor.refuse("straja.custody.release_state", "straja.remedy.retry");
            return false;
        }
        store.cuffed.remove(targetKey);
        restoreCuffedHand(store, target, record);
        store.bound.remove(targetKey);
        var sack = store.headSacks.remove(targetKey);
        if (sack != null) target.tell(Tr.t("The Head Sack was removed."));
        store.pendingKeys.remove(record.issuerUuid.isEmpty()
                ? PlayerService.canon(record.issuer) : record.issuerUuid);
        ctx.custody().write(store);
        restraintReleasedHook.accept(actor, target);
        target.tell(Tr.t("The Commissioner released the handcuffs."));
        actor.tell(Tr.t("%s was released by emergency order.", target.name()));
        audit.record(AuditActions.CUFF_EMERGENCY_RELEASE, actor.name(), uuidOf(actor),
                target.name(), uuidOf(target), AuditResults.SUCCESS, "commissioner_override");
        return true;
    }

    /**
     * FUN-8: hands an existing chain to a new escort — same restraint, new
     * tether anchor. Used when a ride's lead leaves and a co-escort or a
     * newly-accepted escort picks the prisoner up on contact.
     */
    public boolean retether(PlayerGateway newIssuer, PlayerGateway target) {
        if (newIssuer == null || target == null || !canIssueCuffs(newIssuer)) return false;
        var store = store();
        var record = store.cuffed.get(key(target));
        if (record == null) return false;
        record.issuer = newIssuer.name();
        record.issuerUuid = uuidOf(newIssuer);
        record.escortLostAt = null;
        record.outOfRangeAt = null;
        ctx.custody().write(store);
        grantCuffKey(newIssuer, null);
        audit.record(AuditActions.CUFF_TETHER, newIssuer.name(), uuidOf(newIssuer),
                target.name(), uuidOf(target), AuditResults.SUCCESS, "retether");
        return true;
    }

    /**
     * FUN-8: system chain drop for settled/returned rides — removes the
     * restraint without firing the escape hook (custody state changes are
     * owned by the caller, not read as an escape).
     */
    public boolean releaseChainSilently(PlayerGateway target) {
        if (target == null) return false;
        var store = store();
        String targetKey = key(target);
        var record = store.cuffed.get(targetKey);
        if (record == null) return false;
        recoverCanonicalRestraint(store, targetKey, "transfer_end");
        restoreCuffedHand(store, target, record);
        store.cuffed.remove(targetKey);
        store.bound.remove(targetKey);
        ctx.custody().write(store);
        audit.record(AuditActions.RESTRAINT_RELEASE, "system", "", target.name(), uuidOf(target),
                AuditResults.SUCCESS, "transfer_chain_drop");
        return true;
    }

    /**
     * Offline variant of {@link #releaseChainSilently(PlayerGateway)} — the
     * ride ends while the body is absent; the record drops and the freed
     * hand restores on next login via canonical recovery.
     */
    public boolean releaseChainSilently(String targetUuid) {
        if (targetUuid == null || targetUuid.isBlank()) return false;
        var store = store();
        var record = store.cuffed.get(targetUuid);
        if (record == null) return false;
        recoverCanonicalRestraint(store, targetUuid, "transfer_end");
        store.cuffed.remove(targetUuid);
        store.bound.remove(targetUuid);
        ctx.custody().write(store);
        audit.record(AuditActions.RESTRAINT_RELEASE, "system", "", record.target, targetUuid,
                AuditResults.SUCCESS, "transfer_chain_drop");
        return true;
    }

    /** Issuer uuid of the active cuff record on a target, or null. */
    public String cuffedIssuerUuid(PlayerGateway target) {
        if (target == null) return null;
        var record = store().cuffed.get(key(target));
        return record == null ? null : record.issuerUuid;
    }

    public boolean giveCuffs(PlayerGateway player) {
        if (!canIssueCuffs(player)) {
            player.refuse("straja.custody.cuffs_rank", "straja.remedy.instructor");
            return false;
        }
        if (!player.giveVerified(ItemSpec.of(CUFFS, 1))) {
            player.refuse("straja.custody.cuffs_undelivered", "straja.remedy.retry");
            return false;
        }
        player.tell(Tr.t("You received Straja Handcuffs. The item is reusable and never used up."));
        return true;
    }

    // ------------------------------------------------------------ rope & sack

    public boolean applyRope(PlayerGateway issuer, PlayerGateway target) {
        if (issuer == null || target == null || !issuer.isOnline() || !target.isOnline()) {
            if (issuer != null) issuer.refuse("straja.custody.bind_online", "straja.remedy.retry");
            return false;
        }
        if (key(issuer).equals(key(target))) {
            issuer.refuse("straja.custody.tie_self", "straja.remedy.fix_retry");
            return false;
        }
        if (actionBlocked(issuer, "rope")) return false;
        if (!nearby(issuer, target)) {
            issuer.refuse("straja.custody.rope_far", "straja.remedy.retry");
            return false;
        }
        if (!issuer.mainHand().id().equals(ROPE)) {
            issuer.refuse("straja.custody.hold_rope", "straja.remedy.fix_retry");
            return false;
        }
        var store = store();
        importLegacyProjections(store);
        String targetKey = key(target);
        CustodyState state = store.states.get(targetKey);
        if (store.bound.containsKey(targetKey)) {
            issuer.refuse("straja.custody.already_bound", "straja.remedy.retry", target.name());
            return true;
        }
        if (state == null) state = newCanonicalState(target);
        if (state == null || (state.condition != PlayerCondition.ALIVE
                && state.condition != PlayerCondition.DOWNED
                && state.condition != PlayerCondition.RESUSCITATING)
                || state.custody != CustodyStatus.FREE
                || state.restraint != RestraintStatus.NONE) {
            issuer.refuse("straja.custody.rope_state", "straja.remedy.fix_retry");
            return false;
        }
        if (state.condition == PlayerCondition.RESUSCITATING
                && !interruptResuscitation(store, state, target,
                findStored(state.resuscitatorId, ""), "restraint_applied")) {
            issuer.refuse("straja.custody.tie_revive_fail", "straja.remedy.retry");
            return false;
        }
        // #231: against a bountied target the civilian rope only bites when
        // the target is downed or has surrendered — officers bypass via cuffs.
        boolean bountyTarget = false;
        if (bounties != null && !players.isOnDutyGuard(issuer)) {
            String refusal = bounties.restraintRefusal(issuer, target,
                    state.condition == PlayerCondition.DOWNED);
            if (refusal != null) return false;
            bountyTarget = bounties.isBountied(target);
        }
        long at = now();
        var canonicalResult = CustodyTransitionEngine.apply(state,
                new CustodyTransition("rp007:rope:" + targetKey + ":" + at,
                        CustodyTransition.Action.APPLY_ROPE, at, uuidOf(issuer),
                        "", "", StateProvider.NATIVE, "criminal_rope", 0),
                ctx.policies());
        if (!canonicalResult.ok() && !canonicalResult.idempotent()) {
            issuer.refuse("straja.custody.tie_refused", "straja.remedy.retry", canonicalResult.code());
            return false;
        }
        if (consumeMainHand(issuer).isEmpty()) {
            issuer.refuse("straja.custody.rope_consume", "straja.remedy.retry");
            return false;
        }
        var record = new CustodyStore.BoundRecord();
        record.target = target.name();
        record.targetUuid = uuidOf(target);
        record.issuer = issuer.name();
        record.issuerUuid = uuidOf(issuer);
        record.boundAt = at;
        if (bountyTarget) {
            record.reason = BountyService.BOUNTY_CAPTURE_REASON;
            bounties.consumeSurrender(uuidOf(target));
        }
        store.states.put(targetKey, state);
        store.bound.put(targetKey, record);
        if (state.condition == PlayerCondition.UNCONSCIOUS_CUSTODY) {
            store.downed.remove(targetKey);
            target.setHealth(1);
        }
        ctx.custody().write(store);
        target.applyEffect("minecraft:slowness",
                Math.max(20, ctx.policies().ropeSlownessTicks), ctx.policies().ropeSlownessAmplifier);
        target.tell(Tr.t("You were tied up with Rope. You cannot use your inventory or items. Only another "
                + "player can cut it."));
        issuer.tell(Tr.t("%s was tied up. Only another player with Bolt Cutters can cut the rope.",
                target.name()));
        audit.record(AuditActions.ROPE_APPLY, issuer.name(), uuidOf(issuer),
                target.name(), uuidOf(target), AuditResults.SUCCESS, record.reason);
        return true;
    }

    public boolean applyHeadSack(PlayerGateway issuer, PlayerGateway target) {
        if (issuer == null || target == null || !issuer.isOnline() || !target.isOnline()) {
            if (issuer != null) issuer.refuse("straja.custody.bag_online", "straja.remedy.retry");
            return false;
        }
        if (key(issuer).equals(key(target))) {
            issuer.refuse("straja.custody.sack_self", "straja.remedy.fix_retry");
            return false;
        }
        if (actionBlocked(issuer, "head_sack")) return false;
        if (!nearby(issuer, target)) {
            issuer.refuse("straja.custody.sack_far", "straja.remedy.retry");
            return false;
        }
        var store = store();
        importLegacyProjections(store);
        String targetKey = key(target);
        var state = store.states.get(targetKey);
        if (state == null || state.restraint == RestraintStatus.NONE
                || (state.condition != PlayerCondition.CONSCIOUS_RESTRAINED
                && state.condition != PlayerCondition.UNCONSCIOUS_CUSTODY)) {
            issuer.refuse("straja.custody.sack_state", "straja.remedy.fix_retry");
            return false;
        }
        if (!issuer.mainHand().id().equals(HEAD_SACK)) {
            issuer.refuse("straja.custody.hold_bag", "straja.remedy.fix_retry");
            return false;
        }
        if (store.headSacks.containsKey(targetKey)
                && state.vision == VisionStatus.BLINDFOLDED) {
            issuer.refuse("straja.custody.already_bagged", "straja.remedy.retry", target.name());
            return true;
        }
        long at = now();
        var canonicalResult = CustodyTransitionEngine.apply(state,
                new CustodyTransition("rp007:sack:" + targetKey + ":" + at,
                        CustodyTransition.Action.APPLY_BLINDFOLD, at, uuidOf(issuer),
                        "", "", StateProvider.NATIVE, "black_sack", 0),
                ctx.policies());
        if (!canonicalResult.ok() && !canonicalResult.idempotent()) {
            issuer.refuse("straja.custody.sack_refused", "straja.remedy.retry", canonicalResult.code());
            return false;
        }
        var record = new CustodyStore.HeadSackRecord();
        record.target = target.name();
        record.targetUuid = uuidOf(target);
        record.issuer = issuer.name();
        record.issuerUuid = uuidOf(issuer);
        record.appliedAt = at;
        store.states.put(targetKey, state);
        store.headSacks.put(targetKey, record);
        ctx.custody().write(store);
        target.applyEffect("minecraft:blindness",
                Math.max(20, ctx.policies().headSackBlindnessTicks), 0);
        target.tell(Tr.t("A Head Sack was put on you. To get it off, ask the jailer or the Commissioner for help."));
        issuer.tell(Tr.t("%s now wears the Head Sack.", target.name()));
        audit.record(AuditActions.HEAD_SACK_APPLY, issuer.name(), uuidOf(issuer),
                target.name(), uuidOf(target), AuditResults.SUCCESS, "restrained_target");
        return true;
    }

    public boolean removeHeadSack(PlayerGateway player) {
        var store = store();
        String playerKey = key(player);
        var record = store.headSacks.get(playerKey);
        if (record == null) {
            player.refuse("straja.custody.no_sack", "straja.remedy.fix_retry");
            return false;
        }
        if (store.downed.containsKey(playerKey)) {
            player.refuse("straja.custody.sack_downed", "straja.remedy.wait");
            return false;
        }
        importLegacyProjections(store);
        var state = store.states.get(playerKey);
        if (state != null && state.vision == VisionStatus.BLINDFOLDED) {
            long at = now();
            var result = CustodyTransitionEngine.apply(state,
                    new CustodyTransition("rp007:sack-remove:" + playerKey + ":" + at,
                            CustodyTransition.Action.REMOVE_BLINDFOLD, at, uuidOf(player),
                            "", "", StateProvider.NATIVE, "black_sack", 0),
                    ctx.policies());
            if (!result.ok() && !result.idempotent()) return false;
            store.states.put(playerKey, state);
        }
        store.headSacks.remove(playerKey);
        ctx.custody().write(store);
        player.tell(Tr.t("You took off the Head Sack."));
        audit.record(AuditActions.HEAD_SACK_REMOVE, player.name(), uuidOf(player),
                player.name(), uuidOf(player), AuditResults.SUCCESS, "self_remove issuer=" + record.issuer);
        return true;
    }

    // ------------------------------------------------------------ downed

    /**
     * Read-only server-side guard for the later confirmation surface. Legacy
     * downed records are projected in memory for the check, but are not
     * persisted until a confirmed transition is accepted.
     */
    @Override
    public CustodyRoleplayUseCase.GiveUpEligibility giveUpEligibility(PlayerGateway player) {
        if (player == null || player.uuid() == null) {
            return new CustodyRoleplayUseCase.GiveUpEligibility(false, "TARGET_UUID_REQUIRED");
        }
        if (!player.isOnline()) {
            return new CustodyRoleplayUseCase.GiveUpEligibility(false, "TARGET_OFFLINE");
        }
        var store = store();
        String playerKey = key(player);
        CustodyState state = giveUpState(store, playerKey);
        if (state == null) {
            return new CustodyRoleplayUseCase.GiveUpEligibility(false, "DOWNED_STATE_MISSING");
        }
        if (!uuidOf(player).equals(state.playerUuid)) {
            return new CustodyRoleplayUseCase.GiveUpEligibility(false, "TARGET_UUID_MISMATCH");
        }
        if (player.isPassenger() || legacyCustodyProjectionPresent(store, playerKey)) {
            return new CustodyRoleplayUseCase.GiveUpEligibility(
                    false, "GIVE_UP_REQUIRES_ORDINARY_DOWNED");
        }
        var result = CustodyTransitionEngine.giveUpEligibility(state, uuidOf(player));
        return new CustodyRoleplayUseCase.GiveUpEligibility(result.ok(), result.code());
    }

    /**
     * Applies one confirmed give-up request. The transition identity is tied
     * to the accepted downed-state identity, so duplicate submits replay the
     * same terminal action even when the client does not supply a packet id.
     */
    @Override
    public boolean giveUp(PlayerGateway player, boolean confirmed) {
        if (!confirmed) return false;
        if (player == null || player.uuid() == null || !player.isOnline()) return false;

        var store = store();
        String playerKey = key(player);
        CustodyState state = giveUpState(store, playerKey);
        if (state == null || !uuidOf(player).equals(state.playerUuid)) return false;
        if (player.isPassenger() || legacyCustodyProjectionPresent(store, playerKey)) return false;

        String giveUpPrefix = "give-up:" + playerKey + ":";
        if (state.condition == PlayerCondition.DEAD
                && state.transitionId != null && state.transitionId.startsWith(giveUpPrefix)) {
            return true;
        }

        var eligibility = CustodyTransitionEngine.giveUpEligibility(state, uuidOf(player));
        if (!eligibility.ok()) {
            audit.record(AuditActions.GIVE_UP, player.name(), uuidOf(player),
                    player.name(), uuidOf(player), AuditResults.REFUSED, "code=" + eligibility.code());
            return false;
        }

        long at = now();
        String priorTransitionId = state.transitionId == null ? "" : state.transitionId;
        var transition = new CustodyTransition(
                giveUpPrefix + (priorTransitionId.isEmpty() ? state.enteredAt : priorTransitionId),
                CustodyTransition.Action.GIVE_UP, at, uuidOf(player),
                "", "", StateProvider.NATIVE, "give_up", 0);
        var result = CustodyTransitionEngine.apply(state, transition, ctx.policies());
        if (!result.ok() && !result.idempotent()) {
            audit.record(AuditActions.GIVE_UP, player.name(), uuidOf(player),
                    player.name(), uuidOf(player), AuditResults.REFUSED, "code=" + result.code());
            return false;
        }

        store.states.put(playerKey, state);
        store.downed.remove(playerKey);
        ctx.custody().write(store);

        // The adapter performs a real death (die(): drops, death event, corpse mods).
        // setHealth(0) alone skipped all of that and wiped the inventory.
        player.stopRiding();
        player.closeMenu();
        player.kill();
        player.tellKey("straja.give_up.result");
        audit.record(AuditActions.GIVE_UP, player.name(), uuidOf(player),
                player.name(), uuidOf(player), AuditResults.SUCCESS, "transition=" + transition.id());
        return true;
    }

    /** Returns canonical state without normalizing or writing legacy data. */
    private CustodyState giveUpState(CustodyStore store, String playerKey) {
        if (store == null) return null;
        CustodyState state = store.states.get(playerKey);
        if (state != null) return state;
        var record = store.downed.get(playerKey);
        return record == null || malformedDowned(record)
                ? null : canonicalFromLegacyDowned(playerKey, record);
    }

    /** Legacy restraint projections are still authoritative until reconciled. */
    private static boolean legacyCustodyProjectionPresent(CustodyStore store, String playerKey) {
        return store.cuffed.containsKey(playerKey)
                || store.bound.containsKey(playerKey)
                || store.headSacks.containsKey(playerKey);
    }

    public CustodyStore.DownedRecord startDowned(PlayerGateway player, PlayerGateway source, String reason) {
        if (!ctx.policies().downedEnabled) return null;
        var store = store();
        String playerKey = key(player);
        var existing = store.downed.get(playerKey);
        if (existing != null) {
            if (!store.states.containsKey(playerKey) && !malformedDowned(existing)) {
                store.states.put(playerKey, canonicalFromLegacyDowned(playerKey, existing));
                ctx.custody().write(store);
            }
            return existing;
        }
        long startedAt = now();
        CustodyState canonical = store.states.get(playerKey);
        if (canonical == null) canonical = newCanonicalState(player);
        var downedAction = canonical.condition == PlayerCondition.CONSCIOUS_RESTRAINED
                ? CustodyTransition.Action.ENTER_UNCONSCIOUS_CUSTODY
                : CustodyTransition.Action.ENTER_DOWNED;
        var canonicalResult = CustodyTransitionEngine.apply(canonical,
                new CustodyTransition("rp007:downed:" + playerKey + ":" + startedAt,
                        downedAction, startedAt,
                        source == null ? "system" : uuidOf(source),
                        "", "", StateProvider.NATIVE,
                        reason == null ? "knockout" : reason, 0),
                ctx.policies());
        if (!canonicalResult.ok() && !canonicalResult.idempotent()) return null;
        store.states.put(playerKey, canonical);
        var record = new CustodyStore.DownedRecord();
        record.target = player.name();
        record.targetUuid = uuidOf(player);
        record.dimension = player.dimension();
        record.x = player.x();
        record.y = player.y();
        record.z = player.z();
        record.startedAt = startedAt;
        long cooldown = Math.max(5, ctx.policies().downedCooldownSeconds) * 1000L;
        record.wakesAt = startedAt + cooldown;
        record.source = source == null ? "" : source.name();
        record.sourceUuid = source == null ? "" : uuidOf(source);
        record.reason = reason == null ? "knockout" : reason;
        store.downed.put(playerKey, record);
        ctx.custody().write(store);
        player.setHealth(Math.max(1, Math.min(player.maxHealth(), 1)));
        player.closeMenu();
        player.applyEffect("minecraft:slowness",
                Math.max(20, ctx.policies().downedSlownessTicks), ctx.policies().downedSlownessAmplifier);
        if (canonical.condition == PlayerCondition.DOWNED) {
            player.tell(Tr.t("You passed out. You will die in %s seconds unless someone resuscitates you.",
                    (cooldown / 1000)));
        } else {
            player.tell(Tr.t("You passed out. You will wake up in %s seconds in the same place.",
                    Math.max(1, ctx.policies().unconsciousCustodyDurationSeconds)));
        }
        if (source != null) source.tell(Tr.t("%s passed out and cannot be killed by Straja mechanics.",
                player.name()));
        audit.record(AuditActions.DOWNED_START, record.source, record.sourceUuid,
                player.name(), record.targetUuid, AuditResults.SUCCESS, record.reason);
        return record;
    }

    public boolean wakeDowned(PlayerGateway player, String reason) {
        var store = store();
        String playerKey = key(player);
        var record = store.downed.get(playerKey);
        if (record == null) return false;
        var canonical = store.states.get(playerKey);
        if (canonical != null) {
            if (canonical.condition != PlayerCondition.DOWNED
                    || canonical.transport != TransportStatus.NONE) return false;
            long at = now();
            var recovered = CustodyTransitionEngine.apply(canonical,
                    new CustodyTransition("legacy:wake:" + playerKey,
                            CustodyTransition.Action.RECOVER_WAKE, at, "system", "", "",
                            StateProvider.SYSTEM, "legacy_wake", 0),
                    ctx.policies());
            if (!recovered.ok() && !recovered.idempotent()) return false;
            store.states.put(playerKey, canonical);
        }
        player.teleport(record.dimension, record.x, record.y, record.z);
        double ratio = Math.max(0.1, Math.min(1, ctx.policies().downedWakeHealthRatio));
        player.setHealth(Math.max(1, player.maxHealth() * ratio));
        player.closeMenu();
        player.tell(Tr.t("You recovered. You can act again."));
        store.downed.remove(playerKey);
        ctx.custody().write(store);
        audit.record(AuditActions.DOWNED_WAKE, player.name(), uuidOf(player),
                player.name(), uuidOf(player), AuditResults.SUCCESS,
                (reason == null ? "cooldown_complete" : reason));
        return true;
    }

    /**
     * Establishes canonical prison custody for a conscious or already
     * arrested player. Prison delivery uses canonical custody because
     * applying cuffs intentionally removes the legacy downed projection.
     */
    @Override
    public boolean enterJail(PlayerGateway player, String destination) {
        if (player == null || player.uuid() == null || destination == null || destination.isBlank()) {
            return false;
        }
        var store = store();
        importLegacyProjections(store);
        String playerKey = key(player);
        CustodyState state = store.states.get(playerKey);
        if (state == null) state = newCanonicalState(player);
        if (state.custody == CustodyStatus.JAILED) return true;

        long at = now();
        boolean arrested = state.custody == CustodyStatus.ARRESTED;
        CustodyTransition.Action action = arrested
                ? CustodyTransition.Action.DELIVER_TO_JAIL
                : CustodyTransition.Action.ENTER_JAIL;
        String transitionId = arrested
                ? "jail:deliver:" + playerKey
                : "jail:enter:" + playerKey;
        var result = CustodyTransitionEngine.apply(state,
                new CustodyTransition(transitionId, action, at, "system", "",
                        destination, StateProvider.SYSTEM, "prison", 0),
                ctx.policies());
        if (!result.ok() && !result.idempotent()) return false;

        store.states.put(playerKey, state);
        store.downed.remove(playerKey);
        if (player.isOnline()) {
            player.stopRiding();
            player.closeMenu();
        }
        ctx.custody().write(store);
        audit.record(AuditActions.JAIL_ENTER, "system", "", player.name(), uuidOf(player),
                AuditResults.SUCCESS, "destination=" + destination + " action=" + action);
        return true;
    }

    @Override
    public boolean releaseFromJail(PlayerGateway player) {
        if (player == null || player.uuid() == null) return false;
        var store = store();
        importLegacyProjections(store);
        String playerKey = key(player);
        CustodyState state = store.states.get(playerKey);
        if (state == null || state.custody != CustodyStatus.JAILED) return true;

        long at = now();
        var result = CustodyTransitionEngine.apply(state,
                new CustodyTransition("jail:release:" + playerKey,
                        CustodyTransition.Action.RELEASE_JAIL, at, "system", "", "",
                        StateProvider.SYSTEM, "prison", 0),
                ctx.policies());
        if (!result.ok() && !result.idempotent()) return false;

        store.states.put(playerKey, state);
        if (store.cuffed.containsKey(playerKey)) clearLegacyCuff(store, playerKey, player);
        store.bound.remove(playerKey);
        store.headSacks.remove(playerKey);
        store.downed.remove(playerKey);
        if (player.isOnline()) {
            player.stopRiding();
            player.closeMenu();
            double ratio = Math.max(0.1, Math.min(1, ctx.policies().downedWakeHealthRatio));
            // Lifts a downed prisoner back up; a healthy one keeps their health.
            player.setHealth(Math.max(player.health(), Math.max(1, player.maxHealth() * ratio)));
        }
        ctx.custody().write(store);
        audit.record(AuditActions.JAIL_RELEASE, "system", "", player.name(), uuidOf(player),
                AuditResults.SUCCESS, "canonical_jail_cleared");
        return true;
    }

    /**
     * Resolves an incapacitated or temporarily arrested state when an
     * authorized transport happens.
     */
    public boolean resolveDowned(PlayerGateway player, String destination) {
        var store = store();
        importLegacyProjections(store);
        String playerKey = key(player);
        var record = store.downed.get(playerKey);
        var canonical = store.states.get(playerKey);
        boolean jailDelivery = "PRISON".equals(destination);
        boolean alreadyJailed = jailDelivery && canonical != null
                && canonical.custody == CustodyStatus.JAILED;
        boolean canonicalArrest = jailDelivery && canonical != null
                && canonical.custody == CustodyStatus.ARRESTED;
        if (record == null && !canonicalArrest && !alreadyJailed) return false;
        if (canonicalArrest) {
            long at = now();
            var transition = new CustodyTransition(
                    "rp007:resolve:" + playerKey + ":PRISON",
                    CustodyTransition.Action.DELIVER_TO_JAIL, at,
                    "system", "", "prison",
                    StateProvider.SYSTEM, "prison", 0);
            var result = CustodyTransitionEngine.apply(canonical, transition, ctx.policies());
            if (!result.ok() && !result.idempotent()) return false;
        }
        store.downed.remove(playerKey);
        ctx.custody().write(store);
        player.closeMenu();
        audit.record(AuditActions.DOWNED_TRANSPORT, player.name(), uuidOf(player),
                player.name(), uuidOf(player), AuditResults.SUCCESS,
                "destination=" + destination + " reason="
                        + (record == null ? "canonical_custody" : record.reason));
        return true;
    }

    /** Starts one server-authorized carry using the canonical state machine. */
    @Override
    public boolean startCarry(PlayerGateway carrier, PlayerGateway target) {
        if (carrier == null || target == null || !carrier.isOnline() || !target.isOnline()) {
            if (carrier != null) carrier.refuse("straja.custody.transport_online", "straja.remedy.retry");
            return false;
        }
        if (key(carrier).equals(key(target))) {
            carrier.refuse("straja.custody.carry_self", "straja.remedy.fix_retry");
            return false;
        }
        if (actionBlocked(carrier, "carry")) return false;
        if (carrier.isPassenger() || carrier.hasPassenger(target.uuid()) || target.isPassenger()) {
            carrier.refuse("straja.custody.carry_overlap", "straja.remedy.wait");
            return false;
        }

        var store = store();
        importLegacyProjections(store);
        String targetKey = key(target);
        var state = store.states.get(targetKey);
        if (state == null || (state.condition != PlayerCondition.DOWNED
                && state.condition != PlayerCondition.UNCONSCIOUS_CUSTODY
                && state.condition != PlayerCondition.CONSCIOUS_RESTRAINED)) {
            carrier.refuse("straja.custody.carry_state", "straja.remedy.fix_retry");
            return false;
        }
        if (state.transport != TransportStatus.NONE) {
            carrier.refuse("straja.custody.already_carried", "straja.remedy.retry");
            return false;
        }

        long at = now();
        var transition = new CustodyTransition(
                "carry:start:" + targetKey + ":" + at + ":" + uuidOf(carrier),
                CustodyTransition.Action.START_CARRY, at, uuidOf(carrier), uuidOf(carrier),
                "", StateProvider.NATIVE, "carry", 0);
        var result = CustodyTransitionEngine.apply(state, transition, ctx.policies());
        if (!result.ok() && !result.idempotent()) {
            carrier.refuse("straja.custody.carry_refused", "straja.remedy.retry", result.code());
            return false;
        }
        if (!target.startRiding(carrier.uuid())) {
            stopCarriedState(store, state, uuidOf(carrier), "mount_failed");
            ctx.custody().write(store);
            carrier.refuse("straja.custody.carry_sync", "straja.remedy.retry");
            audit.record(AuditActions.CARRY_START, carrier.name(), uuidOf(carrier),
                    target.name(), uuidOf(target), AuditResults.REFUSED, "mount_failed");
            return false;
        }

        ctx.custody().write(store);
        target.tell(Tr.t("You are being carried by %s. Your unconscious timer is paused for now.",
                carrier.name()));
        carrier.tell(Tr.t("You are carrying %s.", target.name()));
        audit.record(AuditActions.CARRY_START, carrier.name(), uuidOf(carrier),
                target.name(), uuidOf(target), AuditResults.SUCCESS,
                "deadline=" + state.transportDeadlineAt);
        return true;
    }

    /** Drops a carried target, or ends carry from a lifecycle recovery path. */
    @Override
    public boolean dropCarry(PlayerGateway carrier, PlayerGateway target, String reason) {
        if (target == null) return false;
        var store = store();
        importLegacyProjections(store);
        String targetKey = key(target);
        var state = store.states.get(targetKey);
        if (state == null || state.transport != TransportStatus.CARRIED) return false;
        String expectedCarrier = state.carrierId == null ? "" : state.carrierId;
        if (carrier != null && !expectedCarrier.equals(uuidOf(carrier))) {
            carrier.refuse("straja.custody.not_carrier", "straja.remedy.fix_retry");
            return false;
        }
        if (target.isOnline()) target.stopRiding();
        boolean changed = stopCarriedState(store, state,
                carrier == null ? "system" : uuidOf(carrier),
                reason == null ? "manual_drop" : reason);
        if (!changed) return false;
        ctx.custody().write(store);
        target.tell(Tr.t("You were put down and return to your custody state."));
        if (carrier != null) carrier.tell(Tr.t("You put down %s.", target.name()));
        audit.record(AuditActions.CARRY_STOP, carrier == null ? "system" : carrier.name(),
                carrier == null ? "" : uuidOf(carrier), target.name(), uuidOf(target),
                AuditResults.SUCCESS, reason == null ? "manual_drop" : reason);
        return true;
    }

    /** Starts a bounded, server-authorized resuscitation of a nearby downed player. */
    @Override
    public boolean startResuscitation(PlayerGateway rescuer, PlayerGateway target) {
        if (rescuer == null || target == null || !rescuer.isOnline() || !target.isOnline()) {
            if (rescuer != null) rescuer.refuse("straja.custody.rez_online", "straja.remedy.retry");
            return false;
        }
        if (key(rescuer).equals(key(target))) {
            rescuer.refuse("straja.custody.revive_self", "straja.remedy.fix_retry");
            return false;
        }
        if (actionBlocked(rescuer, "resuscitate")) return false;
        if (!nearby(rescuer, target)) {
            rescuer.refuse("straja.custody.revive_far", "straja.remedy.retry");
            return false;
        }

        var store = store();
        importLegacyProjections(store);
        String targetKey = key(target);
        CustodyState state = store.states.get(targetKey);
        if (state == null || state.condition != PlayerCondition.DOWNED
                || state.custody != CustodyStatus.FREE
                || state.restraint != RestraintStatus.NONE
                || state.transport != TransportStatus.NONE
                || state.resuscitatorId != null && !state.resuscitatorId.isBlank()) {
            rescuer.refuse("straja.custody.revive_state", "straja.remedy.wait");
            return false;
        }
        if (!downedAtRecordedLocation(target, store)) {
            rescuer.refuse("straja.custody.revive_moved", "straja.remedy.retry");
            return false;
        }
        long at = now();
        var result = CustodyTransitionEngine.apply(state,
                new CustodyTransition("resus:start:" + targetKey + ":" + at + ":" + uuidOf(rescuer),
                        CustodyTransition.Action.START_RESUSCITATION, at, uuidOf(rescuer),
                        "", "", StateProvider.NATIVE, "resuscitation", 0),
                ctx.policies());
        if (!result.ok() && !result.idempotent()) {
            rescuer.refuse("straja.custody.revive_refused", "straja.remedy.retry", result.code());
            return false;
        }
        store.states.put(targetKey, state);
        ctx.custody().write(store);
        target.setHealth(1);
        target.closeMenu();
        target.tell(Tr.t("The revival has started. Do not move, help is on the way."));
        rescuer.tell(Tr.t("You are reviving %s. Stay close until it finishes.", target.name()));
        audit.record(AuditActions.RESUSCITATION_START, rescuer.name(), uuidOf(rescuer),
                target.name(), uuidOf(target), AuditResults.SUCCESS,
                "deadline=" + state.resuscitationDeadlineAt);
        return true;
    }

    /** Advances resuscitation progress; completion restores controlled health exactly once. */
    @Override
    public boolean advanceResuscitation(PlayerGateway rescuer, PlayerGateway target, int progress) {
        if (rescuer == null || target == null || !rescuer.isOnline() || !target.isOnline()) return false;
        if (progress < 0 || progress > 100) return false;
        var store = store();
        importLegacyProjections(store);
        String targetKey = key(target);
        CustodyState state = store.states.get(targetKey);
        if (state == null || state.condition != PlayerCondition.RESUSCITATING
                || !uuidOf(rescuer).equals(state.resuscitatorId)) return false;
        String interruption = resuscitationInterruptionReason(rescuer, target, store, state);
        if (interruption != null) {
            interruptResuscitation(store, state, target, rescuer, interruption);
            ctx.custody().write(store);
            return false;
        }

        long at = now();
        var result = CustodyTransitionEngine.apply(state,
                new CustodyTransition("resus:advance:" + targetKey + ":" + at + ":" + progress,
                        CustodyTransition.Action.ADVANCE_RESUSCITATION, at, uuidOf(rescuer),
                        "", "", StateProvider.NATIVE, "resuscitation", progress),
                ctx.policies());
        if (!result.ok() && !result.idempotent()) return false;
        boolean completed = state.condition == PlayerCondition.ALIVE;
        if (completed) {
            store.downed.remove(targetKey);
            double ratio = Math.max(0.1, Math.min(1, ctx.policies().downedWakeHealthRatio));
            target.setHealth(Math.max(1, target.maxHealth() * ratio));
            target.closeMenu();
            target.tell(Tr.t("The revival worked. You can act again."));
            rescuer.tell(Tr.t("%s has recovered.", target.name()));
            audit.record(AuditActions.RESUSCITATION_COMPLETE, rescuer.name(), uuidOf(rescuer),
                    target.name(), uuidOf(target), AuditResults.SUCCESS, "progress=" + progress);
        }
        ctx.custody().write(store);
        return true;
    }

    private boolean nearby(PlayerGateway first, PlayerGateway second) {
        if (!first.dimension().equals(second.dimension())) return false;
        double dx = first.x() - second.x();
        double dy = first.y() - second.y();
        double dz = first.z() - second.z();
        double reach = ctx.policies().resuscitationDistance;
        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    private boolean downedAtRecordedLocation(PlayerGateway target, CustodyStore store) {
        var record = store.downed.get(key(target));
        return record != null && target.dimension().equals(record.dimension)
                && Math.abs(target.x() - record.x) + Math.abs(target.y() - record.y)
                + Math.abs(target.z() - record.z) <= 0.05;
    }

    private String resuscitationInterruptionReason(PlayerGateway rescuer, PlayerGateway target,
                                                    CustodyStore store, CustodyState state) {
        if (!rescuer.isOnline()) return "rescuer_logout";
        if (!target.isOnline()) return "target_logout";
        if (!nearby(rescuer, target)) return "distance_or_dimension";
        if (!downedAtRecordedLocation(target, store)) return "target_moved";
        return null;
    }

    /** Interrupts one active resuscitation and resumes the paused downed timer. */
    private boolean interruptResuscitation(CustodyStore store, CustodyState state,
                                           PlayerGateway target, PlayerGateway rescuer,
                                           String reason) {
        long at = now();
        var result = CustodyTransitionEngine.apply(state,
                new CustodyTransition("resus:interrupt:" + state.playerId + ":" + at + ":"
                        + (reason == null ? "recovery" : reason),
                        CustodyTransition.Action.INTERRUPT_RESUSCITATION, at, "system",
                        "", "", StateProvider.SYSTEM, reason == null ? "recovery" : reason, 0),
                ctx.policies());
        if (!result.ok() && !result.idempotent()) return false;
        if (target != null && target.isOnline()) {
            target.setHealth(1);
            target.tell(Tr.t("The revival was interrupted. You are still unconscious."));
        }
        if (rescuer != null && rescuer.isOnline()) {
            rescuer.tell(Tr.t("The revival was interrupted: %s.", reason));
        }
        audit.record(AuditActions.RESUSCITATION_INTERRUPT,
                rescuer == null ? "system" : rescuer.name(),
                rescuer == null ? "" : uuidOf(rescuer),
                state.playerName, state.playerUuid, AuditResults.SUCCESS, reason);
        return true;
    }

    private boolean interruptResuscitationsInvolving(CustodyStore store, PlayerGateway player,
                                                      String reason) {
        if (player == null) return false;
        String playerKey = key(player);
        String playerUuid = uuidOf(player);
        boolean changed = false;
        for (var entry : new ArrayList<>(store.states.entrySet())) {
            var state = entry.getValue();
            if (state == null || state.condition != PlayerCondition.RESUSCITATING
                    || (!playerKey.equals(entry.getKey()) && !playerUuid.equals(state.resuscitatorId))) {
                continue;
            }
            var target = findStored(state.playerUuid, state.playerName);
            var rescuer = findStored(state.resuscitatorId, "");
            if (interruptResuscitation(store, state, target, rescuer, reason)) changed = true;
        }
        return changed;
    }

    private boolean interruptAllResuscitations(CustodyStore store, String reason) {
        boolean changed = false;
        for (var state : new ArrayList<>(store.states.values())) {
            if (state != null && state.condition == PlayerCondition.RESUSCITATING) {
                var target = findStored(state.playerUuid, state.playerName);
                var rescuer = findStored(state.resuscitatorId, "");
                if (interruptResuscitation(store, state, target, rescuer, reason)) changed = true;
            }
        }
        return changed;
    }

    private boolean processResuscitations(CustodyStore store) {
        boolean changed = false;
        for (var state : new ArrayList<>(store.states.values())) {
            if (state == null || state.condition != PlayerCondition.RESUSCITATING) continue;
            var target = findStored(state.playerUuid, state.playerName);
            var rescuer = findStored(state.resuscitatorId, "");
            String reason = target == null || rescuer == null
                    ? "participant_unavailable"
                    : resuscitationInterruptionReason(rescuer, target, store, state);
            if (reason != null && interruptResuscitation(store, state, target, rescuer, reason)) {
                changed = true;
                continue;
            }
            if (target != null) {
                target.setHealth(1);
                target.closeMenu();
                target.applyEffect("minecraft:slowness",
                        Math.max(20, ctx.policies().downedSlownessTicks),
                        ctx.policies().downedSlownessAmplifier);
            }
        }
        return changed;
    }

    /**
     * Baton and whip strike semantics. Both are deliberately the same
     * non-lethal custody flow; the event adapter computes whether the incoming
     * damage would be lethal and this returns what the adapter must do.
     */
    public DamageDecision batonStrike(PlayerGateway issuer, PlayerGateway target,
                                      double targetHealth, double targetAbsorption, double damage) {
        var held = issuer.mainHand();
        boolean baton = !held.isEmpty() && BATON.equals(held.id());
        boolean whip = !held.isEmpty() && WHIP.equals(held.id());
        if (!baton && !whip) {
            return new DamageDecision(DamageAction.NOT_BATON, "not_baton");
        }
        String weapon = whip ? Tr.t("The whip") : Tr.t("The baton");
        String weaponLower = whip ? Tr.t("the whip") : Tr.t("the baton");
        String auditAction = whip ? AuditActions.WHIP_KNOCKOUT : AuditActions.BATON_KNOCKOUT;
        if (!enforcementGuard(issuer)) {
            issuer.refuse("straja.custody.item_active_only", "straja.remedy.duty", weapon);
            return new DamageDecision(DamageAction.CANCEL, "issuer_not_active_guard");
        }
        if (!players.hasCapability(issuer, Capability.USE_BATON)) {
            issuer.refuse("straja.custody.weapon_rank", "straja.remedy.instructor", weapon);
            return new DamageDecision(DamageAction.CANCEL, "issuer_rank_not_authorized");
        }
        if (isCuffed(target)) {
            issuer.refuse("straja.custody.already_cuffed_flow", "straja.remedy.fix_retry", target.name(), weaponLower);
            return new DamageDecision(DamageAction.CANCEL, "already_cuffed");
        }
        if (isBound(target)) {
            issuer.refuse("straja.custody.already_tied", "straja.remedy.fix_retry", target.name(), weaponLower);
            return new DamageDecision(DamageAction.CANCEL, "already_bound");
        }
        if (isDowned(target)) {
            issuer.refuse("straja.custody.already_downed", "straja.remedy.wait", target.name());
            audit.record(auditAction, issuer.name(), uuidOf(issuer),
                    target.name(), uuidOf(target), AuditResults.REFUSED, "already_downed");
            return new DamageDecision(DamageAction.CANCEL, "already_downed");
        }
        boolean lethal = targetHealth > 0 && damage >= targetHealth + targetAbsorption;
        if (!lethal) {
            // Non-lethal hit passes through; the adapter caps damage so a baton
            // hit alone can never drop the target below 1 health.
            return new DamageDecision(DamageAction.ALLOW_NONLETHAL, "nonlethal");
        }
        // Lethal strike is converted into a knockout.
        target.setHealth(1);
        startDowned(target, issuer, whip ? "whip_lethal_hit" : "baton_lethal_hit");
        if (!hasItem(issuer, CUFFS)) {
            issuer.refuse("straja.custody.ko_no_cuffs", "straja.remedy.jailer");
            target.tell(Tr.t("%s knocked you down, but the guard had no Handcuffs available.", weapon));
            audit.record(auditAction, issuer.name(), uuidOf(issuer),
                    target.name(), uuidOf(target), AuditResults.SUCCESS, "no_cuffs_available");
            return new DamageDecision(DamageAction.CANCEL, "no_cuffs_available");
        }
        requestSurrender(issuer, target);
        return new DamageDecision(DamageAction.CANCEL, "surrender_requested");
    }

    /** Maximum baton/whip damage so the hit never kills on its own. */
    public double capBatonDamage(double health, double absorption) {
        return Math.max(0, health + absorption - 1);
    }

    /**
     * Resolves one potentially lethal event and starts Straja downed only when
     * Straja is the selected owner. Provider flags are supplied by optional
     * compatibility adapters; false is the safe absence case.
     */
    @Override
    public LethalEventResolver.Decision resolveLethalEvent(
            PlayerGateway target,
            PlayerGateway source,
            DamageCategory category,
            boolean explicitHardKill,
            boolean vampireEligible,
            boolean vampireDbnoActive,
            boolean causedByPerson) {
        if (target == null) {
            return LethalEventResolver.resolve(null, ctx.policies());
        }
        var store = store();
        String targetKey = key(target);
        if (endRecordedDeath(store, target)) ctx.custody().write(store);
        CustodyState state = store.states.get(targetKey);
        if (state == null) {
            state = newCanonicalState(target);
            if (store.downed.containsKey(targetKey)) {
                state.condition = PlayerCondition.DOWNED;
            }
            var cuffed = store.cuffed.containsKey(targetKey);
            var bound = store.bound.containsKey(targetKey);
            if (cuffed) {
                state.custody = CustodyStatus.ARRESTED;
                state.restraint = RestraintStatus.CUFFED;
            } else if (bound) {
                state.custody = CustodyStatus.HOSTAGE;
                state.restraint = RestraintStatus.ROPE_BOUND;
            }
        }
        var context = new LethalEventResolver.Context(
                state.condition, state.custody, state.restraint, category,
                explicitHardKill, vampireEligible, vampireDbnoActive, causedByPerson);
        var decision = LethalEventResolver.resolve(context, ctx.policies());
        if (decision.outcome() != LethalEventResolver.Outcome.STRAJA_DOWNED) {
            audit.record(AuditActions.LETHAL_RESOLVE,
                    source == null ? "system" : source.name(),
                    source == null ? "" : uuidOf(source),
                    target.name(), uuidOf(target), decision.outcome().name(),
                    "code=" + decision.code());
            return decision;
        }
        var record = startDowned(target, source, "lethal_damage");
        if (record == null) {
            decision = new LethalEventResolver.Decision(
                    LethalEventResolver.Outcome.VANILLA_DEATH,
                    "STRAJA_DOWNED_TRANSITION_FAILED",
                    false);
        }
        audit.record(AuditActions.LETHAL_RESOLVE,
                source == null ? "system" : source.name(),
                source == null ? "" : uuidOf(source),
                target.name(), uuidOf(target), decision.outcome().name(),
                "code=" + decision.code());
        return decision;
    }

    // ------------------------------------------------------------ action locks

    /** True when the action must be cancelled (cuffed/bound/downed lock). */
    public boolean actionBlocked(PlayerGateway player, String action) {
        var store = store();
        String playerKey = key(player);
        if (store.downed.containsKey(playerKey)) {
            if (!ctx.policies().downedActionLock) return false;
            var record = store.downed.get(playerKey);
            if (now() - record.lastBlockedNoticeAt >= 5000) {
                record.lastBlockedNoticeAt = now();
                ctx.custody().write(store);
                player.refuse("straja.custody.downed_blocked", "straja.remedy.wait");
            }
            player.closeMenu();
            return true;
        }
        if ((store.cuffed.containsKey(playerKey) && ctx.policies().cuffActionLock)
                || (store.bound.containsKey(playerKey) && ctx.policies().restraintActionLock)) {
            var bound = store.bound.get(playerKey);
            var cuffed = store.cuffed.get(playerKey);
            long last = bound != null ? bound.lastBlockedNoticeAt
                    : cuffed != null ? cuffed.lastBlockedNoticeAt : 0;
            if (now() - last >= 5000) {
                if (bound != null) bound.lastBlockedNoticeAt = now();
                if (cuffed != null) cuffed.lastBlockedNoticeAt = now();
                ctx.custody().write(store);
                player.refuse(bound != null
                        ? "straja.custody.bound_interact"
                        : "straja.custody.cuffed_interact",
                        "straja.remedy.jailer");
            }
            player.closeMenu();
            return true;
        }
        return false;
    }

    public void cuffStatus(PlayerGateway player) {
        var record = store().cuffed.get(key(player));
        if (record == null) player.refuse("straja.custody.self_not_cuffed", "straja.remedy.fix_retry");
        else player.refuse("straja.custody.cuffed_by_other", "straja.remedy.jailer", record.issuer);
    }

    public void downedStatus(PlayerGateway player) {
        var record = downedRecord(player);
        if (record == null) player.refuse("straja.custody.self_not_downed", "straja.remedy.fix_retry");
        else player.tell(Tr.t("You are unconscious until %s, where you passed out.", record.wakesAt));
    }

    // ------------------------------------------------------------ tick

    private void applyCuffSlowness(PlayerGateway player) {
        player.applyEffect("minecraft:slowness",
                Math.max(20, ctx.policies().cuffSlownessTicks), ctx.policies().cuffSlownessAmplifier);
    }

    /**
     * Releases a cuff whose issuer no longer has authority. Hidden items are
     * restored immediately or queued by UUID, and the transition is audited.
     */
    private void recoverCuff(CustodyStore store, CustodyStore.CuffRecord record,
                             PlayerGateway target) {
        String playerKey = record.targetUuid == null || record.targetUuid.isEmpty()
                ? PlayerService.canon(record.target) : record.targetUuid;
        recoverCanonicalRestraint(store, playerKey, "issuer_recovery");
        if (target != null) {
            restoreCuffedHand(store, target, record);
            target.refuse("straja.custody.released_issuer", "straja.remedy.retry");
        } else if (record.hiddenItemId != null && !record.hiddenItemId.isEmpty()
                && record.targetUuid != null && !record.targetUuid.isEmpty()) {
            var pending = new CustodyStore.PendingItem();
            pending.itemId = record.hiddenItemId;
            pending.count = record.hiddenItemCount;
            pending.data = record.hiddenItemData;
            pending.name = record.hiddenItemName;
            store.pendingItems.computeIfAbsent(record.targetUuid, k -> new ArrayList<>()).add(pending);
        }
        String targetKey = record.targetUuid == null || record.targetUuid.isEmpty()
                ? PlayerService.canon(record.target) : record.targetUuid;
        store.cuffed.remove(targetKey);
        store.bound.remove(targetKey);
        store.headSacks.remove(targetKey);
        if (target != null) restraintReleasedHook.accept(findStored(record.issuerUuid, record.issuer), target);
        audit.record(AuditActions.CUFF_RECOVERY, record.issuer, record.issuerUuid,
                record.target, record.targetUuid, AuditResults.SUCCESS, "issuer_no_longer_eligible");
    }

    private boolean issuerStillEligible(CustodyStore.CuffRecord record) {
        // Legacy records without a stable issuer identity cannot be safely
        // attributed to an eligible guard. Recover them closed rather than
        // leaving a restraint active indefinitely.
        return issuerEligible(record.issuer, record.issuerUuid);
    }

    /**
     * #231: a prisoner registered IN_CELL or IN_CAMP is detained, not
     * escorted — the bounty tether must not drag them out of custody.
     */
    private static boolean detained(
            com.dwurdy.straja.domain.model.PrisonerRegisterStore registerView,
            CustodyStore.BoundRecord record) {
        var inmate = registerView == null
                || record.targetUuid == null || record.targetUuid.isEmpty()
                ? null : registerView.prisoner(record.targetUuid);
        return inmate != null
                && (inmate.status == com.dwurdy.straja.domain.model.PrisonerStatus.IN_CELL
                        || inmate.status == com.dwurdy.straja.domain.model.PrisonerStatus.IN_CAMP);
    }

    /** A downed record that cannot be safely applied is discarded closed. */
    private static boolean malformedDowned(CustodyStore.DownedRecord record) {
        return record == null
                || (blank(record.targetUuid) && blank(record.target))
                || blank(record.dimension)
                || !Double.isFinite(record.x) || !Double.isFinite(record.y)
                || !Double.isFinite(record.z)
                || record.wakesAt <= 0;
    }

    /** Per-tick custody maintenance: expiry, distance break, effects, wake. */
    public void tick() {
        var store = store();
        var carried = carriedSnapshots(store);
        boolean changed = processCanonicalDeadlines(store);
        changed |= reconcileCarried(store, carried);
        changed |= processResuscitations(store);
        for (var entry : new java.util.ArrayList<>(store.cuffRequests.entrySet())) {
            var request = entry.getValue();
            if (request == null || blank(request.id)) {
                store.cuffRequests.remove(entry.getKey());
                audit.record(AuditActions.CUSTODY_RECOVERY, "", "", "", "",
                        AuditResults.SUCCESS, "malformed_record kind=request key=" + entry.getKey());
                changed = true;
            } else if (request.expiresAt <= now()) {
                store.cuffRequests.remove(entry.getKey());
                changed = true;
            }
        }

        // Withheld release items retry delivery whenever the owner is online.
        if (!store.pendingItems.isEmpty()) {
            for (var p : ctx.server().onlinePlayers()) {
                if (store.pendingItems.containsKey(key(p))
                        && deliverPendingItems(store, p)) changed = true;
            }
        }

        // One register read per tick: hook writes during this loop only touch
        // records whose cuff entries are removed in the same pass, so a
        // shared snapshot stays accurate for the detained checks below.
        var registerView = store.cuffed.isEmpty() && store.bound.isEmpty()
                ? null : ctx.prisonerRegister().read();
        for (var entry : new java.util.ArrayList<>(store.cuffed.entrySet())) {
            var record = entry.getValue();
            if (record == null || (blank(record.targetUuid) && blank(record.target))) {
                store.cuffed.remove(entry.getKey());
                audit.record(AuditActions.CUSTODY_RECOVERY, "", "", "", "",
                        AuditResults.SUCCESS, "malformed_record kind=cuffed key=" + entry.getKey());
                changed = true;
                continue;
            }
            var target = findStored(record.targetUuid, record.target);
            if (!issuerStillEligible(record)) {
                recoverCuff(store, record, target);
                store.cuffed.remove(entry.getKey());
                changed = true;
                continue;
            }
            if (target == null) continue;
            var issuer = findStored(record.issuerUuid, record.issuer);
            // A prisoner registered IN_CELL or IN_CAMP is detained, not
            // escorted: the tether must not drag them out of custody toward
            // the cuffing officer (detention outranks the restraint).
            var inmate = registerView == null
                    || record.targetUuid == null || record.targetUuid.isEmpty()
                    ? null : registerView.prisoner(record.targetUuid);
            boolean detained = inmate != null
                    && (inmate.status == com.dwurdy.straja.domain.model.PrisonerStatus.IN_CELL
                            || inmate.status == com.dwurdy.straja.domain.model.PrisonerStatus.IN_CAMP);
            // Cuffed suspects cannot sprint, escorted or not.
            target.setSprinting(false);
            if (issuer == null || !issuer.dimension().equals(target.dimension())) {
                // M4: officer offline/dead/other dimension — the tether is
                // broken. Log the escape window once; the restraint stays on
                // (a cuffed fugitive remains restrained until released).
                if (!detained && record.escortLostAt == null) {
                    record.escortLostAt = now();
                    audit.record(AuditActions.CUFF_TETHER, record.issuer, record.issuerUuid,
                            target.name(), record.targetUuid, AuditResults.SUCCESS,
                            "escort_lost reason="
                                    + (issuer == null ? "officer_missing" : "dimension"));
                    changed = true;
                }
            } else {
                if (record.escortLostAt != null) {
                    record.escortLostAt = null;
                    changed = true;
                }
                // Escort restrictions: the tether drags or halts the suspect
                // past the leash radius (AT8).
                if (detained) {
                    hideCuffedHand(target, record);
                    target.closeMenu();
                    applyCuffSlowness(target);
                    continue;
                }
                double maxDistance = Math.max(8, record.maxDistance);
                double tether = Math.max(2.0, ctx.policies().escortTetherRadius);
                double clamp = Math.max(tether, ctx.policies().escortTeleportDistance);
                double dx = target.x() - issuer.x();
                double dy = target.y() - issuer.y();
                double dz = target.z() - issuer.z();
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                boolean farAway = dist > maxDistance;
                if (farAway) {
                    if (record.outOfRangeAt == null) {
                        record.outOfRangeAt = now();
                        target.tell(Tr.t("The handcuffs are loosening: you are too far from the guard."));
                        changed = true;
                    } else if (now() - record.outOfRangeAt
                            >= Math.max(1, ctx.policies().cuffBreakGraceSeconds) * 1000L) {
                        if (!transferBreakGate.apply(record.targetUuid)) {
                            // FUN-8: a chained transfer outside a risk zone
                            // cannot part by distance — the window re-arms.
                            record.outOfRangeAt = now();
                            changed = true;
                        } else {
                            recoverCanonicalRestraint(store, entry.getKey(), "distance_timeout");
                            restoreCuffedHand(store, target, record);
                            store.cuffed.remove(entry.getKey());
                            restraintReleasedHook.accept(issuer, target);
                            target.tell(Tr.t("The handcuffs broke after you left the guard's range."));
                            issuer.tell(Tr.t("%s left the handcuffs' range; they broke.",
                                    target.name()));
                            audit.record(AuditActions.CUFF_EXPIRE, issuer.name(), record.issuerUuid,
                                    target.name(), record.targetUuid, AuditResults.SUCCESS,
                                    "distance_timeout distance=" + (int) maxDistance);
                            changed = true;
                            continue;
                        }
                    }
                } else if (record.outOfRangeAt != null) {
                    record.outOfRangeAt = null;
                    changed = true;
                }
                if (!farAway && dist > tether) {
                    if (dist > clamp) {
                        // Lost contact (teleport, lag, dimension hop): snap the
                        // prisoner back to the officer instead of letting the
                        // leash stretch silently.
                        target.teleport(issuer.dimension(), issuer.x(), issuer.y(), issuer.z());
                        audit.record(AuditActions.CUFF_TETHER, issuer.name(), record.issuerUuid,
                                target.name(), record.targetUuid, AuditResults.SUCCESS,
                                "teleport_clamp distance=" + (int) dist);
                    } else {
                        // Drag: a shove toward the officer proportional to
                        // leash slack — halted prisoners get pulled back in.
                        target.setVelocity(-dx / dist * 0.6,
                                dy > 0.6 ? 0.35 : 0.0,
                                -dz / dist * 0.6);
                    }
                }
            }
            hideCuffedHand(target, record);
            target.closeMenu();
            applyCuffSlowness(target);
        }

        for (var entry : new java.util.ArrayList<>(store.bound.entrySet())) {
            var record = entry.getValue();
            if (record == null || (blank(record.targetUuid) && blank(record.target))) {
                store.bound.remove(entry.getKey());
                audit.record(AuditActions.CUSTODY_RECOVERY, "", "", "", "",
                        AuditResults.SUCCESS, "malformed_record kind=bound key=" + entry.getKey());
                changed = true;
                continue;
            }
            var target = findStored(record.targetUuid, record.target);
            if (target == null) continue;
            target.closeMenu();
            target.applyEffect("minecraft:slowness",
                    Math.max(20, ctx.policies().ropeSlownessTicks), ctx.policies().ropeSlownessAmplifier);
            // #231: a bounty-capture rope tethers the captive to the hunter —
            // civilian-grade escort: drag, snap-back, and a longer break
            // grace before the rope gives and the captive walks free.
            if (bounties != null
                    && BountyService.BOUNTY_CAPTURE_REASON.equals(record.reason)
                    && !detained(registerView, record)) {
                var hunter = findStored(record.issuerUuid, record.issuer);
                if (hunter == null || !hunter.dimension().equals(target.dimension())) {
                    if (record.escortLostAt == 0) {
                        record.escortLostAt = now();
                        audit.record(AuditActions.BOUNTY_ESCORT, record.issuer, record.issuerUuid,
                                target.name(), record.targetUuid, AuditResults.SUCCESS,
                                "escort_lost reason="
                                        + (hunter == null ? "hunter_missing" : "dimension"));
                        changed = true;
                    } else if (now() - record.escortLostAt
                            >= Math.max(1, ctx.policies().bountyBreakGraceSeconds) * 1000L) {
                        // Hunter gone past the break grace: the rope slips and
                        // the captive is free to be re-hunted.
                        store.bound.remove(entry.getKey());
                        target.tell(Tr.t("The hunter is gone; the rope gave way."));
                        audit.record(AuditActions.BOUNTY_ESCORT, record.issuer, record.issuerUuid,
                                target.name(), record.targetUuid, AuditResults.SUCCESS,
                                "escort_lost_timeout");
                        changed = true;
                        continue;
                    }
                } else {
                    if (record.escortLostAt != 0) {
                        record.escortLostAt = 0;
                        changed = true;
                    }
                    double tether = Math.max(2.0, ctx.policies().bountyTetherRadius);
                    double clamp = Math.max(tether, ctx.policies().bountyTeleportDistance);
                    double dx = target.x() - hunter.x();
                    double dy = target.y() - hunter.y();
                    double dz = target.z() - hunter.z();
                    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (dist > clamp * 2) {
                        // Far past any sane leash: the rope parts.
                        if (record.outOfRangeAt == 0) {
                            record.outOfRangeAt = now();
                            changed = true;
                        } else if (now() - record.outOfRangeAt
                                >= Math.max(1, ctx.policies().bountyBreakGraceSeconds) * 1000L) {
                            store.bound.remove(entry.getKey());
                            target.tell(Tr.t("The rope snapped: you escaped the hunter."));
                            hunter.tell(Tr.t("%s escaped you: the rope snapped at a distance.", target.name()));
                            audit.record(AuditActions.BOUNTY_ESCORT, record.issuer, record.issuerUuid,
                                    target.name(), record.targetUuid, AuditResults.SUCCESS,
                                    "rope_broken distance=" + (int) dist);
                            changed = true;
                            continue;
                        }
                    } else if (record.outOfRangeAt != 0) {
                        record.outOfRangeAt = 0;
                        changed = true;
                    }
                    if (dist > tether) {
                        if (dist > clamp) {
                            target.teleport(hunter.dimension(),
                                    hunter.x(), hunter.y(), hunter.z());
                            audit.record(AuditActions.BOUNTY_ESCORT, record.issuer, record.issuerUuid,
                                    target.name(), record.targetUuid, AuditResults.SUCCESS,
                                    "teleport_clamp distance=" + (int) dist);
                        } else {
                            double nx = dx / dist, ny = dy / dist, nz = dz / dist;
                            double pull = Math.min(dist - tether, 1.5);
                            target.teleport(hunter.dimension(),
                                    target.x() - nx * pull,
                                    target.y() - ny * pull,
                                    target.z() - nz * pull);
                        }
                    }
                }
            }
        }
        for (var entry : new java.util.ArrayList<>(store.headSacks.entrySet())) {
            var record = entry.getValue();
            boolean malformed = record == null
                    || (blank(record.targetUuid) && blank(record.target));
            boolean badIssuer = !malformed
                    && !validRestraintIdentity(record.issuer, record.issuerUuid);
            boolean orphan = !store.cuffed.containsKey(entry.getKey())
                    && !store.bound.containsKey(entry.getKey());
            if (malformed || badIssuer || orphan) {
                store.headSacks.remove(entry.getKey());
                audit.record(AuditActions.CUSTODY_RECOVERY,
                        record == null ? "" : record.issuer,
                        record == null ? "" : record.issuerUuid, "", "",
                        AuditResults.SUCCESS, (malformed ? "malformed_record kind=head_sack"
                                : badIssuer ? "ineligible_issuer kind=head_sack"
                                : "orphan_head_sack")
                                + " key=" + entry.getKey());
                changed = true;
                continue;
            }
            var target = findStored(record.targetUuid, record.target);
            if (target == null) continue;
            target.applyEffect("minecraft:blindness",
                    Math.max(20, ctx.policies().headSackBlindnessTicks), 0);
        }
        for (var entry : new java.util.ArrayList<>(store.downed.entrySet())) {
            var record = entry.getValue();
            if (malformedDowned(record)) {
                store.downed.remove(entry.getKey());
                audit.record(AuditActions.CUSTODY_RECOVERY, "", "", "", "",
                        AuditResults.SUCCESS, "malformed_record kind=downed key=" + entry.getKey());
                changed = true;
                continue;
            }
            var target = findStored(record.targetUuid, record.target);
            if (target == null) continue;
            var canonical = store.states.get(entry.getKey());
            if (canonical != null) {
                if (canonical.condition != PlayerCondition.DOWNED) {
                    store.downed.remove(entry.getKey());
                    changed = true;
                    continue;
                }
                if (canonical.transport != TransportStatus.NONE) {
                    // A carried ordinary downed state keeps its canonical
                    // paused timer; the legacy projection must not resolve it.
                    continue;
                }
            }
            if (now() >= record.wakesAt) {
                // Inline wake on the same store instance: a nested read/write
                // here would be clobbered by the outer store write at the end.
                if (canonical != null) {
                    var recovered = CustodyTransitionEngine.apply(canonical,
                            new CustodyTransition("legacy:wake:" + entry.getKey(),
                                    CustodyTransition.Action.RECOVER_WAKE, now(), "system", "", "",
                                    StateProvider.SYSTEM, "legacy_wake", 0),
                            ctx.policies());
                    if (!recovered.ok() && !recovered.idempotent()) continue;
                    store.states.put(entry.getKey(), canonical);
                }
                target.teleport(record.dimension, record.x, record.y, record.z);
                double ratio = Math.max(0.1, Math.min(1, ctx.policies().downedWakeHealthRatio));
                target.setHealth(Math.max(1, target.maxHealth() * ratio));
                target.closeMenu();
                target.tell(Tr.t("You recovered. You can act again."));
                store.downed.remove(entry.getKey());
                audit.record(AuditActions.DOWNED_WAKE, target.name(), uuidOf(target),
                        target.name(), uuidOf(target), AuditResults.SUCCESS, "cooldown_complete");
                changed = true;
                continue;
            }
            if (ctx.policies().downedFreezeInPlace) {
                double moved = Math.abs(target.x() - record.x) + Math.abs(target.y() - record.y)
                        + Math.abs(target.z() - record.z);
                if (moved > 0.05 || !target.dimension().equals(record.dimension)) {
                    target.teleport(record.dimension, record.x, record.y, record.z);
                }
            }
            if (target.health() <= 0 || target.health() > 1) target.setHealth(1);
            // Keep the server-issued give-up form alive while the player is
            // downed. Other menus are still closed every tick by default.
            if (!target.isActionFormOpen()) target.closeMenu();
            target.applyEffect("minecraft:slowness",
                    Math.max(20, ctx.policies().downedSlownessTicks), ctx.policies().downedSlownessAmplifier);
        }
        if (changed) ctx.custody().write(store);
        messageProjector.sync(ctx.server().onlinePlayers(), store, now());
    }

    private static String uuidOf(PlayerGateway p) {
        return p.uuid() == null ? "" : p.uuid().toString();
    }

    private static String uuidOrEmpty(PlayerGateway p) {
        return p == null || p.uuid() == null ? "" : p.uuid().toString();
    }
}
