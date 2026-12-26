package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.application.port.out.RollSource;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;
import com.dwurdy.straja.domain.model.EscapeStore;
import com.dwurdy.straja.domain.model.ManhuntRecord;
import com.dwurdy.straja.domain.model.PrisonerStatus;
import com.dwurdy.straja.domain.model.SetupData;
import com.dwurdy.straja.domain.model.Tr;
import com.dwurdy.straja.domain.model.TunnelRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * FUN-9: escape paths — dig, pick, bribe, blend. Every path is a
 * preparation the patrol can interrupt, every detection feeds the FUN-6
 * dispatch board at low severity, and every success exits through the
 * same bounds→fugitive→manhunt funnel. Nothing is instant.
 */
public final class EscapeService {
    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;
    private PrisonService prison;
    private CustodyService custody;
    private DispatchService dispatch;
    private ManhuntService manhunts;
    private CorruptionService corruptions;
    private PrisonJobService jobs;
    private RollSource rolls = RollSource.system();

    /** Blending prisoners: uuid → grace expiry. Memory-only by design —
     *  a restart drops the cover and the normal bounds check resumes. */
    private final java.util.Map<String, Long> blended = new java.util.HashMap<>();
    /** Pending bribe offers to player guards: guardUuid → offer. */
    private final java.util.Map<String, BribeOffer> offers = new java.util.HashMap<>();

    private record BribeOffer(String prisonerUuid, String prisonerName,
                              String guardUuid, long expiresAt) {}

    public EscapeService(StrajaContext ctx, PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
    }

    public void usePrison(PrisonService prison) { this.prison = prison; }
    public void useCustody(CustodyService custody) { this.custody = custody; }
    public void useDispatch(DispatchService dispatch) { this.dispatch = dispatch; }
    public void useManhunts(ManhuntService manhunts) { this.manhunts = manhunts; }
    public void useCorruptions(CorruptionService corruptions) { this.corruptions = corruptions; }
    public void useRolls(RollSource rolls) { this.rolls = rolls == null ? RollSource.system() : rolls; }
    /** FUN-10: inspection searches settle standing hits and close quota calls. */
    public void useJobs(PrisonJobService jobs) { this.jobs = jobs; }

    private EscapeStore store() {
        var data = ctx.escapes().read();
        data.ensure();
        return data;
    }
    private long now() { return ctx.clock().nowMillis(); }
    private static String uuidOf(PlayerGateway p) {
        return p == null || p.uuid() == null ? "" : p.uuid().toString();
    }

    // ------------------------------------------------------------ dig

    /**
     * Left-click swing inside a cell: tunnel-eligible blocks count progress.
     * Returns true when the swing was consumed as dig work (the event is
     * cancelled either way — the block never breaks to the swing itself).
     */
    public boolean onDigSwing(PlayerGateway player, String dimension, int x, int y, int z) {
        if (player == null || player.uuid() == null || !ctx.policies().prisonEnabled
                || !ctx.policies().escapeDiggingEnabled) return false;
        var block = ctx.world().blockAt(dimension, x, y, z);
        if (block == null || !isTunnelBlock(block.id())) return false;
        var cell = cellAt(dimension, x, y, z);
        if (cell == null) return false;
        var rec = ctx.prisonerRegister().read().prisoner(uuidOf(player));
        if (rec == null || rec.status != PrisonerStatus.IN_CELL) return false;
        var sentence = ctx.prison().read().activeSentenceFor(uuidOf(player));
        if (sentence == null || !cell.id.equals(sentence.cellId)) return false;
        if (custody != null && custody.actionBlocked(player, "dig")) return true;
        if (guardNear(dimension, cell.doorX, cell.doorY, cell.doorZ)) {
            player.refuse("straja.escape.dig_guard", "straja.remedy.wait");
            return true;
        }
        var data = store();
        var t = data.at(dimension, x, y, z);
        if (t != null && t.progress >= t.required) {
            // Dug through once, and somebody has filled the hole since: start over.
            data.tunnels.remove(t);
            t = null;
        }
        if (t == null) {
            t = new TunnelRecord();
            t.id = data.nextTunnelId();
            t.cellId = cell.id;
            t.dimension = dimension;
            t.x = x; t.y = y; t.z = z;
            t.diggerUuid = uuidOf(player);
            t.diggerName = player.name();
            t.required = Math.max(1, ctx.policies().escapeDigClicks);
            t.startedAt = now();
            data.tunnels.add(t);
        }
        if (now() - t.lastDigAt < Math.max(0, ctx.policies().escapeDigCooldownMs)) return true;
        t.lastDigAt = now();
        t.progress++;
        ctx.escapes().write(data);
        if (t.progress >= t.required) {
            ctx.world().removeBlock(dimension, x, y, z);
            player.tell(Tr.t("§aThe block gives way; the tunnel is open."));
            notice("tunnel:" + t.id, Tr.t("Digging noise at cell %s", cell.id),
                    Tr.t("digging heard in the detention block"),
                    dimension, x, y, z, Tr.t("cell %s", cell.id),
                    t.diggerUuid, t.diggerName);
        } else {
            player.actionbar(Tr.t("Digging… %s/%s", t.progress, t.required));
        }
        audit.record(AuditActions.PRISON_BREAK, player.name(), uuidOf(player), cell.id, "",
                AuditResults.SUCCESS, "dig " + t.progress + "/" + t.required);
        return true;
    }

    private boolean isTunnelBlock(String id) {
        return com.dwurdy.straja.domain.model.IdPatterns
                .matches(ctx.policies().escapeTunnelBlocks, id);
    }

    private com.dwurdy.straja.domain.model.Cell cellAt(String dimension, int x, int y, int z) {
        for (var cell : ctx.prison().read().cells) {
            if (cell != null && cell.dimension.equals(dimension) && cell.contains(x, y, z))
                return cell;
        }
        return null;
    }

    /**
     * A member placing a block over a dig site fills the tunnel — the prep
     * is destroyed and the digger's find penalty applies if it was found.
     * A prisoner covering their own hole hides the block but the record
     * stays findable on inspection.
     */
    public boolean onBlockPlaced(PlayerGateway player, String dimension, int x, int y, int z) {
        var data = store();
        var t = data.at(dimension, x, y, z);
        if (t == null || t.progress <= 0) return false;
        if (player == null || players.state(player).rank <= 0) return false;
        data.tunnels.remove(t);
        ctx.escapes().write(data);
        player.tell(Tr.t("§7You covered the tunnel in cell %s.", t.cellId));
        audit.record(AuditActions.PRISON_CELL_CREATE, player.name(), uuidOf(player),
                t.cellId, t.diggerUuid, AuditResults.SUCCESS, "tunnel_filled");
        return true;
    }

    // ------------------------------------------------------------ bribe

    /** `/straja bribe` — pay a corruptible post or offer a player guard. */
    public synchronized boolean bribe(PlayerGateway prisoner) {
        if (prisoner == null || prisoner.uuid() == null) return false;
        if (!ctx.policies().escapeBribesEnabled) {
            prisoner.refuse("straja.feature.off", "straja.remedy.ask_commissioner");
            return false;
        }
        var rec = ctx.prisonerRegister().read().prisoner(uuidOf(prisoner));
        if (rec == null || rec.status != PrisonerStatus.IN_CELL) {
            prisoner.refuse("straja.escape.bribe_not_jailed", "straja.remedy.wait");
            return false;
        }
        if (custody != null && custody.actionBlocked(prisoner, "bribe")) return false;
        if (!unlockable(uuidOf(prisoner))) {
            prisoner.refuse("straja.escape.bribe_no_cell", "straja.remedy.wait");
            return false;
        }
        var post = postAt(prisoner);
        if (post != null) return bribePost(prisoner, post, rec);
        return bribeOffer(prisoner);
    }

    private SetupData.BribePost postAt(PlayerGateway p) {
        var posts = ctx.setup().read().bribePosts;
        if (posts == null) return null;
        for (var post : posts.values()) {
            if (post != null && post.contains(p.dimension(), p.x(), p.y(), p.z())) return post;
        }
        return null;
    }

    /** A declared post always takes the coins and unlocks the payer's cell. */
    private boolean bribePost(PlayerGateway prisoner, SetupData.BribePost post,
                              com.dwurdy.straja.domain.model.PrisonerRegisterRecord rec) {
        int price = Math.max(1, post.price > 0 ? post.price : ctx.policies().bribePostPrice);
        var pay = ctx.currency().withdraw(prisoner, price);
        if (!pay.ok() || pay.removed() < price) {
            prisoner.refuse("straja.escape.bribe_funds", "straja.remedy.debt_release", price);
            return false;
        }
        if (prison != null) prison.bribeUnlock(prisoner.uuid().toString(),
                ctx.policies().bribeDoorOpenSeconds);
        prisoner.tell(Tr.t("§6Post %s took %s B; the door is open for a moment. Go.", post.id, price));
        audit.record(AuditActions.PRISON_BREAK, prisoner.name(), uuidOf(prisoner), post.id, "",
                AuditResults.SUCCESS, "bribe_post price=" + price);
        if (witnessNear(prisoner, null, post.x, post.y, post.z,
                Math.max(1.0, ctx.policies().manhuntGuardDetectRadius))) {
            notice("bribe:" + post.id + ":" + uuidOf(prisoner), Tr.t("Bribe at post %s", post.id),
                    Tr.t("a guard saw the payment"),
                    post.dimension, post.x, post.y, post.z, post.id,
                    uuidOf(prisoner), prisoner.name());
        }
        return true;
    }

    /** Offers a nearby on-duty guard the bribe — a bounded consent prompt. */
    private boolean bribeOffer(PlayerGateway prisoner) {
        PlayerGateway guard = nearestGuard(prisoner, ctx.policies().bribeRadius);
        if (guard == null) {
            prisoner.refuse("straja.escape.bribe_none", "straja.remedy.travel");
            return false;
        }
        return createOffer(prisoner, guard);
    }

    /**
     * ITEM-1: the coin-click gesture — a jailed player holding coins
     * right-clicks a specific on-duty guard. The offer binds that
     * guard, not whoever happens to be nearest.
     */
    public synchronized boolean bribeAt(PlayerGateway prisoner, PlayerGateway guard) {
        if (prisoner == null || prisoner.uuid() == null
                || guard == null || guard.uuid() == null
                || !ctx.policies().escapeBribesEnabled) return false;
        var rec = ctx.prisonerRegister().read().prisoner(uuidOf(prisoner));
        if (rec == null || rec.status != PrisonerStatus.IN_CELL) {
            prisoner.refuse("straja.escape.bribe_not_jailed", "straja.remedy.wait");
            return false;
        }
        if (custody != null && custody.actionBlocked(prisoner, "bribe")) return false;
        if (!unlockable(uuidOf(prisoner))) {
            prisoner.refuse("straja.escape.bribe_no_cell", "straja.remedy.wait");
            return false;
        }
        if (!players.isOnDutyGuard(guard)) {
            prisoner.refuse("straja.escape.bribe_none", "straja.remedy.travel");
            return false;
        }
        return createOffer(prisoner, guard);
    }

    private boolean createOffer(PlayerGateway prisoner, PlayerGateway guard) {
        String gkey = uuidOf(guard);
        if (offers.containsKey(gkey)) {
            prisoner.refuse("straja.escape.bribe_busy", "straja.remedy.wait");
            return false;
        }
        if (!unlockable(uuidOf(prisoner))) {
            prisoner.refuse("straja.escape.bribe_no_cell", "straja.remedy.wait");
            return false;
        }
        offers.put(gkey, new BribeOffer(uuidOf(prisoner), prisoner.name(), gkey,
                now() + Math.max(5_000, ctx.policies().bribeOfferMs)));
        prisoner.tell(Tr.t("§6You offered %s a bribe; wait for an answer.", guard.name()));
        guard.tellAction("straja.escape.bribe_offer",
                List.of(new PlayerGateway.ActionLink(Tr.t("Accept"), "bribe-accept",
                                Math.max(5_000, ctx.policies().bribeOfferMs)),
                        new PlayerGateway.ActionLink(Tr.t("Refuse"), "bribe-decline",
                                Math.max(5_000, ctx.policies().bribeOfferMs))),
                prisoner.name(), Math.max(1, ctx.policies().bribePostPrice),
                Math.max(5_000, ctx.policies().bribeOfferMs) / 1000);
        return true;
    }

    /**
     * ITEM-1: coins in hand on an NPC officer. The answer is instant —
     * each officer's honesty is a stable trait, never a prompt.
     * Corrupt: the coins move, the door opens, the trail lands.
     * Honest: the offer is declined and reported, like a guard refusal.
     *
     * @return outcome for the adapter — witnessed acceptances let the
     *         institution relieve the officer on the spot.
     */
    public enum NpcBribeOutcome { ACCEPTED_UNSEEN, ACCEPTED_SEEN, DECLINED_REPORTED, REFUSED, IGNORED }

    public synchronized NpcBribeOutcome bribeNpc(PlayerGateway prisoner,
                                               String npcUuid, String npcName,
                                               boolean corruptible) {
        if (prisoner == null || prisoner.uuid() == null
                || npcUuid == null || npcUuid.isBlank()
                || !ctx.policies().escapeBribesEnabled) return NpcBribeOutcome.IGNORED;
        var rec = ctx.prisonerRegister().read().prisoner(uuidOf(prisoner));
        if (rec == null || rec.status != PrisonerStatus.IN_CELL) {
            prisoner.refuse("straja.escape.bribe_not_jailed", "straja.remedy.wait");
            return NpcBribeOutcome.REFUSED;
        }
        if (custody != null && custody.actionBlocked(prisoner, "bribe"))
            return NpcBribeOutcome.REFUSED;
        if (!unlockable(uuidOf(prisoner))) {
            prisoner.refuse("straja.escape.bribe_no_cell", "straja.remedy.wait");
            return NpcBribeOutcome.REFUSED;
        }
        String name = npcName == null || npcName.isBlank() ? Tr.t("the officer") : npcName;
        if (!corruptible) {
            prisoner.tell(Tr.t("§c%s refused the bribe; you have been reported.", name));
            notice("bribe:" + npcUuid + ":" + uuidOf(prisoner),
                    Tr.t("Attempted bribe: %s", prisoner.name()),
                    Tr.t("the officer refused and reported it"),
                    prisoner.dimension(), prisoner.x(), prisoner.y(), prisoner.z(),
                    Tr.t("prison"), uuidOf(prisoner), prisoner.name());
            audit.record(AuditActions.PRISON_BREAK, prisoner.name(), uuidOf(prisoner),
                    name, npcUuid, AuditResults.REFUSED, "bribe_declined");
            return NpcBribeOutcome.DECLINED_REPORTED;
        }
        int price = Math.max(1, ctx.policies().bribePostPrice);
        var pay = ctx.currency().withdraw(prisoner, price);
        if (!pay.ok() || pay.removed() < price) {
            prisoner.refuse("straja.escape.bribe_funds", "straja.remedy.wait", price);
            return NpcBribeOutcome.REFUSED;
        }
        if (prison != null)
            prison.bribeUnlock(uuidOf(prisoner), ctx.policies().bribeDoorOpenSeconds);
        prisoner.tell(Tr.t("§6%s took %s B; the cell door opened. Go.", name, price));
        audit.record(AuditActions.PRISON_BREAK, prisoner.name(), uuidOf(prisoner),
                name, npcUuid, AuditResults.SUCCESS,
                "bribe_accepted corrupt_guard price=" + price);
        // A second sworn member watching the exchange is conviction-ready —
        // the institution relieves the officer, not marks a player file.
        boolean witnessed = witnessNear(prisoner, null,
                prisoner.x(), prisoner.y(), prisoner.z(),
                Math.max(1.0, ctx.policies().corruptionWitnessRadius));
        if (corruptions != null)
            corruptions.recordBribe(npcUuid, name, prisoner, price, witnessed);
        if (witnessed) {
            notice("bribe:" + npcUuid + ":" + uuidOf(prisoner),
                    Tr.t("Bribe caught: %s ↔ %s", prisoner.name(), name),
                    Tr.t("a second guard saw the exchange"),
                    prisoner.dimension(), prisoner.x(), prisoner.y(), prisoner.z(),
                    Tr.t("prison"), uuidOf(prisoner), prisoner.name());
            return NpcBribeOutcome.ACCEPTED_SEEN;
        }
        return NpcBribeOutcome.ACCEPTED_UNSEEN;
    }

    /** Deterministic honesty trait: a spawned officer stays corrupt or clean. */
    public static boolean corruptible(String entityUuid, double acceptPercent) {
        if (entityUuid == null || entityUuid.isBlank()) return false;
        return Math.floorMod(entityUuid.hashCode(), 100)
                < Math.max(0, Math.min(100, acceptPercent));
    }

    /** True while a live bribe offer awaits this guard's answer. */
    public synchronized boolean pendingBribeFor(String guardUuid) {
        var offer = guardUuid == null || guardUuid.isBlank() ? null : offers.get(guardUuid);
        return offer != null && now() <= offer.expiresAt;
    }

    /** `/straja bribe accept|decline` — the guard answers a pending offer. */
    public synchronized boolean bribeAnswer(PlayerGateway guard, boolean accept) {
        if (guard == null || guard.uuid() == null) return false;
        var offer = offers.remove(guard.uuid().toString());
        if (offer == null || now() > offer.expiresAt) {
            guard.refuse("straja.escape.bribe_expired", "straja.remedy.wait");
            return false;
        }
        PlayerGateway prisoner = onlineByUuid(offer.prisonerUuid);
        int price = Math.max(1, ctx.policies().bribePostPrice);
        if (!accept) {
            if (prisoner != null)
                prisoner.tell(Tr.t("§c%s refused the bribe; you have been reported.", guard.name()));
            notice("bribe:" + offer.guardUuid + ":" + offer.prisonerUuid,
                    Tr.t("Attempted bribe: %s", offer.prisonerName),
                    Tr.t("the guard refused and reported it"),
                    guard.dimension(), guard.x(), guard.y(), guard.z(), Tr.t("prison"),
                    offer.prisonerUuid, offer.prisonerName);
            audit.record(AuditActions.PRISON_BREAK, offer.prisonerName, offer.prisonerUuid,
                    guard.name(), offer.guardUuid, AuditResults.REFUSED, "bribe_declined");
            return true;
        }
        if (prisoner == null) {
            guard.refuse("straja.common.target_offline", "straja.remedy.wait");
            return false;
        }
        if (!unlockable(offer.prisonerUuid)) {
            guard.refuse("straja.escape.bribe_no_cell", "straja.remedy.wait");
            return false;
        }
        var pay = ctx.currency().withdraw(prisoner, price);
        if (!pay.ok() || pay.removed() < price) {
            guard.refuse("straja.escape.bribe_funds", "straja.remedy.wait", price);
            if (prisoner != null) prisoner.tell(Tr.t("§cThe payment failed: the coins could not be withdrawn."));
            return false;
        }
        ctx.currency().deposit(guard, price, "bribe:" + offer.prisonerUuid + ":" + offer.guardUuid);
        if (prison != null) prison.bribeUnlock(offer.prisonerUuid,
                ctx.policies().bribeDoorOpenSeconds);
        guard.tell(Tr.t("§6You took %s B; the cell door opened.", price));
        prisoner.tell(Tr.t("§6The guard took the bribe; the door is open for a moment. Go."));
        // The crime is heavier in the audit when a sworn member took it.
        audit.record(AuditActions.PRISON_BREAK, offer.prisonerName, offer.prisonerUuid,
                guard.name(), offer.guardUuid, AuditResults.SUCCESS,
                "bribe_accepted corrupt_guard price=" + price);
        // COR-1: the money trail — a witnessed exchange marks on the spot.
        boolean witnessed = witnessNear(guard, prisoner, guard.x(), guard.y(), guard.z(),
                Math.max(1.0, ctx.policies().corruptionWitnessRadius));
        if (corruptions != null) corruptions.recordBribe(guard, prisoner, price, witnessed);
        if (witnessed) {
            notice("bribe:" + offer.guardUuid + ":" + offer.prisonerUuid,
                    Tr.t("Bribe caught: %s ↔ %s", offer.prisonerName, guard.name()),
                    Tr.t("a second guard saw the exchange"),
                    guard.dimension(), guard.x(), guard.y(), guard.z(), Tr.t("prison"),
                    offer.prisonerUuid, offer.prisonerName);
        }
        return true;
    }

    /** The bribe only pays out when a real cell door exists to unlock. */
    private boolean unlockable(String prisonerUuid) {
        var sentence = ctx.prison().read().activeSentenceFor(prisonerUuid);
        return sentence != null && !sentence.cellId.isBlank()
                && ctx.prison().read().cell(sentence.cellId) != null;
    }

    private PlayerGateway nearestGuard(PlayerGateway near, double radius) {
        PlayerGateway best = null;
        double bestD = radius * radius;
        for (PlayerGateway p : ctx.server().onlinePlayers()) {
            if (p == null || samePlayer(p, near) || !players.isOnDutyGuard(p)) continue;
            if (!p.dimension().equals(near.dimension())) continue;
            double dx = p.x() - near.x(), dy = p.y() - near.y(), dz = p.z() - near.z();
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= bestD) { bestD = d; best = p; }
        }
        return best;
    }

    /** A second on-duty guard watching the exchange makes it witnessed. */
    private boolean witnessNear(PlayerGateway involved, PlayerGateway otherParty,
                                double x, double y, double z, double radius) {
        for (PlayerGateway p : ctx.server().onlinePlayers()) {
            if (p == null || samePlayer(p, involved) || samePlayer(p, otherParty)
                    || !players.isOnDutyGuard(p)) continue;
            if (!p.dimension().equals(involved.dimension())) continue;
            double dx = p.x() - x, dy = p.y() - y, dz = p.z() - z;
            if (dx * dx + dy * dy + dz * dz <= radius * radius) return true;
        }
        return false;
    }

    /** Gateways are re-minted per call — identity compares uuid, not ==. */
    private static boolean samePlayer(PlayerGateway a, PlayerGateway b) {
        return a == b || (a != null && b != null && a.uuid() != null
                && a.uuid().equals(b.uuid()));
    }

    // ------------------------------------------------------------ blend

    /**
     * Bounds-breach hook: a prisoner carrying a guard uniform walks out
     * under cover — the alarm is delayed by the blend grace, and any real
     * guard inside the detect radius blows it. Returns true when the
     * breach is suppressed this tick.
     */
    public boolean suppressBreach(PlayerGateway prisoner,
                                  com.dwurdy.straja.domain.model.Sentence sentence) {
        if (prisoner == null || prisoner.uuid() == null || sentence == null) return false;
        var rec = ctx.prisonerRegister().read().prisoner(uuidOf(prisoner));
        if (rec == null || rec.status != PrisonerStatus.IN_CELL) return false;
        String key = uuidOf(prisoner);
        Long expiry = blended.get(key);
        if (expiry != null) {
            if (now() < expiry) return true;
            blended.remove(key); // stale cover — the breach path flags normally
            return false;
        }
        if (!ctx.policies().escapeDisguiseEnabled || !carriesUniform(prisoner)) return false;
        blended.put(key, now() + Math.max(1, ctx.policies().blendGraceSeconds) * 1_000L);
        prisoner.tell(Tr.t("§6The uniform covers you; patrols still walk past you. Get far away."));
        audit.record(AuditActions.PRISON_BREAK, prisoner.name(), key, sentence.id, "",
                AuditResults.SUCCESS, "blend_walkout");
        return true;
    }

    private boolean carriesUniform(PlayerGateway p) {
        var inv = p.inventory();
        return inv != null && inv.contains("straja:guard_uniform");
    }

    /** Detection sweep + offer expiry. Runs on the prison tick cadence. */
    public synchronized void tick() {
        if (!blended.isEmpty()) {
            var it = blended.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                PlayerGateway p = onlineByUuid(entry.getKey());
                if (p == null) continue; // offline keeps the cover's clock
                if (backInside(entry.getKey(), p)) {
                    // Slipped back into the cell inside the grace window —
                    // the cover dissolves with no warrant.
                    it.remove();
                    p.tell(Tr.t("§7You slipped back in; patrols still walk past you."));
                    continue;
                }
                var detected = nearestGuard(p, ctx.policies().manhuntGuardDetectRadius);
                if (detected != null) {
                    it.remove();
                    confiscateUniform(p);
                    if (prison != null) prison.flagFugitive(entry.getKey(), p, "blend_detected");
                    p.tell(Tr.t("§c%s spotted you under the uniform; you are wanted.", detected.name()));
                    detected.tell(Tr.t("§6You spotted a prisoner under the uniform; %s is now wanted.", p.name()));
                    openHunt(p, "blend_detected");
                } else if (now() >= entry.getValue()) {
                    it.remove();
                    if (prison != null) prison.flagFugitive(entry.getKey(), p, "blend_out");
                }
            }
        }
        if (!offers.isEmpty()) {
            var it = offers.values().iterator();
            while (it.hasNext()) {
                if (now() > it.next().expiresAt) it.remove();
            }
        }
        var data = store();
        if (data.prune(ctx.policies().escapeRetentionLimit)) ctx.escapes().write(data);
    }

    /** Still-out-of-bounds check — a blend that made it home costs nothing. */
    private boolean backInside(String prisonerUuid, PlayerGateway p) {
        var sentence = ctx.prison().read().activeSentenceFor(prisonerUuid);
        if (sentence == null || sentence.cellId.isBlank()) return false;
        var cell = ctx.prison().read().cell(sentence.cellId);
        return cell != null && cell.dimension.equals(p.dimension())
                && cell.contains(p.x(), p.y(), p.z());
    }

    private void confiscateUniform(PlayerGateway p) {
        var inv = p.inventory();
        if (inv == null) return;
        for (int i = 0; i < inv.slots(); i++) {
            var stack = inv.stackAt(i);
            if (stack != null && "straja:guard_uniform".equals(stack.id()))
                inv.extract(i, stack.count());
        }
    }

    private void openHunt(PlayerGateway runner, String detail) {
        if (manhunts == null || runner == null) return;
        var r = new ManhuntRecord.Runner();
        r.uuid = uuidOf(runner);
        r.name = runner.name();
        r.wasPrisoner = true;
        manhunts.begin(List.of(r), runner.dimension(), runner.x(), runner.y(), runner.z(),
                detail, "escape:" + r.uuid);
    }

    // ------------------------------------------------------------ inspect

    /**
     * `/straja inspect` — an on-duty guard searches the nearest cell:
     * tunnel progress, lock state, and the occupant's contraband (taken).
     */
    public synchronized boolean inspect(PlayerGateway guard) {
        if (guard == null || !players.isOnDutyGuard(guard)) {
            if (guard != null) guard.refuse("straja.incident.work_rank", "straja.remedy.duty");
            return false;
        }
        var cell = nearestCell(guard, Math.max(1.0, ctx.policies().inspectionRadius));
        if (cell == null) {
            guard.refuse("straja.escape.inspect_far", "straja.remedy.travel");
            return false;
        }
        var data = store();
        var tunnels = data.inCell(cell.id);
        boolean found = false;
        for (var t : tunnels) {
            if (t.progress <= 0) continue;
            found = true;
            if (t.discoveredAt == 0) {
                t.discoveredAt = now();
                if (prison != null && !t.diggerUuid.isBlank())
                    prison.extendSentence(t.diggerUuid,
                            Math.max(1, ctx.policies().tunnelFoundPenaltyMinutes) * 60_000L,
                            "tunnel_found");
                if (jobs != null && !t.diggerUuid.isBlank())
                    jobs.penalizeStanding(t.diggerUuid,
                            Math.max(0, ctx.policies().standingTunnelPenalty),
                            "tunnel_found");
                notice("tunnel_found:" + t.id, Tr.t("Tunnel found in cell %s", cell.id),
                        Tr.t("inspection by %s", guard.name()),
                        t.dimension, t.x + 0.5, t.y + 0.5, t.z + 0.5, Tr.t("cell %s", cell.id),
                        t.diggerUuid, t.diggerName);
            }
            guard.tell(Tr.t("§cDigging at %s (x:%s y:%s z:%s); %s/%s%s", cell.id, t.x, t.y, t.z, t.progress,
                    t.required, (t.progress >= t.required ? Tr.t(" OPEN") : "")));
        }
        if (cell.jammedUntil > now()) {
            found = true;
            guard.tell(Tr.t("§cThe lock of cell %s was forced and jammed%s.", cell.id,
                    (cell.jammedByName.isBlank() ? "" : Tr.t(", by: %s", cell.jammedByName))));
            if (jobs != null && !cell.jammedByUuid.isBlank())
                jobs.penalizeStanding(cell.jammedByUuid,
                        Math.max(0, ctx.policies().standingJamPenalty), "lock_jam");
        }
        // The occupant's contraband leaves with the inspector.
        var assignment = ctx.prison().read().assignments.get(cell.id);
        if (assignment != null && !assignment.targetUuid.isBlank()) {
            var occupant = onlineByUuid(assignment.targetUuid);
            if (occupant != null) {
                int taken = confiscateContraband(guard, occupant);
                if (taken > 0) {
                    found = true;
                    guard.tell(Tr.t("§6Confiscated %s items from %s.", taken, occupant.name()));
                    occupant.tell(Tr.t("§cSearch: your escape tools were confiscated."));
                    notice("contraband:" + cell.id + ":" + assignment.targetUuid,
                            Tr.t("Contraband in cell %s", cell.id),
                            Tr.t("inspection by %s", guard.name()),
                            guard.dimension(), guard.x(), guard.y(), guard.z(), Tr.t("cell %s", cell.id),
                            assignment.targetUuid, occupant.name());
                }
            }
        }
        if (!found) guard.tell(Tr.t("§7Cell %s is clean: nothing found.", cell.id));
        else ctx.escapes().write(data);
        // FUN-10: a finished search satisfies an open inspection mini-call.
        if (jobs != null) jobs.completeInspection(guard, cell.id);
        audit.record(AuditActions.PRISON_CELL_CREATE, guard.name(), uuidOf(guard), cell.id, "",
                AuditResults.SUCCESS, "inspect found=" + found);
        return true;
    }

    private int confiscateContraband(PlayerGateway guard, PlayerGateway occupant) {
        var list = ctx.policies().contrabandItems;
        if (list == null || list.isEmpty()) return 0;
        var inv = occupant.inventory();
        if (inv == null) return 0;
        int taken = 0;
        for (int i = 0; i < inv.slots(); i++) {
            var stack = inv.stackAt(i);
            if (stack == null || !com.dwurdy.straja.domain.model.IdPatterns
                    .matches(list, stack.id())) continue;
            var removed = inv.extract(i, stack.count());
            taken += removed.count();
        }
        return taken;
    }

    private com.dwurdy.straja.domain.model.Cell nearestCell(PlayerGateway p, double radius) {
        com.dwurdy.straja.domain.model.Cell best = null;
        double bestD = radius * radius;
        for (var cell : ctx.prison().read().cells) {
            if (cell == null || !cell.dimension.equals(p.dimension())) continue;
            double dx = p.x() - cell.doorX, dy = p.y() - cell.doorY, dz = p.z() - cell.doorZ;
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= bestD) { bestD = d; best = cell; }
        }
        return best;
    }

    // ------------------------------------------------------------ posts admin

    public boolean postAdd(PlayerGateway admin, String id, int price, double radius, String name) {
        if (admin == null || id == null || id.isBlank()) return false;
        var data = ctx.setup().read();
        if (data.bribePosts == null) data.bribePosts = new java.util.LinkedHashMap<>();
        if (data.bribePosts.containsKey(id)) {
            admin.refuse("straja.zone.exists", "straja.remedy.fix_retry", id);
            return false;
        }
        if (price < 1 || radius < 2 || radius > 64) {
            admin.refuse("straja.zone.radius_invalid", "straja.remedy.fix_retry");
            return false;
        }
        var post = new SetupData.BribePost();
        post.id = id;
        post.name = name == null ? "" : name.trim();
        post.dimension = admin.dimension();
        post.x = admin.x(); post.y = admin.y(); post.z = admin.z();
        post.radius = radius;
        post.price = price;
        data.bribePosts.put(id, post);
        ctx.setup().write(data);
        admin.tell(Tr.t("Corruptible post %s declared (%s B, r=%s).", id, price, (int) radius));
        audit.record(AuditActions.CAMP_SPAWN, admin.name(), uuidOf(admin), id, "",
                AuditResults.SUCCESS, "bribe_post price=" + price);
        return true;
    }

    public boolean postRemove(PlayerGateway admin, String id) {
        if (admin == null) return false;
        var data = ctx.setup().read();
        if (data.bribePosts == null || data.bribePosts.remove(id) == null) {
            admin.refuse("straja.zone.unknown", "straja.remedy.fix_retry", id);
            return false;
        }
        ctx.setup().write(data);
        admin.tell(Tr.t("Corruptible post %s removed.", id));
        return true;
    }

    public void postList(PlayerGateway admin) {
        if (admin == null) return;
        var posts = ctx.setup().read().bribePosts;
        if (posts == null || posts.isEmpty()) {
            admin.tell(Tr.t("No corruptible posts declared."));
            return;
        }
        for (var post : posts.values()) {
            if (post == null) continue;
            admin.tell(post.id + " „" + (post.name.isBlank() ? "-" : post.name) + "” "
                    + post.price + " B r=" + (int) post.radius + " @ " + post.dimension
                    + " x:" + (int) post.x + " y:" + (int) post.y + " z:" + (int) post.z);
        }
    }

    // ------------------------------------------------------------ helpers

    private boolean guardNear(String dimension, double x, double y, double z) {
        double radius = Math.max(1.0, ctx.policies().manhuntGuardDetectRadius);
        for (PlayerGateway p : ctx.server().onlinePlayers()) {
            if (p == null || !dimension.equals(p.dimension())) continue;
            if (!players.isOnDutyGuard(p)) continue;
            double dx = p.x() - x, dy = p.y() - y, dz = p.z() - z;
            if (dx * dx + dy * dy + dz * dz <= radius * radius) return true;
        }
        return false;
    }

    /** Low-severity dispatch notice — the FUN-6 board sees the detection. */
    void notice(String sourceId, String title, String detail,
                        String dimension, double x, double y, double z, String place,
                        String subjectUuid, String subjectName) {
        if (dispatch == null) return;
        dispatch.raise(DispatchService.SOURCE_ESCAPE, sourceId, title, detail,
                dimension, x, y, z, place, subjectUuid, subjectName, "", "ROUTINE", "ENLISTED");
    }

    private PlayerGateway onlineByUuid(String uuid) {
        if (uuid == null || uuid.isBlank()) return null;
        for (PlayerGateway p : ctx.server().onlinePlayers()) {
            if (p != null && p.uuid() != null && uuid.equalsIgnoreCase(p.uuid().toString()))
                return p;
        }
        return null;
    }

    /** Test seam: pending offers / blend windows are memory-only. */
    public int pendingOffers() { return offers.size(); }
    public boolean isBlending(String uuid) {
        Long expiry = blended.get(uuid);
        return expiry != null && now() < expiry;
    }
}
