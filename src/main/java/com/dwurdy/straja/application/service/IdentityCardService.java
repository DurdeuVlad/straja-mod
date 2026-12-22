package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.IdentityCardRoleplayUseCase;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.IdentityCard;
import com.dwurdy.straja.domain.model.IdentityCardAuthenticity;
import com.dwurdy.straja.domain.model.IdentityCardStatus;
import com.dwurdy.straja.domain.model.IdentityCardStore;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.SetupData;
import com.dwurdy.straja.domain.model.StrajaPolicies;

import com.dwurdy.straja.domain.model.Tr;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Pattern;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/** Persistent, UUID-bound identity cards with a physical item projection. */
public class IdentityCardService implements IdentityCardRoleplayUseCase {
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    private static final int MAX_VALIDITY_DAYS = 3650;
    private static final int MAX_REASON_LENGTH = 240;
    private static final Pattern CARD_ID = Pattern.compile("ID-[0-9]{1,10}");
    private static final List<String> FORGERY_CLUES = List.of(
            Tr.n("sigiliul pare ușor deplasat"),
            Tr.n("laminarea are o margine neuniformă"),
            Tr.n("cerneala de pe serie pare puțin retușată"),
            Tr.n("hârtia are o textură neobișnuită"));

    /** Tier-keyed staging clues — N1 near-invisible, N5 blatant (#247). */
    private static final java.util.Map<com.dwurdy.straja.domain.model.ForgeryTier, String> TIER_CLUES =
            java.util.Map.of(
                    com.dwurdy.straja.domain.model.ForgeryTier.N1, Tr.n("seria nu corespunde registrului "
                            + "la verificare amănunțită"),
                    com.dwurdy.straja.domain.model.ForgeryTier.N2, Tr.n("tiparul seriei e cu o nuanță mai "
                            + "deschis"),
                    com.dwurdy.straja.domain.model.ForgeryTier.N3, Tr.n("seria pare trasă din alt culoar "
                            + "de numărare"),
                    com.dwurdy.straja.domain.model.ForgeryTier.N4, Tr.n("separatorii seriei sunt greșit "
                            + "formați"),
                    com.dwurdy.straja.domain.model.ForgeryTier.N5, Tr.n("sigiliul e o schiță caraghioasă — "
                            + "fals evident"));

    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;

    public IdentityCardService(StrajaContext ctx, PlayerService players, AuditService audit) {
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

    private static boolean near(PlayerGateway player, SetupData.Location at, double radius) {
        if (player == null || at == null) return false;
        if (at.dimension != null && !at.dimension.equals(player.dimension())) return false;
        double dx = player.x() - at.x;
        double dy = player.y() - at.y;
        double dz = player.z() - at.z;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    private boolean atReception(PlayerGateway player) {
        return near(player, ctx.setup().read().location("receptionist"), 6);
    }

    private static String uuid(PlayerGateway player) {
        return player == null || player.uuid() == null ? "" : player.uuid().toString();
    }

    private static boolean sameHolder(IdentityCard card, PlayerGateway player) {
        return card != null && player != null && !uuid(player).isEmpty()
                && uuid(player).equalsIgnoreCase(card.holderUuid);
    }

    private static String safeName(PlayerGateway player) {
        String name = player == null || player.name() == null ? "" : player.name().trim();
        return name.length() > 40 ? name.substring(0, 40) : name;
    }

    private static String validCardId(String value) {
        if (value == null) return null;
        String id = value.trim();
        return CARD_ID.matcher(id).matches() ? id : null;
    }

    private static IdentityCardStore normalized(IdentityCardStore store) {
        if (store == null) store = new IdentityCardStore();
        store.ensureCards();
        if (store.nextCardNumber < 1) store.nextCardNumber = 1;
        return store;
    }

    private IdentityCard currentFor(IdentityCardStore store, PlayerGateway player) {
        long timestamp = now();
        for (IdentityCard card : store.cards.values()) {
            if (sameHolder(card, player) && authentic(card) && card.validAt(timestamp)) return card;
        }
        return null;
    }

    private static boolean authentic(IdentityCard card) {
        return card != null && !IdentityCardAuthenticity.FORGED.name().equals(card.authenticity);
    }

    private boolean administrator(PlayerGateway player) {
        return player != null && (players.isCommissioner(player) || player.isOp());
    }

    @Override
    public boolean request(PlayerGateway applicant) {
        if (applicant == null) return false;
        if (!p().identityCardsEnabled) {
            applicant.refuse("straja.idcard.disabled", "straja.remedy.ask_comisar");
            return false;
        }
        if (!applicant.isOnline()) return false;
        if (!atReception(applicant)) {
            applicant.refuse("straja.idcard.at_reception", "straja.remedy.reception");
            return false;
        }
        return issueInternal(applicant, applicant, Tr.t("Recepție"), "");
    }

    @Override
    public boolean issue(PlayerGateway issuer, PlayerGateway target) {
        if (issuer == null) return false;
        if (!p().identityCardsEnabled) {
            issuer.refuse("straja.idcard.disabled", "straja.remedy.ask_comisar");
            return false;
        }
        if (!administrator(issuer)) {
            issuer.refuse("straja.idcard.issue_comisar", "straja.remedy.ask_comisar");
            return false;
        }
        if (target == null || !target.isOnline() || target.uuid() == null) {
            issuer.refuse("straja.idcard.holder_offline", "straja.remedy.wait");
            return false;
        }
        return issueInternal(target, issuer, safeName(issuer), uuid(issuer));
    }

    private boolean issueInternal(PlayerGateway target, PlayerGateway auditActor,
                                  String issuerName, String issuerUuid) {
        if (target.uuid() == null || safeName(target).isBlank()) {
            auditActor.refuse("straja.idcard.holder_invalid", "straja.remedy.fix_retry");
            return false;
        }
        IdentityCardStore store = normalized(ctx.identityCards().read());
        IdentityCard existing = currentFor(store, target);
        if (existing != null) {
            auditActor.refuse("straja.idcard.already_active", "straja.remedy.fix_retry", existing.id);
            return false;
        }

        int number = store.nextCardNumber;
        String id = "ID-" + number;
        while (store.cards.containsKey(id)) {
            if (number == Integer.MAX_VALUE) {
                auditActor.refuse("straja.idcard.exhausted", "straja.remedy.wait");
                return false;
            }
            number++;
            id = "ID-" + number;
        }

        var itemData = new LinkedHashMap<String, String>();
        itemData.put("IdentityCardId", id);
        itemData.put("IdentityCardHolder", target.uuid().toString());
        itemData.put("IdentityCardAuthenticity", IdentityCardAuthenticity.AUTHENTIC.name());
        var item = new ItemSpec("straja:identity_card", 1, itemData,
                Tr.t("Buletin — %s", safeName(target)));
        if (!target.inventory().canReceive(List.of(item)) || !target.giveVerified(item)) {
            auditActor.refuse("straja.idcard.undelivered", "straja.remedy.retry");
            return false;
        }

        long issuedAt = now();
        IdentityCard card = new IdentityCard();
        card.id = id;
        card.holderUuid = target.uuid().toString();
        card.holderName = safeName(target);
        card.issuerUuid = issuerUuid == null ? "" : issuerUuid;
        card.issuerName = issuerName == null ? "" : issuerName;
        card.issuedAt = issuedAt;
        int validityDays = Math.min(MAX_VALIDITY_DAYS, Math.max(1, p().identityCardValidityDays));
        card.expiresAt = issuedAt + (long) validityDays * DAY_MS;
        store.cards.put(id, card);
        store.nextCardNumber = number == Integer.MAX_VALUE ? number : number + 1;
        ctx.identityCards().write(store);

        audit.record(AuditActions.IDENTITY_CARD_ISSUE, auditActor.name(), uuid(auditActor),
                target.name(), uuid(target), AuditResults.SUCCESS, "cardId=" + id);
        target.tell(Tr.t("Ai primit buletinul %s. Este valabil până la %s.", id, date(card.expiresAt)));
        if (!uuid(auditActor).equalsIgnoreCase(uuid(target))) {
            auditActor.tell(Tr.t("Buletinul %s a fost emis pentru %s.", id, target.name()));
        }
        return true;
    }

    @Override
    public boolean forge(PlayerGateway actor, PlayerGateway target) {
        return forge(actor, target, null);
    }

    /**
     * #247 — tier-selectable staging forge: the optional tier pins the clue
     * subtlety (N1 near-invisible … N5 obvious) and stamps
     * {@code card.forgeryTier} for scenario bookkeeping. Null tier keeps the
     * legacy rotating-clue behaviour.
     */
    public boolean forge(PlayerGateway actor, PlayerGateway target,
                       com.dwurdy.straja.domain.model.ForgeryTier tier) {
        if (actor == null) return false;
        if (!p().identityCardsEnabled) {
            actor.refuse("straja.idcard.disabled", "straja.remedy.ask_comisar");
            return false;
        }
        if (!administrator(actor)) {
            actor.refuse("straja.idcard.forge_comisar", "straja.remedy.ask_comisar");
            return false;
        }
        if (target == null || !target.isOnline() || target.uuid() == null) {
            actor.refuse("straja.idcard.holder_offline", "straja.remedy.wait");
            return false;
        }

        IdentityCardStore store = normalized(ctx.identityCards().read());
        int number = store.nextCardNumber;
        String id = "ID-" + number;
        while (store.cards.containsKey(id)) {
            if (number == Integer.MAX_VALUE) {
                actor.refuse("straja.idcard.exhausted", "straja.remedy.wait");
                return false;
            }
            number++;
            id = "ID-" + number;
        }
        String clue = tier == null
                ? Tr.t(FORGERY_CLUES.get(Math.floorMod(number, FORGERY_CLUES.size())))
                : Tr.t(TIER_CLUES.get(tier));
        var itemData = new LinkedHashMap<String, String>();
        itemData.put("IdentityCardId", id);
        itemData.put("IdentityCardHolder", target.uuid().toString());
        itemData.put("IdentityCardAuthenticity", IdentityCardAuthenticity.FORGED.name());
        var item = new ItemSpec("straja:identity_card", 1, itemData,
                Tr.t("Buletin — %s", safeName(target)));
        if (!target.inventory().canReceive(List.of(item)) || !target.giveVerified(item)) {
            actor.refuse("straja.idcard.forged_fail", "straja.remedy.retry");
            return false;
        }

        IdentityCard card = new IdentityCard();
        card.id = id;
        card.holderUuid = target.uuid().toString();
        card.holderName = safeName(target);
        card.issuerUuid = uuid(actor);
        card.issuerName = safeName(actor);
        card.issuedAt = now();
        int validityDays = Math.min(MAX_VALIDITY_DAYS, Math.max(1, p().identityCardValidityDays));
        card.expiresAt = card.issuedAt + (long) validityDays * DAY_MS;
        card.authenticity = IdentityCardAuthenticity.FORGED.name();
        card.forgeryClue = clue;
        card.forgeryTier = tier == null ? "" : tier.name();
        store.cards.put(id, card);
        store.nextCardNumber = number == Integer.MAX_VALUE ? number : number + 1;
        ctx.identityCards().write(store);

        audit.record(AuditActions.IDENTITY_CARD_FORGE, actor.name(), uuid(actor),
                target.name(), uuid(target), AuditResults.SUCCESS,
                "cardId=" + id + (tier == null ? "" : " tier=" + tier.name()));
        actor.tell(Tr.t("Buletin contrafăcut %s pregătit pentru %s.", id, target.name()));
        return true;
    }

    @Override
    public void read(PlayerGateway viewer, String cardId) {
        read(viewer, cardId, null, null);
    }

    @Override
    public void read(PlayerGateway viewer, String cardId, String itemHolderUuid,
                     String itemAuthenticity) {
        if (viewer == null) return;
        IdentityCard card = view(viewer, cardId);
        if (card == null) {
            viewer.refuse("straja.idcard.no_access", "straja.remedy.jailer");
            return;
        }
        viewer.tell(Tr.t("Buletin %s — titular: %s; stare: %s; expiră: %s.", card.id, card.holderName,
                status(card), date(card.expiresAt)));
        boolean authority = administrator(viewer) || players.isOnDutyGuard(viewer);
        boolean itemClaimsForgery = IdentityCardAuthenticity.FORGED.name().equals(itemAuthenticity);
        boolean itemClaimsAnotherHolder = itemHolderUuid != null && !itemHolderUuid.isBlank()
                && !itemHolderUuid.equalsIgnoreCase(card.holderUuid);
        if (authority && (IdentityCardAuthenticity.FORGED.name().equals(card.authenticity)
                || itemClaimsForgery || itemClaimsAnotherHolder)) {
            String clue = card.forgeryClue == null || card.forgeryClue.isBlank()
                    ? Tr.t("sigiliul nu corespunde perfect registrului") : card.forgeryClue;
            viewer.tell(Tr.t("Observație: %s.", clue));
        }
        if (IdentityCardStatus.REVOKED.name().equals(card.status)) {
            viewer.tell(Tr.t("Revocat de %s: %s", card.revokedByName, card.revocationReason));
        }
    }

    /** Returns a card only when the viewer is its holder or an authority. */
    public IdentityCard view(PlayerGateway viewer, String cardId) {
        String id = validCardId(cardId);
        if (viewer == null || id == null) return null;
        IdentityCardStore store = normalized(ctx.identityCards().read());
        IdentityCard card = store.cards.get(id);
        boolean authority = administrator(viewer) || players.isOnDutyGuard(viewer);
        return card != null && (authority || sameHolder(card, viewer)) ? card : null;
    }

    private String status(IdentityCard card) {
        if (card == null) return Tr.t("NEVALID");
        if (IdentityCardStatus.REVOKED.name().equals(card.status)) return Tr.t("REVOCAT");
        return card.validAt(now()) ? Tr.t("VALID") : Tr.t("EXPIRAT");
    }

    private static String date(long timestamp) {
        return Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate().toString();
    }

    @Override
    public void list(PlayerGateway viewer) {
        if (viewer == null) return;
        IdentityCardStore store = normalized(ctx.identityCards().read());
        boolean authority = administrator(viewer);
        List<IdentityCard> cards = new ArrayList<>();
        for (IdentityCard card : store.cards.values()) {
            if (card == null) continue;
            if (authority || sameHolder(card, viewer)) cards.add(card);
        }
        if (cards.isEmpty()) {
            viewer.tell(authority ? Tr.t("Registrul de buletine este gol.") : Tr.t("Nu ai buletine "
                    + "înregistrate."));
            return;
        }
        viewer.tell(authority ? Tr.t("Registrul de buletine (%s):", cards.size()) : Tr.t("Buletinele tale:"));
        for (IdentityCard card : cards) {
            viewer.tell("  " + card.id + " — " + card.holderName + " — " + status(card));
        }
    }

    @Override
    public boolean revoke(PlayerGateway actor, String cardId, String reason) {
        if (actor == null) return false;
        if (!administrator(actor)) {
            actor.refuse("straja.idcard.revoke_comisar", "straja.remedy.ask_comisar");
            return false;
        }
        String id = validCardId(cardId);
        String note = reason == null ? "" : reason.trim();
        if (id == null || note.isBlank() || note.length() > MAX_REASON_LENGTH) {
            actor.refuse("straja.idcard.revoke_invalid", "straja.remedy.fix_retry");
            return false;
        }
        IdentityCardStore store = normalized(ctx.identityCards().read());
        IdentityCard card = store.cards.get(id);
        if (card == null) {
            actor.refuse("straja.idcard.missing", "straja.remedy.retry");
            return false;
        }
        if (IdentityCardStatus.REVOKED.name().equals(card.status)) {
            actor.refuse("straja.idcard.already_revoked", "straja.remedy.fix_retry", id);
            return true;
        }
        card.status = IdentityCardStatus.REVOKED.name();
        card.revokedAt = now();
        card.revokedByUuid = uuid(actor);
        card.revokedByName = safeName(actor);
        card.revocationReason = note;
        ctx.identityCards().write(store);
        audit.record(AuditActions.IDENTITY_CARD_REVOKE, actor.name(), uuid(actor),
                card.holderName, card.holderUuid, AuditResults.SUCCESS, "cardId=" + id + " reason=" + note);
        actor.tell(Tr.t("Buletinul %s a fost revocat.", id));
        return true;
    }
}
