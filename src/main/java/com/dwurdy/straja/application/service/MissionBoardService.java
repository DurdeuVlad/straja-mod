package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.Mission;
import com.dwurdy.straja.domain.model.MissionPosting;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.StoragePoint;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Mission boards and deposit chests (#262). An officer pins a sealed order to
 * a board by clicking it with the Order Book. Guards click the board to take
 * an order or turn one in. Items dropped into a deposit chest count for the
 * player who closes it.
 */
public final class MissionBoardService {
    public static final String BOARD = "board";
    public static final String DEPOSIT = "deposit";
    /** Click action ids, followed by ":" and the order or mission id. */
    public static final String TAKE_ACTION = "board-take";
    public static final String TURN_IN_ACTION = "board-turn-in";
    public static final String REMOVE_ACTION = "board-remove";
    private static final long LINK_TTL_MS = 120_000;

    private final StrajaContext ctx;
    private final PlayerService players;
    private final MissionService missions;
    private final Map<UUID, String> picks = new HashMap<>();
    private final Map<UUID, StoragePoint> openDeposits = new HashMap<>();

    public MissionBoardService(StrajaContext ctx, PlayerService players, MissionService missions) {
        this.ctx = ctx;
        this.players = players;
        this.missions = missions;
    }

    // -------------------------------------------------------------- setup

    /** Arms the admin's next click on a chest or barrel; the same command again disarms it. */
    public void togglePick(PlayerGateway admin, String kind) {
        if (picks.remove(admin.uuid(), kind)) {
            admin.tellKey("straja.board.pick_off");
            return;
        }
        picks.put(admin.uuid(), kind);
        admin.tellKey(BOARD.equals(kind) ? "straja.board.pick_board" : "straja.board.pick_deposit");
    }

    /** True when the click was used up and the block must not open. */
    public boolean onClick(PlayerGateway player, String dimension, int x, int y, int z) {
        String kind = picks.get(player.uuid());
        if (kind != null) {
            toggle(player, kind, new StoragePoint(dimension, x, y, z));
            return true;
        }
        var store = ctx.missions().read();
        if (store.boards.isEmpty() && store.deposits.isEmpty()) return false;
        String key = ctx.containers().canonicalKey(dimension, x, y, z);
        if (registered(store.deposits, key)) {
            openDeposits.put(player.uuid(), new StoragePoint(dimension, x, y, z));
            return false;
        }
        if (!registered(store.boards, key)) return false;
        if (missions.holdsSealedOrder(player)) missions.postDraft(player);
        else show(player);
        return true;
    }

    private void toggle(PlayerGateway admin, String kind, StoragePoint point) {
        if (!ctx.containers().isContainer(point.dimension(), point.x(), point.y(), point.z())) {
            admin.refuse("straja.storage.pick_not_container", "straja.remedy.fix_retry");
            return;
        }
        picks.remove(admin.uuid());
        var store = ctx.missions().read();
        String key = ctx.containers().canonicalKey(point.dimension(), point.x(), point.y(), point.z());
        var points = BOARD.equals(kind) ? store.boards : store.deposits;
        var others = BOARD.equals(kind) ? store.deposits : store.boards;
        boolean removed = points.removeIf(p -> key(p).equals(key));
        if (!removed) {
            others.removeIf(p -> key(p).equals(key));
            points.add(point);
        }
        ctx.missions().write(store);
        String message = BOARD.equals(kind) ? "straja.board.board_" : "straja.board.deposit_";
        admin.tellKey(message + (removed ? "removed" : "added"), point.key());
    }

    private String key(StoragePoint point) {
        return ctx.containers().canonicalKey(point.dimension(), point.x(), point.y(), point.z());
    }

    private boolean registered(List<StoragePoint> points, String key) {
        return points.stream().anyMatch(point -> key(point).equals(key));
    }

    public void onLogout(UUID playerId) {
        picks.remove(playerId);
        openDeposits.remove(playerId);
    }

    // ----------------------------------------------------------- deposits

    /** Credits what the player left in the deposit chest they just closed. */
    public void onContainerClosed(PlayerGateway player) {
        StoragePoint point = openDeposits.remove(player.uuid());
        if (point != null) missions.collectDeposit(player, point);
    }

    // -------------------------------------------------------------- board

    public void show(PlayerGateway player) {
        if (!member(player)) {
            player.refuse("straja.board.members_only", "straja.remedy.instructor");
            return;
        }
        var store = ctx.missions().read();
        long now = ctx.clock().nowMillis();
        player.tellKey("straja.board.title");
        int shown = 0;
        for (MissionPosting posting : store.postings) {
            boolean own = missions.canRemove(player, posting);
            boolean open = missions.takeProblem(player, posting) == null;
            if (posting.expiresAt <= now || !own && !open) continue;
            var links = new ArrayList<PlayerGateway.ActionLink>();
            if (open) links.add(link(Tr.t("Take mission"), TAKE_ACTION, posting.id));
            if (own) links.add(link(Tr.t("Take down"), REMOVE_ACTION, posting.id));
            player.tellAction("straja.board.entry", links, posting.id, missions.readable(posting.objective),
                    posting.minutes, posting.reward, posting.copiesLeft);
            shown++;
        }
        for (Mission mission : store.missions) {
            if (!missions.workingOn(player, mission)) continue;
            var links = mission.goal == null ? List.<PlayerGateway.ActionLink>of()
                    : List.of(link(Tr.t("Turn in"), TURN_IN_ACTION, mission.id));
            player.tellAction("straja.board.active", links, mission.id, mission.objective,
                    missions.progressText(player, mission));
            shown++;
        }
        if (shown == 0) player.tellKey("straja.board.empty");
    }

    private static PlayerGateway.ActionLink link(String label, String action, String id) {
        return new PlayerGateway.ActionLink(label, action + ":" + id, LINK_TTL_MS);
    }

    public boolean take(PlayerGateway player, String postingId) {
        return atBoard(player) && missions.takePosting(player, postingId);
    }

    public boolean turnIn(PlayerGateway player, String missionId) {
        return atBoard(player) && missions.report(player, missionId, "");
    }

    public boolean remove(PlayerGateway player, String postingId) {
        return missions.removePosting(player, postingId);
    }

    private boolean atBoard(PlayerGateway player) {
        if (!member(player)) {
            player.refuse("straja.board.members_only", "straja.remedy.instructor");
            return false;
        }
        double reach = ctx.policies().missionBoardReach;
        for (StoragePoint board : ctx.missions().read().boards) {
            double dx = player.x() - board.x() - 0.5;
            double dy = player.y() - board.y() - 0.5;
            double dz = player.z() - board.z() - 0.5;
            if (board.dimension().equals(player.dimension()) && dx * dx + dy * dy + dz * dz <= reach * reach) {
                return true;
            }
        }
        player.refuse("straja.board.too_far", "straja.remedy.retry");
        return false;
    }

    /** /straja board: the same list for players who prefer typing, at a board. */
    public void showNearby(PlayerGateway player) {
        if (atBoard(player)) show(player);
    }

    private boolean member(PlayerGateway player) {
        var state = players.state(player);
        return players.isCommissioner(player)
                || state.rank >= Rank.TRAINEE.level() && !state.fired && !state.resigned && !state.suspended;
    }
}
