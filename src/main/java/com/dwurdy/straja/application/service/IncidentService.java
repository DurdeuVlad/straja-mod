package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.Capability;
import com.dwurdy.straja.domain.model.Incident;
import com.dwurdy.straja.domain.model.IncidentPriority;
import com.dwurdy.straja.domain.model.IncidentResolution;
import com.dwurdy.straja.domain.model.IncidentStatus;
import com.dwurdy.straja.domain.model.IncidentStore;
import com.dwurdy.straja.domain.model.IncidentType;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/** Operational dispatch lifecycle. Missions intentionally remain separate. */
public final class IncidentService {
    private static final long SECOND = 1_000L;
    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;
    private DispatchService dispatch; // FUN-6: every created incident raises a call

    public IncidentService(StrajaContext ctx, PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
    }

    /** FUN-6 wiring — set post-construction by the runtime. */
    public void useDispatch(DispatchService dispatch) { this.dispatch = dispatch; }

    private long now() { return ctx.clock().nowMillis(); }

    /** FUN-5: responding to an incident credits multiplied pay for the
     *  configured window — presence earns the base rate, response earns more. */
    private void grantResponseCredit(PlayerGateway guard) {
        int minutes = ctx.policies().dutyResponseCreditMinutes;
        if (minutes <= 0 || guard == null || guard.uuid() == null) return;
        var state = players.state(guard);
        if (state == null || !state.duty) return;
        long until = now() + minutes * 60_000L;
        if (state.responseCreditUntil == null || state.responseCreditUntil < until) {
            state.responseCreditUntil = until;
            players.save(guard.uuid(), state);
        }
    }

    private IncidentStore store() {
        IncidentStore store = ctx.incidents().read();
        store.ensureIncidents();
        store.ensureLastWhistleAt();
        if (store.lastCitizenReportAt == null) {
            store.lastCitizenReportAt = new java.util.LinkedHashMap<>();
        }
        for (Incident incident : store.incidents) {
            if (incident == null) continue;
            if (incident.supportingGuardUuids == null) incident.supportingGuardUuids = new ArrayList<>();
            if (incident.supportingGuardNames == null) incident.supportingGuardNames = new ArrayList<>();
            if (incident.placeLabel == null) incident.placeLabel = "";
            if (incident.leadGuardUuid == null) incident.leadGuardUuid = "";
            if (incident.leadGuardName == null) incident.leadGuardName = "";
        }
        return store;
    }

    private static String uuid(PlayerGateway player) {
        return player == null || player.uuid() == null ? "" : player.uuid().toString();
    }

    private boolean enabled(PlayerGateway actor) {
        if (ctx.policies().incidentsEnabled) return true;
        if (actor != null) actor.refuse("straja.incident.disabled", "straja.remedy.ask_comisar");
        return false;
    }

    public synchronized Incident createCitizenReport(PlayerGateway citizen,
                                                       String category,
                                                       String description) {
        if (citizen == null || !enabled(citizen)) return null;
        IncidentStore data = store();
        String key = uuid(citizen);
        long last = data.lastCitizenReportAt.getOrDefault(key, 0L);
        if (last > 0 && now() - last < ctx.policies().incidentCitizenReportCooldownSeconds * SECOND) {
            citizen.refuse("straja.incident.rate_limited", "straja.remedy.wait");
            audit.record(AuditActions.INCIDENT_CREATE, citizen.name(), key, "", "", AuditResults.REFUSED, "cooldown");
            return null;
        }
        long active = data.incidents.stream()
                .filter(i -> i != null && key.equals(i.createdByUuid)
                        && i.type == IncidentType.CITIZEN_REPORT
                        && isActive(i.status))
                .count();
        if (active >= ctx.policies().incidentMaxActiveCitizenReports) {
            citizen.refuse("straja.incident.active_limit", "straja.remedy.wait");
            audit.record(AuditActions.INCIDENT_CREATE, citizen.name(), key, "", "", AuditResults.REFUSED, "active_limit");
            return null;
        }
        Incident incident = create(data, citizen, IncidentType.CITIZEN_REPORT,
                IncidentPriority.ROUTINE, category, description, citizen, "RECEPTIONIST");
        if (incident == null) return null;
        data.lastCitizenReportAt.put(key, now());
        ctx.incidents().write(data);
        citizen.tell(Tr.t("Incidentul %s a fost înregistrat. Straja a fost informată.", incident.id));
        return incident;
    }

    public synchronized Incident useWhistle(PlayerGateway guard) {
        if (guard == null || !enabled(guard) || !ctx.policies().whistleEnabled) return null;
        if (!players.isOnDutyGuard(guard)) {
            guard.refuse("straja.incident.whistle_duty", "straja.remedy.duty");
            audit.record(AuditActions.WHISTLE, guard.name(), uuid(guard), "", "", AuditResults.REFUSED, "not_on_duty");
            return null;
        }
        IncidentStore data = store();
        String key = uuid(guard);
        long last = data.lastWhistleAt.getOrDefault(key, 0L);
        long cooldown = ctx.policies().whistleCooldownSeconds * SECOND;
        if (last > 0 && now() - last < cooldown) {
            guard.refuse("straja.incident.whistle_cooldown", "straja.remedy.wait", Math.max(1, (cooldown - (now() - last)) / SECOND));
            audit.record(AuditActions.WHISTLE, guard.name(), key, "", "", AuditResults.REFUSED, "cooldown");
            return null;
        }
        Incident existing = data.incidents.stream()
                .filter(i -> i != null && isActive(i.status)
                        && i.type == IncidentType.GUARD_ASSISTANCE
                        && key.equals(i.createdByUuid))
                .findFirst().orElse(null);
        if (existing != null) {
            refreshLocation(existing, guard);
            existing.priority = IncidentPriority.URGENT;
            existing.expiresAt = now() + ctx.policies().incidentDefaultExpirationSeconds * SECOND;
            data.lastWhistleAt.put(key, now());
            ctx.incidents().write(data);
            notifyUrgent(existing);
            audit.record(AuditActions.WHISTLE, guard.name(), key, existing.id, "", AuditResults.SUCCESS, "refreshed");
            guard.tell(Tr.t("Cererea %s a fost reîmprospătată.", existing.id));
            return existing;
        }
        Incident incident = create(data, guard, IncidentType.GUARD_ASSISTANCE,
                IncidentPriority.URGENT, Tr.t("Ajutor Străjer"),
                Tr.t("Solicitare urgentă de asistență."), null, "ALARM_WHISTLE");
        if (incident == null) return null;
        data.lastWhistleAt.put(key, now());
        ctx.incidents().write(data);
        notifyUrgent(incident);
        ctx.world().playSoundAt(guard.dimension(), guard.x(), guard.y(), guard.z(),
                ctx.policies().whistleSoundRadius, "minecraft:block.note_block.bell");
        audit.record(AuditActions.WHISTLE, guard.name(), key, incident.id, "", AuditResults.SUCCESS, "created");
        guard.tell(Tr.t("Ai solicitat ajutor: %s.", incident.id));
        return incident;
    }

    public synchronized Incident createManual(PlayerGateway actor, IncidentType type,
                                               IncidentPriority priority, String title,
                                               String description, PlayerGateway subject) {
        if (actor == null || !enabled(actor)
                || (!players.isCommissioner(actor)
                    && !players.hasCapability(actor, Capability.INVESTIGATE_COMPLAINTS))) {
            if (actor != null) actor.refuse("straja.incident.create_auth", "straja.remedy.duty");
            return null;
        }
        IncidentStore data = store();
        Incident incident = create(data, actor, type, priority, title, description,
                subject, "AUTHORIZED_MANUAL");
        if (incident != null) ctx.incidents().write(data);
        return incident;
    }

    /** Existing jailer assault missions and the operational alert share one record. */
    public synchronized Incident createJailerAssault(PlayerGateway attacker, String jailer,
                                                      String outcome) {
        if (attacker == null || !enabled(attacker)) return null;
        IncidentStore data = store();
        String key = uuid(attacker) + ":" + (jailer == null ? "" : jailer);
        Incident existing = data.incidents.stream()
                .filter(i -> i != null && i.type == IncidentType.JAILER_ASSAULT
                        && isActive(i.status) && key.equals(i.provenance))
                .findFirst().orElse(null);
        if (existing != null) return existing;
        Incident incident = create(data, attacker, IncidentType.JAILER_ASSAULT,
                IncidentPriority.URGENT, Tr.t("Atac asupra Temnicerului"),
                Tr.t("Temnicerul a fost %s.", (outcome == null ? "atacat" : outcome.toLowerCase(Locale.ROOT))),
                attacker, "JAILER_ASSAULT");
        if (incident != null) {
            incident.provenance = key;
            ctx.incidents().write(data);
        }
        return incident;
    }

    /**
     * INST-3 — the law records a murder itself: a system-written incident
     * naming killer and victim at the kill's location. Idempotent per
     * (killer, victim) pair while active — repeat kills of the same victim
     * don't stack cases.
     */
    public synchronized Incident createAutoMark(PlayerGateway killer,
                                                PlayerGateway victim) {
        if (killer == null || !enabled(null)) return null;
        IncidentStore data = store();
        String provenance = "AUTOMARK:" + uuid(killer) + ":" + uuid(victim);
        Incident existing = data.incidents.stream()
                .filter(i -> i != null && provenance.equals(i.provenance)
                        && isActive(i.status))
                .findFirst().orElse(null);
        if (existing != null) return existing;
        Incident incident = create(data, killer, IncidentType.MANUAL,
                IncidentPriority.URGENT, Tr.t("Ucidere — %s", victim.name()),
                Tr.t("%s a ucis %s; Straja a deschis dosarul automat.", killer.name(), victim.name()),
                killer, "AUTOMARK");
        if (incident != null) {
            incident.provenance = provenance;
            ctx.incidents().write(data);
        }
        return incident;
    }

    /** System-generated Comisar review flag; never grants enforcement authority. */
    public synchronized Incident createDisciplinaryFlag(PlayerGateway guard,
                                                         PlayerGateway victim,
                                                         String description) {
        if (guard == null || !enabled(guard)) return null;
        IncidentStore data = store();
        String provenance = "DISCIPLINE:" + uuid(guard) + ":" + uuid(victim);
        Incident existing = data.incidents.stream()
                .filter(i -> i != null && provenance.equals(i.provenance)
                        && isActive(i.status))
                .findFirst().orElse(null);
        if (existing != null) return existing;
        Incident incident = create(data, guard, IncidentType.MANUAL,
                IncidentPriority.IMPORTANT, Tr.t("Sesizare disciplinară"),
                description, victim, "SYSTEM_DISCIPLINE");
        if (incident != null) {
            incident.provenance = provenance;
            ctx.incidents().write(data);
        }
        return incident;
    }

    private Incident create(IncidentStore data, PlayerGateway creator, IncidentType type,
                            IncidentPriority priority, String title, String description,
                            PlayerGateway subject, String source) {
        String cleanTitle = clean(title, 80);
        String cleanDescription = clean(description, ctx.policies().incidentMaxDescriptionLength);
        if (cleanTitle.isBlank() || cleanDescription.isBlank()) {
            if (creator != null) creator.refuse("straja.incident.fields_required", "straja.remedy.fix_retry");
            if (creator != null) audit.record(AuditActions.INCIDENT_CREATE, creator.name(), uuid(creator),
                    "", "", AuditResults.REFUSED, "invalid_text");
            return null;
        }
        Incident incident = new Incident();
        incident.id = data.nextIncidentId();
        incident.type = type == null ? IncidentType.MANUAL : type;
        incident.priority = priority == null ? IncidentPriority.ROUTINE : priority;
        incident.title = cleanTitle;
        incident.description = cleanDescription;
        incident.createdAt = now();
        incident.createdByUuid = uuid(creator);
        incident.createdByName = creator == null ? Tr.t("Sistem") : creator.name();
        incident.source = source == null ? "UNKNOWN" : source;
        incident.expiresAt = now() + ctx.policies().incidentDefaultExpirationSeconds * SECOND;
        if (creator != null) refreshLocation(incident, creator);
        if (subject != null) {
            incident.subjectUuid = uuid(subject);
            incident.subjectName = subject.name();
        }
        data.incidents.add(incident);
        audit.record(AuditActions.INCIDENT_CREATE, incident.createdByName, incident.createdByUuid,
                incident.id, "", AuditResults.SUCCESS, incident.source);
        if (dispatch != null) {
            // FUN-6: the offense event becomes a routed call. URGENT incidents
            // push; routine work queues on the board.
            try {
                dispatch.raise(DispatchService.SOURCE_INCIDENT, incident.id,
                        incident.title, incident.description, incident.dimension,
                        incident.x, incident.y, incident.z, incident.placeLabel,
                        incident.subjectUuid, incident.subjectName,
                        incident.createdByUuid,
                        incident.priority == IncidentPriority.URGENT ? "URGENT" : "ROUTINE",
                        "ENLISTED");
            } catch (RuntimeException e) {
                // Dispatch is a notification layer — it must never drop the incident.
            }
        }
        return incident;
    }

    private void refreshLocation(Incident incident, PlayerGateway player) {
        incident.dimension = player.dimension();
        incident.x = player.x();
        incident.y = player.y();
        incident.z = player.z();
        incident.placeLabel = placeLabel(player);
    }

    private String placeLabel(PlayerGateway player) {
        var setup = ctx.setup().read();
        for (var entry : setup.locations.entrySet()) {
            var location = entry.getValue();
            if (location == null || !player.dimension().equals(location.dimension)) continue;
            double dx = player.x() - location.x;
            double dy = player.y() - location.y;
            double dz = player.z() - location.z;
            if (dx * dx + dy * dy + dz * dz <= 12 * 12) {
                return switch (entry.getKey()) {
                    case "secretary" -> Tr.t("Secretariat");
                    case "receptionist" -> Tr.t("Recepție");
                    case "trainer" -> Tr.t("Instructor");
                    case "armorer" -> Tr.t("Armerie");
                    case "hq" -> Tr.t("Cartierul general");
                    default -> entry.getKey();
                };
            }
        }
        return "";
    }

    private void notifyUrgent(Incident incident) {
        String lead = incident.createdByName;
        String location = incident.placeLabel.isBlank()
                ? String.format(Locale.ROOT, "(x: %.0f, y: %.0f, z: %.0f)",
                        incident.x, incident.y, incident.z)
                : incident.placeLabel;
        for (PlayerGateway guard : ctx.server().onlinePlayers()) {
            if (players.isOnDutyGuard(guard)) {
                guard.tell("[URGENT] " + incident.id + " — " + incident.title
                        + " — " + location + " (" + lead + ")");
            }
        }
    }

    public synchronized List<Incident> active() {
        expire();
        return store().incidents.stream()
                .filter(i -> i != null && isActive(i.status))
                .sorted(Comparator.comparing((Incident i) -> i.priority == IncidentPriority.URGENT ? 0
                        : i.priority == IncidentPriority.IMPORTANT ? 1 : 2)
                        .thenComparingLong(i -> i.createdAt))
                .toList();
    }

    public synchronized boolean accept(PlayerGateway guard, String incidentId) {
        if (!guardReady(guard)) return false;
        IncidentStore data = store();
        Incident incident = data.find(incidentId);
        if (incident == null || !isActive(incident.status)) {
            guard.refuse("straja.incident.inactive", "straja.remedy.retry");
            return false;
        }
        if (!incident.leadGuardUuid.isBlank()) {
            guard.refuse("straja.incident.already_taken", "straja.remedy.retry", incident.leadGuardName);
            return false;
        }
        incident.leadGuardUuid = uuid(guard);
        incident.leadGuardName = guard.name();
        incident.acceptedAt = now();
        incident.status = IncidentStatus.ASSIGNED;
        ctx.incidents().write(data);
        audit.record(AuditActions.INCIDENT_ACCEPT, guard.name(), uuid(guard), incident.id, "", AuditResults.SUCCESS, "");
        // Self-created incidents (own whistle, own report) are cleanup, not
        // response work — accepting stays legal but earns no credit.
        if (!incident.createdByUuid.equals(uuid(guard))) grantResponseCredit(guard);
        guard.tell(Tr.t("Ai preluat %s.", incident.id));
        return true;
    }

    public synchronized boolean join(PlayerGateway guard, String incidentId) {
        if (!guardReady(guard)) return false;
        IncidentStore data = store();
        Incident incident = data.find(incidentId);
        if (incident == null || !isActive(incident.status)) {
            guard.refuse("straja.incident.inactive", "straja.remedy.retry");
            return false;
        }
        String key = uuid(guard);
        if (key.equals(incident.leadGuardUuid)
                || incident.supportingGuardUuids.contains(key)) return true;
        if (incident.supportingGuardUuids.size() >= ctx.policies().incidentMaxSupportingGuards) {
            guard.refuse("straja.incident.max_supporters", "straja.remedy.wait");
            return false;
        }
        incident.supportingGuardUuids.add(key);
        incident.supportingGuardNames.add(guard.name());
        if (incident.status == IncidentStatus.OPEN) incident.status = IncidentStatus.ASSIGNED;
        ctx.incidents().write(data);
        audit.record(AuditActions.INCIDENT_JOIN, guard.name(), key, incident.id, "", AuditResults.SUCCESS, "");
        grantResponseCredit(guard);
        guard.tell(Tr.t("Te-ai alăturat incidentului %s.", incident.id));
        return true;
    }

    public synchronized boolean leave(PlayerGateway guard, String incidentId) {
        if (guard == null) return false;
        IncidentStore data = store();
        Incident incident = data.find(incidentId);
        if (incident == null || !isActive(incident.status)) {
            if (guard != null) guard.refuse("straja.incident.inactive", "straja.remedy.retry");
            return false;
        }
        String key = uuid(guard);
        if (key.equals(incident.leadGuardUuid)) {
            incident.leadGuardUuid = "";
            incident.leadGuardName = "";
            incident.acceptedAt = null;
            if (incident.supportingGuardUuids.isEmpty()) incident.status = IncidentStatus.OPEN;
        } else {
            int index = incident.supportingGuardUuids.indexOf(key);
            if (index < 0) return false;
            incident.supportingGuardUuids.remove(index);
            if (index < incident.supportingGuardNames.size()) incident.supportingGuardNames.remove(index);
        }
        ctx.incidents().write(data);
        audit.record(AuditActions.INCIDENT_LEAVE, guard.name(), key, incident.id, "", AuditResults.SUCCESS, "");
        return true;
    }

    public synchronized boolean resolve(PlayerGateway guard, String incidentId,
                                        String resolution, String notes) {
        if (guard == null) return false;
        IncidentStore data = store();
        Incident incident = data.find(incidentId);
        if (incident == null || !isActive(incident.status)) {
            if (guard != null) guard.refuse("straja.incident.inactive", "straja.remedy.retry");
            return false;
        }
        String key = uuid(guard);
        boolean lead = key.equals(incident.leadGuardUuid);
        if (!lead && !players.isCommissioner(guard)
                && !players.hasCapability(guard, Capability.INVESTIGATE_COMPLAINTS)) {
            guard.refuse("straja.incident.close_rank", "straja.remedy.duty");
            return false;
        }
        IncidentResolution code;
        try {
            code = IncidentResolution.valueOf((resolution == null ? "" : resolution.trim())
                    .toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            guard.refuse("straja.incident.code_unknown", "straja.remedy.fix_retry");
            return false;
        }
        incident.status = IncidentStatus.RESOLVED;
        incident.resolution = code;
        incident.resolutionNotes = clean(notes, ctx.policies().incidentMaxDescriptionLength);
        incident.resolvedAt = now();
        ctx.incidents().write(data);
        audit.record(AuditActions.INCIDENT_RESOLVE, guard.name(), key, incident.id, "", AuditResults.SUCCESS,
                code.name());
        if (dispatch != null) dispatch.closeForSource(DispatchService.SOURCE_INCIDENT, incident.id, code.name());
        guard.tell(Tr.t("Incidentul %s a fost încheiat.", incident.id));
        return true;
    }

    public synchronized void removeAssignments(PlayerGateway guard, String reason) {
        if (guard == null) return;
        IncidentStore data = store();
        String key = uuid(guard);
        boolean changed = false;
        for (Incident incident : data.incidents) {
            if (incident == null || !isActive(incident.status)) continue;
            if (key.equals(incident.leadGuardUuid)) {
                incident.leadGuardUuid = "";
                incident.leadGuardName = "";
                incident.acceptedAt = null;
                incident.status = incident.supportingGuardUuids.isEmpty()
                        ? IncidentStatus.OPEN : IncidentStatus.ASSIGNED;
                changed = true;
            }
            int before = incident.supportingGuardUuids.size();
            for (int i = incident.supportingGuardUuids.size() - 1; i >= 0; i--) {
                if (key.equals(incident.supportingGuardUuids.get(i))) {
                    incident.supportingGuardUuids.remove(i);
                    if (i < incident.supportingGuardNames.size()) incident.supportingGuardNames.remove(i);
                }
            }
            changed |= before != incident.supportingGuardUuids.size();
        }
        if (changed) {
            ctx.incidents().write(data);
            audit.record(AuditActions.INCIDENT_ASSIGNMENT_REMOVED, "system", "", key, "", AuditResults.SUCCESS,
                    reason == null ? "" : reason);
        }
    }

    public synchronized void expire() {
        IncidentStore data = store();
        boolean changed = false;
        for (Incident incident : data.incidents) {
            if (incident != null && isActive(incident.status)
                    && incident.expiresAt > 0 && incident.expiresAt <= now()) {
                incident.status = IncidentStatus.EXPIRED;
                incident.resolvedAt = now();
                incident.resolution = IncidentResolution.OTHER;
                changed = true;
                audit.record(AuditActions.INCIDENT_EXPIRE, "system", "", incident.id, "", AuditResults.SUCCESS, "");
                if (dispatch != null)
                    dispatch.closeForSource(DispatchService.SOURCE_INCIDENT, incident.id, "expired");
            }
        }
        if (changed) ctx.incidents().write(data);
    }

    public static boolean isActive(IncidentStatus status) {
        return status == IncidentStatus.OPEN || status == IncidentStatus.ASSIGNED;
    }

    private boolean guardReady(PlayerGateway guard) {
        if (guard == null || !players.isOnDutyGuard(guard)) {
            if (guard != null) guard.refuse("straja.incident.work_rank", "straja.remedy.duty");
            return false;
        }
        return true;
    }

    private static String clean(String value, int max) {
        if (value == null) return "";
        String clean = value.trim().replaceAll("\\p{Cntrl}", " ");
        return clean.length() > max ? clean.substring(0, max) : clean;
    }
}
