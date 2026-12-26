package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.AudienceUseCase;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.AudienceRequest;
import com.dwurdy.straja.domain.model.AudienceStore;
import com.dwurdy.straja.domain.model.DecisionWords;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.Text;

import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/**
 * §12 audience requests: members file through the Secretary; the Comisar is
 * notified online (coalesced — one tell per cooldown, not per request) and
 * decides at the same surface. Decided outcomes reach the requester on their
 * next status check or login.
 */
public class AudienceService implements AudienceUseCase {
    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;

    public AudienceService(StrajaContext ctx, PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
    }

    private StrajaPolicies p() {
        return ctx.policies();
    }

    private long now() {
        return ctx.clock().nowMillis();
    }

    private boolean isMember(PlayerGateway player) {
        var state = players.state(player);
        return players.isCommissioner(player)
                || (state.rank >= Rank.TRAINEE.level() && !state.fired && !state.resigned);
    }

    @Override
    public List<AvailableAction> availableActions(PlayerGateway player) {
        if (!isMember(player)) return List.of();
        var actions = new ArrayList<AvailableAction>();
        boolean waiting = !ctx.audiences().read().pending().isEmpty();
        if (p().audiencesEnabled) actions.add(new AvailableAction(Action.REQUEST, ""));
        if (p().audiencesEnabled || waiting) actions.add(new AvailableAction(Action.STATUS, ""));
        if (players.isCommissioner(player) && (p().audiencesEnabled || waiting)) {
            actions.add(new AvailableAction(Action.REVIEW_LIST, ""));
            for (AudienceRequest r : ctx.audiences().read().pending()) {
                actions.add(new AvailableAction(Action.REVIEW, r.id));
            }
        }
        return List.copyOf(actions);
    }

    @Override
    public boolean request(PlayerGateway player, String reason) {
        if (!isMember(player)) {
            player.refuse("straja.audience.members_only", "straja.remedy.reception");
            return false;
        }
        if (!p().audiencesEnabled) {
            player.refuse("straja.feature.off", "straja.remedy.ask_commissioner");
            return false;
        }
        String text = Text.bounded(reason, Text.REASON_LIMIT);
        if (text.isBlank()) {
            player.refuse("straja.audience.need_reason", "straja.remedy.fix_retry");
            return false;
        }
        long now = now();
        String uuid = player.uuid().toString();
        AudienceStore store = ctx.audiences().read();
        AudienceRequest request = store.openFor(uuid);
        boolean updated = request != null;
        if (request == null) {
            request = new AudienceRequest();
            request.id = "A" + store.nextId++;
            request.requesterUuid = uuid;
            request.requesterName = player.name();
            request.createdAt = now;
            store.requests.put(request.id, request);
        }
        request.reason = text;
        request.updatedAt = now;
        request.status = AudienceRequest.PENDING;
        // Coalesced Comisar notification: one tell per cooldown window.
        store.unnotifiedCount++;
        if (now - store.lastComisarNotifiedAt >= p().audienceNotifyCooldownSeconds * 1000L) {
            notifyCommissioner(store.unnotifiedCount);
            store.unnotifiedCount = 0;
            store.lastComisarNotifiedAt = now;
        }
        ctx.audiences().write(store);
        audit.record(AuditActions.AUDIENCE_REQUEST, player.name(), uuid, request.id, uuid, AuditResults.SUCCESS,
                updated ? "reason_updated" : "filed");
        player.tell(updated
                ? Tr.t("The reason of request %s was updated.", request.id)
                : Tr.t("Audience request %s was sent to the Commissioner.", request.id));
        return true;
    }

    @Override
    public void status(PlayerGateway player) {
        if (!isMember(player)) {
            player.refuse("straja.audience.list_members", "straja.remedy.reception");
            return;
        }
        String uuid = player.uuid().toString();
        AudienceStore store = ctx.audiences().read();
        AudienceRequest open = store.openFor(uuid);
        if (open != null) {
            player.tell(Tr.t("Request %s is waiting for the Commissioner's decision: \"%s\"", open.id, open.reason));
        }
        AudienceRequest decided = store.latestDecidedFor(uuid);
        if (decided == null) {
            if (open == null) player.refuse("straja.audience.none_mine", "straja.remedy.faq");
        } else {
            deliverOutcome(store, decided, player);
        }
        ctx.audiences().write(store);
    }

    @Override
    public void listForReview(PlayerGateway player) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.audience.list_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        var pending = ctx.audiences().read().pending();
        if (pending.isEmpty()) {
            player.refuse("straja.audience.none_pending", "straja.remedy.wait");
            return;
        }
        player.tell(Tr.t("Pending audience requests: %s", pending.size()));
        for (AudienceRequest r : pending) {
            player.tell("  " + r.id + " — " + r.requesterName + ": \"" + r.reason + "\"");
        }
    }

    @Override
    public boolean resolve(PlayerGateway player, String id, String decision, String note) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.audience.decide_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        AudienceStore store = ctx.audiences().read();
        AudienceRequest request = id == null ? null : store.requests.get(id.trim());
        if (request == null || !AudienceRequest.PENDING.equals(request.status)) {
            player.refuse("straja.audience.not_pending", "straja.remedy.retry", id);
            return false;
        }
        String status;
        if (DecisionWords.is(decision, DecisionWords.AUDIENCE_RESOLVE)) {
            status = AudienceRequest.RESOLVED;
        } else if (DecisionWords.is(decision, DecisionWords.AUDIENCE_DISMISS)) {
            status = AudienceRequest.DISMISSED;
        } else {
            status = null;
        }
        if (status == null) {
            player.refuse("straja.audience.bad_decision", "straja.remedy.fix_retry");
            return false;
        }
        request.status = status;
        request.resolvedBy = player.name();
        request.resolutionNote = Text.bounded(note, Text.REASON_LIMIT);
        request.resolvedAt = now();
        request.outcomeDelivered = false;
        ctx.audiences().write(store);
        audit.record(AuditActions.AUDIENCE_REVIEW, player.name(), player.uuid().toString(),
                request.id, request.requesterUuid, AuditResults.SUCCESS, status);
        player.tell(AudienceRequest.RESOLVED.equals(status)
                ? Tr.t("Request %s was resolved.", request.id)
                : Tr.t("Request %s was rejected.", request.id));
        deliverToRequester(request.id);
        return true;
    }

    /**
     * Delegated resolution: the delegation engine resolves the request under
     * the recorded authority — no player session required. The authority must
     * still hold commissioner status at resolution time; a lost appointment
     * fails closed. {@code status} must be RESOLVED or DISMISSED.
     */
    public synchronized boolean resolveDelegated(String actorUuid, String actorName,
                                                 String id, String status, String note) {
        if (!players.isCommissioner(actorName, actorUuid == null ? null : uuid(actorUuid))) {
            return false;
        }
        if (!AudienceRequest.RESOLVED.equals(status) && !AudienceRequest.DISMISSED.equals(status)) {
            return false;
        }
        AudienceStore store = ctx.audiences().read();
        AudienceRequest request = id == null ? null : store.requests.get(id.trim());
        if (request == null || !AudienceRequest.PENDING.equals(request.status)) {
            return false;
        }
        request.status = status;
        request.resolvedBy = actorName;
        request.resolutionNote = Text.bounded(note, Text.REASON_LIMIT);
        request.resolvedAt = now();
        request.outcomeDelivered = false;
        ctx.audiences().write(store);
        audit.record(AuditActions.AUDIENCE_REVIEW, actorName, actorUuid,
                request.id, request.requesterUuid, AuditResults.SUCCESS, status);
        deliverToRequester(request.id);
        return true;
    }

    private void deliverToRequester(String requestId) {
        AudienceStore store = ctx.audiences().read();
        AudienceRequest request = store.requests.get(requestId);
        if (request == null) return;
        var requester = ctx.server().findPlayer(request.requesterUuid);
        if (requester == null) return;
        deliverOutcome(store, request, requester);
        ctx.audiences().write(store);
    }

    private static java.util.UUID uuid(String raw) {
        try {
            return java.util.UUID.fromString(raw);
        } catch (RuntimeException error) {
            return null;
        }
    }

    @Override
    public void deliverOutcome(PlayerGateway player) {
        AudienceStore store = ctx.audiences().read();
        AudienceRequest decided = store.latestDecidedFor(player.uuid().toString());
        if (decided != null && !decided.outcomeDelivered) {
            deliverOutcome(store, decided, player);
            ctx.audiences().write(store);
        }
    }

    private void deliverOutcome(AudienceStore store, AudienceRequest request,
                                PlayerGateway requester) {
        String verdict = AudienceRequest.RESOLVED.equals(request.status)
                ? Tr.t("resolved") : Tr.t("rejected");
        requester.tell(Tr.t("%sYour audience request %s was %s by the Commissioner.%s", Text.STRAJA_PREFIX,
                request.id, verdict,
                (request.resolutionNote.isBlank() ? "" : Tr.t(" Note: %s", request.resolutionNote))));
        request.outcomeDelivered = true;
    }

    private void notifyCommissioner(int newCount) {
        for (PlayerGateway online : ctx.server().onlinePlayers()) {
            if (players.isCommissioner(online)) {
                online.tell(Tr.t("%s new audience requests are waiting at the Secretary.",
                        Text.STRAJA_PREFIX + newCount));
            }
        }
    }
}
