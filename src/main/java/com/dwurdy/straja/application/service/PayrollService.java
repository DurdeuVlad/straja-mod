package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.PayrollRepository;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;
import com.dwurdy.straja.domain.model.Capability;
import com.dwurdy.straja.domain.model.PayrollStore;
import com.dwurdy.straja.domain.model.PayrollStore.Member;
import com.dwurdy.straja.domain.model.Settlement;
import com.dwurdy.straja.domain.model.Settlement.SettlementCategory;
import com.dwurdy.straja.domain.model.Settlement.SettlementStatus;
import com.dwurdy.straja.domain.model.Tr;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Payroll run by commands (#263). Pay ranks override the configured salary of
 * their members. Guards keep earning on duty only. Members who are not on the
 * guard roll, such as hired builders, earn while they are online and active.
 * Payday turns everything earned so far into payouts, exactly once.
 */
public final class PayrollService {
    private static final int SAMPLE_TICKS = 600;
    private static final int SAMPLE_SECONDS = SAMPLE_TICKS / 20;
    private static final int SECONDS_PER_HOUR = 3600;

    private final StrajaContext ctx;
    private final PayrollRepository repository;
    private final PlayerService players;
    private final GuardService guards;
    private final SettlementService settlements;
    private final LetterService letters;
    private final AuditService audit;
    private final Map<UUID, Activity> activity = new HashMap<>();
    private int ticks;

    private record Activity(double x, double y, double z, long movedAt) {}

    public PayrollService(StrajaContext ctx, PayrollRepository repository, PlayerService players,
                          GuardService guards, SettlementService settlements, LetterService letters,
                          AuditService audit) {
        this.ctx = ctx;
        this.repository = repository;
        this.players = players;
        this.guards = guards;
        this.settlements = settlements;
        this.letters = letters;
        this.audit = audit;
        guards.usePayrollWage(this::hourlyWage);
    }

    /** The member's hourly wage in base coins, or null to use the configured salary. */
    private Integer hourlyWage(UUID playerId) {
        PayrollStore store = repository.read();
        Member member = store.members.get(playerId.toString());
        Integer brass = member == null ? null : store.ranks.get(member.rank);
        return brass == null ? null : Math.toIntExact(baseCoins(brass));
    }

    private long baseCoins(long brass) {
        return Math.multiplyExact(brass, (long) ctx.policies().coinTierRatio);
    }

    // ------------------------------------------------------------ accrual

    public void tick() {
        if (++ticks % SAMPLE_TICKS != 0) return;
        PayrollStore store = repository.read();
        if (store.members.isEmpty()) return;
        boolean changed = false;
        for (PlayerGateway player : ctx.server().onlinePlayers()) {
            Member member = store.members.get(player.uuid().toString());
            if (member == null || earnsOnDuty(player) || !active(player)) continue;
            member.unpaidSeconds += SAMPLE_SECONDS;
            changed = true;
        }
        if (changed) repository.write(store);
    }

    private boolean earnsOnDuty(PlayerGateway player) {
        var state = players.readState(player);
        return state.rank > 0 && !state.fired && !state.resigned
                || players.hasCapability(player, Capability.PROFESSIONAL_JOBS);
    }

    /** Standing still for longer than the salary grace period stops the pay. */
    private boolean active(PlayerGateway player) {
        long now = ctx.clock().nowMillis();
        Activity last = activity.get(player.uuid());
        double threshold = ctx.policies().salaryActivityMoveThreshold;
        if (last == null || Math.abs(player.x() - last.x) > threshold
                || Math.abs(player.y() - last.y) > threshold || Math.abs(player.z() - last.z) > threshold) {
            activity.put(player.uuid(), new Activity(player.x(), player.y(), player.z(), now));
            return true;
        }
        return now - last.movedAt <= ctx.policies().salaryActivityGraceSeconds * 1000L;
    }

    public void onLogout(UUID playerId) {
        activity.remove(playerId);
    }

    // -------------------------------------------------------------- ranks

    public boolean addRank(PlayerGateway actor, String name, int brassPerHour) {
        PayrollStore store = repository.read();
        String rank = key(name);
        if (store.ranks.containsKey(rank)) {
            actor.refuse("straja.payroll.rank_exists", "straja.remedy.fix_retry", rank);
            return false;
        }
        return putRank(actor, store, rank, brassPerHour);
    }

    public boolean setRank(PlayerGateway actor, String name, int brassPerHour) {
        PayrollStore store = repository.read();
        String rank = key(name);
        return knownRank(actor, store, rank) && putRank(actor, store, rank, brassPerHour);
    }

    private boolean putRank(PlayerGateway actor, PayrollStore store, String rank, int brassPerHour) {
        store.ranks.put(rank, brassPerHour);
        repository.write(store);
        record(actor, "", "rank=" + rank + " brassPerHour=" + brassPerHour);
        actor.tellKey("straja.payroll.rank_saved", rank, brassPerHour);
        return true;
    }

    /** A rank with members stays, so nobody loses their wage by accident. */
    public boolean deleteRank(PlayerGateway actor, String name) {
        PayrollStore store = repository.read();
        String rank = key(name);
        if (!knownRank(actor, store, rank)) return false;
        long inRank = store.members.values().stream().filter(member -> member.rank.equals(rank)).count();
        if (inRank > 0) {
            actor.refuse("straja.payroll.rank_in_use", "straja.remedy.fix_retry", rank, inRank);
            return false;
        }
        store.ranks.remove(rank);
        repository.write(store);
        record(actor, "", "rank=" + rank + " deleted");
        actor.tellKey("straja.payroll.rank_deleted", rank);
        return true;
    }

    private static boolean knownRank(PlayerGateway actor, PayrollStore store, String rank) {
        if (store.ranks.containsKey(rank)) return true;
        actor.refuse("straja.payroll.rank_unknown", "straja.remedy.fix_retry", rank,
                store.ranks.isEmpty() ? "-" : String.join(", ", store.ranks.keySet()));
        return false;
    }

    public java.util.Set<String> rankNames() {
        return repository.read().ranks.keySet();
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------ members

    public boolean addMember(PlayerGateway actor, UUID playerId, String playerName, String rankName) {
        PayrollStore store = repository.read();
        String rank = key(rankName);
        if (!knownRank(actor, store, rank)) return false;
        Member member = store.members.computeIfAbsent(playerId.toString(), id -> new Member());
        member.name = playerName;
        // Time already worked is paid at the wage it was earned at.
        if (!member.rank.isEmpty() && !member.rank.equals(rank)) bankTime(store, playerId, member);
        member.rank = rank;
        repository.write(store);
        record(actor, playerName, "rank=" + rank);
        letters.sendText(actor, playerName, Tr.t("Numire pe statul de plată"),
                Tr.t("Ești trecut pe statul de plată cu rangul %s.\n\nPlata: %s alamă pe oră.",
                        rank, store.ranks.get(rank)));
        actor.tellKey("straja.payroll.member_saved", playerName, rank, store.ranks.get(rank));
        return true;
    }

    public boolean removeMember(PlayerGateway actor, String playerName) {
        PayrollStore store = repository.read();
        String id = store.members.entrySet().stream()
                .filter(entry -> entry.getValue().name.equalsIgnoreCase(playerName))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if (id == null) {
            actor.refuse("straja.payroll.member_unknown", "straja.remedy.fix_retry", playerName);
            return false;
        }
        bankTime(store, UUID.fromString(id), store.members.get(id));
        store.members.remove(id);
        repository.write(store);
        payOnline(UUID.fromString(id));
        record(actor, playerName, "removed");
        actor.tellKey("straja.payroll.member_removed", playerName);
        return true;
    }

    // ----------------------------------------------------------- payments

    /** Pays out everything earned so far. A second call right after finds nothing. */
    public int payday(PlayerGateway actor) {
        PayrollStore store = repository.read();
        Map<UUID, Long> paid = new LinkedHashMap<>();
        for (var entry : store.members.entrySet()) {
            UUID id = UUID.fromString(entry.getKey());
            paid.merge(id, bankTime(store, id, entry.getValue()), Long::sum);
        }
        for (UUID id : ctx.players().knownIds()) paid.merge(id, guards.bankSalary(id), Long::sum);
        paid.values().removeIf(amount -> amount <= 0);
        store.lastPaydayAt = ctx.clock().nowMillis();
        repository.write(store);
        paid.keySet().forEach(this::payOnline);
        if (paid.isEmpty()) {
            actor.tellKey("straja.payroll.payday_nothing");
            return 0;
        }
        long total = paid.values().stream().mapToLong(Long::longValue).sum();
        record(actor, "", "payday players=" + paid.size() + " total=" + total);
        actor.tellKey("straja.payroll.payday_done", paid.size(), brassText(total));
        return paid.size();
    }

    /** Extra pay for one player, on top of the salary. */
    public boolean pay(PlayerGateway actor, UUID playerId, String playerName, int brass) {
        long amount = baseCoins(brass);
        if (amount > Integer.MAX_VALUE) {
            actor.refuse("straja.payroll.too_much", "straja.remedy.fix_retry");
            return false;
        }
        owe(playerId, amount, "payroll_pay");
        record(actor, playerName, "pay brass=" + brass);
        payOnline(playerId);
        boolean waiting = owed(playerId) > 0;
        actor.tellKey(waiting ? "straja.payroll.pay_waiting" : "straja.payroll.pay_done", brass, playerName);
        return true;
    }

    /** Turns worked time into an entitlement; seconds short of a full coin stay. */
    private long bankTime(PayrollStore store, UUID playerId, Member member) {
        long wage = baseCoins(store.ranks.getOrDefault(member.rank, 0));
        if (wage <= 0) return 0;
        long amount = Math.min(Integer.MAX_VALUE, member.unpaidSeconds * wage / SECONDS_PER_HOUR);
        if (amount <= 0) return 0;
        // Round the time spent up, so rounding can never pay a coin twice.
        member.unpaidSeconds -= (amount * SECONDS_PER_HOUR + wage - 1) / wage;
        owe(playerId, amount, "payroll_time");
        return amount;
    }

    private void owe(UUID playerId, long amount, String source) {
        settlements.create(playerId.toString(), SettlementCategory.LEGACY_SALARY, amount,
                "PAYROLL:" + playerId + ":" + ctx.ids().token(), source);
    }

    private void payOnline(UUID playerId) {
        PlayerGateway player = ctx.server().findPlayer(playerId);
        if (player == null || !player.isOnline()) return;
        long before = owed(playerId);
        for (Settlement due : settlements.pendingFor(playerId.toString())) settlements.payout(due, player);
        long received = before - owed(playerId);
        if (received > 0) player.tellKey("straja.payroll.received", brassText(received));
    }

    private long owed(UUID playerId) {
        return settlements.pendingFor(playerId.toString()).stream().mapToLong(due -> due.amount).sum();
    }

    // -------------------------------------------------------------- views

    public void showMembers(PlayerGateway viewer) {
        PayrollStore store = repository.read();
        if (store.ranks.isEmpty()) {
            viewer.tellKey("straja.payroll.empty");
            return;
        }
        for (var rank : store.ranks.entrySet()) {
            var names = store.members.values().stream()
                    .filter(member -> member.rank.equals(rank.getKey())).map(member -> member.name).toList();
            viewer.tell(Tr.t("§e%s §7(%s alamă/oră): §f%s", rank.getKey(), rank.getValue(),
                    names.isEmpty() ? "-" : String.join(", ", names)));
        }
    }

    /** What each player has earned since the last payday, and what still waits for pickup. */
    public void showLedger(PlayerGateway viewer) {
        PayrollStore store = repository.read();
        Map<String, Long> earned = new LinkedHashMap<>();
        Map<String, Long> waiting = new LinkedHashMap<>();
        for (UUID id : ctx.players().knownIds()) {
            earned.merge(id.toString(), (long) Math.max(0, players.state(id).unpaidSalary), Long::sum);
        }
        store.members.forEach((id, member) -> earned.merge(id,
                member.unpaidSeconds * baseCoins(store.ranks.getOrDefault(member.rank, 0)) / SECONDS_PER_HOUR,
                Long::sum));
        for (Settlement due : settlements.all()) {
            if (due.status == SettlementStatus.PENDING || due.status == SettlementStatus.FAILED_RETRYABLE) {
                waiting.merge(due.playerUuid, due.amount, Long::sum);
            }
        }
        var ids = new java.util.LinkedHashSet<>(earned.keySet());
        ids.addAll(waiting.keySet());
        boolean any = false;
        for (String id : ids) {
            long due = earned.getOrDefault(id, 0L);
            long pending = waiting.getOrDefault(id, 0L);
            if (due <= 0 && pending <= 0) continue;
            any = true;
            viewer.tell(Tr.t("§e%s§7: câștigat §f%s§7, de ridicat §f%s", nameOf(store, id),
                    brassText(due), brassText(pending)));
        }
        if (!any) viewer.tellKey("straja.payroll.ledger_empty");
    }

    private String nameOf(PayrollStore store, String id) {
        Member member = store.members.get(id);
        if (member != null) return member.name;
        try {
            String known = players.state(UUID.fromString(id)).lastKnownName;
            return known == null || known.isBlank() ? id : known;
        } catch (IllegalArgumentException notAUuid) {
            return id;
        }
    }

    /** Hands the reader the pay rules as a book. */
    public void giveBook(PlayerGateway reader) {
        StringBuilder rates = new StringBuilder();
        repository.read().ranks.forEach((rank, brass) ->
                rates.append(Tr.t("%s: %s alamă/oră", rank, brass)).append('\n'));
        letters.sendText(reader, reader.name(), Tr.t("Regulament de plată"),
                Tr.t("Gărzile sunt plătite pentru timpul de serviciu. Ceilalți angajați sunt plătiți cât "
                        + "sunt conectați și activi.\n\nPlata se face la ziua de plată. Dacă nu ești "
                        + "conectat, o primești la următoarea conectare.")
                        + (rates.isEmpty() ? "" : "\n\n" + rates));
    }

    private String brassText(long baseCoins) {
        long ratio = Math.max(1, ctx.policies().coinTierRatio);
        long brass = baseCoins / ratio;
        long bronze = baseCoins % ratio;
        if (bronze == 0) return Tr.t("%s alamă", brass);
        return brass == 0 ? Tr.t("%s bronz", bronze) : Tr.t("%s alamă și %s bronz", brass, bronze);
    }

    private void record(PlayerGateway actor, String target, String details) {
        audit.record(AuditActions.PAYROLL_CHANGE, actor.name(), actor.uuid().toString(), target, "",
                AuditResults.SUCCESS, details);
    }
}
