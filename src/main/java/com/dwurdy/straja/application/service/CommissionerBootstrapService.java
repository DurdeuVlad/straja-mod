package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.Tr;
import java.util.function.BiFunction;

/**
 * Commissioner identity bootstrap: outside a local environment there is no
 * commissioner until an operator/console pins one. The selection writes the
 * canonical UUID into the authoritative server config (via the injected pin
 * writer — production binds {@code StrajaServerConfig.pinCommissioner}),
 * applies it to the live policies immediately, and audits the change. Until a
 * pin exists every commissioner-gated action already fails closed.
 */
public class CommissionerBootstrapService {
    private final StrajaContext ctx;
    private final AuditService audit;
    private final BiFunction<String, String, Boolean> pinWriter;
    /** Reads the uuid currently in the authoritative config (durable readback). */
    private final java.util.function.Supplier<String> persistedUuid;

    public CommissionerBootstrapService(StrajaContext ctx, AuditService audit,
                                        BiFunction<String, String, Boolean> pinWriter,
                                        java.util.function.Supplier<String> persistedUuid) {
        this.ctx = ctx;
        this.audit = audit;
        this.pinWriter = pinWriter;
        this.persistedUuid = persistedUuid;
    }

    /** Readback: environment, pin state, and who currently holds the identity. */
    public void status(PlayerGateway actor) {
        if (!actor.isOp()) {
            actor.refuse("straja.commissioner.op_only", "straja.remedy.ask_admin");
            return;
        }
        StrajaPolicies p = ctx.policies();
        boolean pinned = p.commissionerUuid != null && !p.commissionerUuid.isBlank();
        actor.tell(Tr.t("Commissioner: %s", (pinned
                ? p.commissionerName + " — uuid " + p.commissionerUuid
                : Tr.t("not set (role unassigned)"))));
        actor.tell(Tr.t("Environment: %s | uuid pin required: %s | name fallback: %s", p.environment,
                pinRequired(p), p.allowNameFallback));
        // Readback distinguishes a durable pin from a session-only (failed save) one.
        String onDisk = persistedUuid.get();
        actor.tell("Config: " + (pinned && pinnedUuid(onDisk, p.commissionerUuid)
                ? Tr.t("uuid saved in straja-server.toml")
                : Tr.t("uuid missing from the config (lost on restart)")));
    }

    private static boolean pinnedUuid(String persisted, String live) {
        return persisted != null && persisted.equalsIgnoreCase(live);
    }

    /** Pin the online target player as commissioner; persists into the server config. */
    public void select(PlayerGateway actor, PlayerGateway target) {
        if (!actor.isOp()) {
            actor.refuse("straja.commissioner.op_only", "straja.remedy.ask_admin");
            return;
        }
        if (target == null) {
            actor.refuse("straja.common.target_offline", "straja.remedy.fix_retry");
            return;
        }
        String uuid = target.uuid().toString();
        String name = target.name();
        boolean persisted;
        try {
            persisted = Boolean.TRUE.equals(pinWriter.apply(uuid, name));
        } catch (RuntimeException e) {
            // Config not loaded/writable — treat as a persistence failure, not a crash.
            persisted = false;
        }
        StrajaPolicies p = ctx.policies();
        p.commissionerUuid = uuid;
        p.commissionerName = name;
        audit.record(AuditActions.COMMISSIONER_PIN, actor.name(), actor.uuid().toString(),
                name, uuid, persisted ? AuditResults.SUCCESS : AuditResults.PERSIST_FAILED,
                "commissionerUuid");
        actor.tell(persisted
                ? Tr.t("Commissioner set: %s: uuid saved in the config (persistent).", name)
                : Tr.t("Commissioner set: %s: WARNING: saving to the config failed; the selection is lost "
                        + "on restart.", name));
    }

    private boolean pinRequired(StrajaPolicies p) {
        return !p.isLocalEnvironment()
                && (p.requireCommissionerUuidOutsideLocal || p.requireUuid);
    }
}
