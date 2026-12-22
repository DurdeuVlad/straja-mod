package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.EmergencyUseCase;

import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.EmergencyState;
import com.dwurdy.straja.domain.model.GuardState;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.SetupData;
import com.dwurdy.straja.domain.model.Text;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;
import com.dwurdy.straja.domain.model.Tr;

/**
 * §25 emergency system. Two mechanisms share one persisted state: a TTL-bound
 * urgency call broadcast to every online member (and delivered to late logins),
 * and a sustained emergency mode that multiplies hourly wages and requires
 * extra patrol rounds. Authority: the Comisar or an operator/console.
 */
public class EmergencyService implements EmergencyUseCase {

    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;

    public EmergencyService(StrajaContext ctx, PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
    }

    @Override
    public void alert(PlayerGateway actor, String message) {
        if (!authorized(actor)) return;
        if (message == null || message.isBlank()) {
            actor.refuse("straja.emergency.alert_usage", "straja.remedy.fix_retry");
            return;
        }
        EmergencyState state = ctx.emergency().read();
        state.urgencyMessage = message.trim();
        state.urgencyIssuedAt = now();
        state.urgencyIssuedBy = actor.name();
        ctx.emergency().write(state);
        broadcast(urgencyText(state));
        actor.tell(Tr.t("%sAlert issued (%s min): %s", Text.STRAJA_PREFIX,
                ctx.policies().emergencyUrgencyTtlMinutes, state.urgencyMessage));
        audit.record(AuditActions.EMERGENCY_ALERT, actor.name(), actor.uuid().toString(),
                actor.name(), actor.uuid().toString(), AuditResults.SUCCESS, state.urgencyMessage);
    }

    @Override
    public void clearUrgency(PlayerGateway actor) {
        if (!authorized(actor)) return;
        EmergencyState state = ctx.emergency().read();
        if (!state.urgencyLive(now(), ctx.policies().emergencyUrgencyTtlMinutes)) {
            actor.refuse("straja.emergency.none", "straja.remedy.ask_commissioner");
            return;
        }
        state.clearUrgency();
        ctx.emergency().write(state);
        broadcast(Tr.t("%sThe alert was lifted.", Text.STRAJA_PREFIX));
        audit.record(AuditActions.EMERGENCY_CLEAR, actor.name(), actor.uuid().toString(),
                actor.name(), actor.uuid().toString(), AuditResults.SUCCESS, "");
    }

    @Override
    public void start(PlayerGateway actor, Double payMultiplier, Integer rounds, String reason) {
        if (!authorized(actor)) return;
        EmergencyState state = ctx.emergency().read();
        if (state.active) {
            actor.refuse("straja.emergency.already_active", "straja.remedy.fix_retry", state.payMultiplier, state.requiredRounds);
            return;
        }
        var policies = ctx.policies();
        double multiplier = payMultiplier != null ? payMultiplier : policies.emergencyPayMultiplier;
        if (multiplier < 1.0) multiplier = 1.0;
        if (multiplier > policies.emergencyMaxPayMultiplier) multiplier = policies.emergencyMaxPayMultiplier;
        int laps = rounds != null ? rounds : policies.emergencyPatrolRounds;
        laps = Math.max(1, Math.min(laps, policies.emergencyMaxPatrolRounds));

        state.active = true;
        state.payMultiplier = multiplier;
        state.requiredRounds = laps;
        state.reason = reason == null || reason.isBlank() ? null : reason.trim();
        state.startedAt = now();
        state.startedBy = actor.name();
        ctx.emergency().write(state);
        broadcast(Tr.t("%sSTATE OF EMERGENCY activated by %s%s. Hazard pay ×%s; new patrols require %s full "
                + "rounds.", Text.STRAJA_PREFIX, actor.name(),
                (state.reason != null ? " — " + state.reason : ""), state.payMultiplier, state.requiredRounds));
        actor.tell(Tr.t("%sState of emergency active: ×%s pay, %s rounds per patrol.", Text.STRAJA_PREFIX,
                state.payMultiplier, state.requiredRounds));
        audit.record(AuditActions.EMERGENCY_START, actor.name(), actor.uuid().toString(),
                actor.name(), actor.uuid().toString(), AuditResults.SUCCESS,
                "multiplier=" + state.payMultiplier + ";rounds=" + state.requiredRounds
                        + (state.reason != null ? ";reason=" + state.reason : ""));
    }

    @Override
    public void end(PlayerGateway actor) {
        if (!authorized(actor)) return;
        EmergencyState state = ctx.emergency().read();
        if (!state.active) {
            actor.refuse("straja.emergency.inactive", "straja.remedy.ask_commissioner");
            return;
        }
        state.clearEmergency();
        ctx.emergency().write(state);
        broadcast(Tr.t("%sThe state of emergency has ended. Pay returns to the normal rate.",
                Text.STRAJA_PREFIX));
        actor.tell(Tr.t("%sState of emergency ended. Accrued balances are unchanged.",
                Text.STRAJA_PREFIX));
        audit.record(AuditActions.EMERGENCY_END, actor.name(), actor.uuid().toString(),
                actor.name(), actor.uuid().toString(), AuditResults.SUCCESS, "");
    }

    @Override
    public void status(PlayerGateway actor) {
        EmergencyState state = ctx.emergency().read();
        long now = now();
        if (state.urgencyLive(now, ctx.policies().emergencyUrgencyTtlMinutes)) {
            long left = state.urgencyIssuedAt + ctx.policies().emergencyUrgencyTtlMinutes * 60_000L - now;
            actor.tell(Tr.t("%sActive alert (%s min left): %s", Text.STRAJA_PREFIX,
                    Math.max(1, left / 60_000L), state.urgencyMessage));
        } else {
            actor.tell(Tr.t("%sNo active alert.", Text.STRAJA_PREFIX));
        }
        if (state.active) {
            actor.tell(Tr.t("%sState of emergency ACTIVE; pay ×%s, %s rounds per patrol%s.", Text.STRAJA_PREFIX,
                    state.payMultiplier, state.requiredRounds,
                    (state.reason != null ? Tr.t(", reason: %s", state.reason) : "")));
        } else {
            actor.tell(Tr.t("%sThe state of emergency is not active.", Text.STRAJA_PREFIX));
        }
    }

    @Override
    public void deliverUrgency(PlayerGateway player) {
        if (!isMember(player)) return;
        EmergencyState state = ctx.emergency().read();
        if (state.urgencyLive(now(), ctx.policies().emergencyUrgencyTtlMinutes)) {
            player.tell(urgencyText(state));
        }
    }

    // ------------------------------------------------------------ helpers

    private long now() { return ctx.clock().nowMillis(); }

    private boolean authorized(PlayerGateway actor) {
        if (players.isCommissioner(actor) || actor.isOp()) return true;
        actor.refuse("straja.emergency.commissioner_only", "straja.remedy.ask_commissioner");
        return false;
    }

    private boolean isMember(PlayerGateway player) {
        GuardState state = players.state(player);
        return players.isCommissioner(player)
                || (state.rank >= Rank.TRAINEE.level() && !state.fired && !state.resigned);
    }

    private void broadcast(String message) {
        for (PlayerGateway online : ctx.server().onlinePlayers()) {
            if (isMember(online)) online.tell(message);
        }
    }

    private String urgencyText(EmergencyState state) {
        var hq = ctx.setup().read().location(SetupData.HQ);
        return Tr.t("%sALERT: %s%s", Text.STRAJA_PREFIX, state.urgencyMessage,
                (hq != null ? Tr.t(" Report urgently to Straja headquarters.") : ""));
    }
}
