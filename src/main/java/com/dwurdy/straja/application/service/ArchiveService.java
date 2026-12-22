package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.ArchiveStore;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.StrajaPolicies;

import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/**
 * Paper archive: folders, sheets, signatures, numbered carbon copies and
 * official-envelope sends. Port of the KubeJS archive system.
 */
public class ArchiveService implements ArchiveRoleplayUseCase {
    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;

    public ArchiveService(StrajaContext ctx, PlayerService players, AuditService audit) {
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

    private static String norm(String value) {
        return value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private boolean canArchive(PlayerGateway player) {
        if (!p().archiveEnabled) return false;
        if (p().archiveCommissionerAlways && players.isCommissioner(player)) return true;
        return ctx.archive().read().archivists.containsKey(player.uuid().toString());
    }

    private boolean canSign(PlayerGateway player) {
        return players.isCommissioner(player) || players.state(player).rank >= 4;
    }

    private boolean isFolderOwner(PlayerGateway player, ArchiveStore.Folder folder) {
        return PlayerService.identityMatches(player, folder.ownerUuid, folder.owner);
    }

    private boolean canReadFolder(PlayerGateway player, ArchiveStore.Folder folder) {
        if (canArchive(player) || canSign(player) || isFolderOwner(player, folder)) return true;
        for (var reader : folder.readers) {
            if (reader != null && PlayerService.identityMatches(player, reader.uuid, reader.name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Persisted read authority for a sheet: folder access, an explicit sheet
     * recipient, or a DELIVERED copy/envelope issued for this original. Item
     * metadata is never consulted.
     */
    private boolean canReadSheet(PlayerGateway player, ArchiveStore store, ArchiveStore.Sheet sheet) {
        if (sheet == null) return false;
        var folder = store.folders.get(sheet.folderId);
        if (folder != null && canReadFolder(player, folder)) return true;
        for (var recipient : sheet.recipients) {
            if (recipient != null
                    && PlayerService.identityMatches(player, recipient.uuid, recipient.name)) {
                return true;
            }
        }
        for (var copy : store.copies) {
            if (copy == null || !sheet.id.equals(copy.originalId)
                    || !"DELIVERED".equals(copy.status)) continue;
            if (PlayerService.identityMatches(player, copy.recipientUuid, copy.recipientName)) {
                return true;
            }
        }
        return false;
    }

    private boolean canEditFolder(PlayerGateway player, ArchiveStore.Folder folder) {
        return "OPEN".equals(folder.status) && canArchive(player);
    }

    // ------------------------------------------------------------ projection

    @Override
    public List<AvailableAction> availableActions(PlayerGateway player) {
        if (player == null) return List.of();
        var actions = new ArrayList<AvailableAction>();
        actions.add(new AvailableAction(Action.LIST, ""));
        ArchiveStore store = ctx.archive().read();
        boolean archivist = canArchive(player);
        boolean signer = canSign(player);
        boolean authority = archivist || signer;
        if (archivist) actions.add(new AvailableAction(Action.CREATE_FOLDER, ""));
        for (var folder : store.folders.values()) {
            if (folder == null || folder.id == null || folder.id.isBlank()
                    || !canReadFolder(player, folder)) continue;
            actions.add(new AvailableAction(Action.READ_FOLDER, folder.id));
            if (archivist) {
                actions.add(new AvailableAction(Action.ISSUE_FOLDER, folder.id));
                if ("OPEN".equals(folder.status)) {
                    actions.add(new AvailableAction(Action.NEW_SHEET, folder.id));
                }
            }
        }
        boolean stamp = player.inventory().countOf("straja:archive_stamp") >= 1;
        boolean carbon = player.inventory().countOf("straja:carbon_paper") >= 1;
        boolean envelope = player.inventory().countOf("straja:official_envelope") >= 1;
        for (var sheet : store.sheets.values()) {
            if (sheet == null || sheet.id == null || sheet.id.isBlank()) continue;
            if (!canReadSheet(player, store, sheet)) continue;
            actions.add(new AvailableAction(Action.READ_SHEET, sheet.id));
            var folder = store.folders.get(sheet.folderId);
            if ("DRAFT".equals(sheet.status) && folder != null
                    && canEditFolder(player, folder)) {
                actions.add(new AvailableAction(Action.EDIT_SHEET, sheet.id));
                actions.add(new AvailableAction(Action.SET_RECIPIENTS, sheet.id));
                if (sheet.content != null && !sheet.content.isBlank()) {
                    actions.add(new AvailableAction(Action.SUBMIT_SHEET, sheet.id));
                }
            }
            if ("PENDING_SIGNATURE".equals(sheet.status) && signer && stamp) {
                actions.add(new AvailableAction(Action.SIGN_SHEET, sheet.id));
            }
            if ("SIGNED".equals(sheet.status) && !sheet.revoked && authority) {
                if (carbon && sheet.originId == null) {
                    actions.add(new AvailableAction(Action.COPY_SHEET, sheet.id));
                }
                if (envelope) actions.add(new AvailableAction(Action.PACK_ENVELOPE, sheet.id));
                actions.add(new AvailableAction(Action.ISSUE_DOCUMENT, sheet.id));
                actions.add(new AvailableAction(Action.REVOKE_SHEET, sheet.id));
            }
        }
        return List.copyOf(actions);
    }

    @Override
    public Limits limits() {
        return new Limits(
                Math.min(2000, Math.max(1, p().archiveMaxTitleLength)),
                Math.min(2000, Math.max(1, p().archiveMaxContentLength)),
                Math.min(2000, Math.max(1, p().archiveMaxRecipients * 41)),
                240, 80);
    }

    // ---------------------------------------------------------------- roles

    public boolean grantArchivist(PlayerGateway actor, PlayerGateway target, boolean enabled) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.archive.authorize_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        if (target == null) {
            actor.refuse("straja.common.target_offline", "straja.remedy.wait");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        if (enabled) store.archivists.put(target.uuid().toString(), target.name());
        else store.archivists.remove(target.uuid().toString());
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_ROLE, actor.name(), actor.uuid().toString(), target.name(), target.uuid().toString(), AuditResults.SUCCESS, enabled ? "granted" : "revoked");
        actor.tell(Tr.t("Archivist %s%s", target.name(),
                (enabled ? Tr.t(" authorized.") : Tr.t(" deactivated."))));
        return true;
    }

    // ---------------------------------------------------------------- folders

    @Override
    public boolean createFolder(PlayerGateway player, String title, String department) {
        if (!canArchive(player)) {
            player.refuse("straja.archive.create_dossier_rank", "straja.remedy.archivist");
            return false;
        }
        if (title == null || title.isBlank() || title.length() > p().archiveMaxTitleLength) {
            player.refuse("straja.archive.title_required", "straja.remedy.fix_retry", p().archiveMaxTitleLength);
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        long owned = store.folders.values().stream().filter(f -> player.uuid().toString().equals(f.ownerUuid)).count();
        if (owned >= p().archiveMaxFoldersPerOwner) {
            player.refuse("straja.archive.owner_limit", "straja.remedy.wait");
            return false;
        }
        ArchiveStore.Folder folder = new ArchiveStore.Folder();
        folder.id = "D-" + (store.nextFolderNumber++);
        folder.title = title.trim();
        folder.department = department == null || department.isBlank() ? "Straja" : department.trim().substring(0, Math.min(80, department.trim().length()));
        folder.owner = player.name();
        folder.ownerUuid = player.uuid().toString();
        folder.status = "OPEN";
        folder.createdAt = now();
        store.folders.put(folder.id, folder);
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_FOLDER_CREATE, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "created folderId=" + folder.id);
        player.tell(Tr.t("Folder created: %s: %s [%s]", folder.id, folder.title, folder.status));
        return true;
    }

    public boolean folderStatus(PlayerGateway player, String id, String status) {
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Folder folder = store.folders.get(id);
        if (folder == null || !canReadFolder(player, folder)) {
            player.refuse("straja.archive.dossier_missing", "straja.remedy.retry");
            return false;
        }
        if (!canArchive(player) && !isFolderOwner(player, folder)) {
            player.refuse("straja.archive.dossier_readonly", "straja.remedy.archivist");
            return false;
        }
        folder.status = "CLOSED".equalsIgnoreCase(status) ? "CLOSED" : "OPEN";
        ctx.archive().write(store);
        player.tell(Tr.t("Folder %s is now %s.", folder.id, folder.status));
        return true;
    }

    @Override
    public void listFolders(PlayerGateway player) {
        ArchiveStore store = ctx.archive().read();
        int shown = 0;
        for (ArchiveStore.Folder folder : store.folders.values()) {
            if (!canReadFolder(player, folder)) continue;
            player.tell(Tr.t("%s: %s [%s] %s | sheets: %s", folder.id, folder.title, folder.status,
                    folder.department, folder.sheetIds.size()));
            if (++shown >= 30) break;
        }
        if (shown == 0) player.refuse("straja.archive.no_dossiers", "straja.remedy.archivist");
    }

    @Override
    public void readFolder(PlayerGateway player, String id) {
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Folder folder = store.folders.get(id);
        if (folder == null || !canReadFolder(player, folder)) {
            player.refuse("straja.archive.dossier_missing", "straja.remedy.retry");
            return;
        }
        player.tell(Tr.t("%s: %s [%s] dept %s | owner %s", folder.id, folder.title, folder.status,
                folder.department, folder.owner));
        for (String sheetId : folder.sheetIds) {
            ArchiveStore.Sheet sheet = store.sheets.get(sheetId);
            if (sheet != null) player.tell("  " + sheet.id + " — " + sheet.title + " [" + sheet.status + "] rev " + sheet.revision);
        }
    }

    /**
     * Issues a bound copy of the folder item: the physical item is delivered
     * first, then the recipient is persisted as a reader. A failed delivery
     * leaves no grant behind.
     */
    @Override
    public boolean issueFolder(PlayerGateway player, String id, String targetName) {
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Folder folder = id == null ? null : store.folders.get(id);
        if (folder == null || !(canArchive(player) || canReadFolder(player, folder))) {
            player.refuse("straja.archive.dossier_missing", "straja.remedy.retry");
            return false;
        }
        PlayerGateway target = targetName == null ? null : ctx.server().findPlayer(targetName);
        if (target == null || target.uuid() == null
                || target.uuid().equals(player.uuid())) {
            player.refuse("straja.archive.target_offline", "straja.remedy.fix_retry");
            return false;
        }
        var spec = ItemSpec.of("straja:archive_folder", 1)
                .withData("ArchiveFolderId", folder.id)
                .named(Tr.t("Folder: %s", folder.title));
        if (!target.inventory().canReceive(List.of(spec))) {
            player.refuse("straja.archive.target_full_dossier", "straja.remedy.fix_retry");
            return false;
        }
        if (!target.giveVerified(spec)) {
            player.refuse("straja.archive.dossier_undelivered", "straja.remedy.retry");
            return false;
        }
        if (folder.readers.stream().noneMatch(r -> r != null
                && PlayerService.identityMatches(target, r.uuid, r.name))) {
            var reader = new ArchiveStore.Recipient();
            reader.name = target.name();
            reader.key = norm(target.name());
            reader.uuid = target.uuid().toString();
            folder.readers.add(reader);
            ctx.archive().write(store);
        }
        audit.record(AuditActions.ARCHIVE_FOLDER_ISSUE, player.name(), player.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS,
                "folderId=" + folder.id);
        player.tell(Tr.t("Folder %s was issued to %s.", folder.id, target.name()));
        target.tell(Tr.t("You received folder %s: %s.", folder.id, folder.title));
        return true;
    }

    // ---------------------------------------------------------------- sheets

    @Override
    public boolean newSheet(PlayerGateway player, String folderId, String type, String title) {
        if (!canArchive(player)) {
            player.refuse("straja.archive.create_sheet_rank", "straja.remedy.archivist");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Folder folder = store.folders.get(folderId);
        if (folder == null || !canEditFolder(player, folder)) {
            player.refuse("straja.archive.dossier_closed", "straja.remedy.retry");
            return false;
        }
        if (title == null || title.isBlank() || title.length() > p().archiveMaxTitleLength) {
            player.refuse("straja.archive.sheet_title_required", "straja.remedy.fix_retry", p().archiveMaxTitleLength);
            return false;
        }
        long count = store.sheets.values().stream().filter(s -> folder.id.equals(s.folderId) && s.originId == null).count();
        if (count >= p().archiveMaxSheetsPerFolder) {
            player.refuse("straja.archive.sheets_limit", "straja.remedy.wait");
            return false;
        }
        ArchiveStore.Sheet sheet = new ArchiveStore.Sheet();
        sheet.id = "A-" + (store.nextSheetNumber++);
        sheet.folderId = folder.id;
        String kind = type == null || type.isBlank()
                ? Tr.t("NOTE") : type.toUpperCase(java.util.Locale.ROOT);
        sheet.type = kind.substring(0, Math.min(32, kind.length()));
        sheet.title = title.trim();
        sheet.author = player.name();
        sheet.authorUuid = player.uuid().toString();
        sheet.authorKey = norm(player.name());
        sheet.status = "DRAFT";
        sheet.createdAt = now();
        sheet.updatedAt = now();
        store.sheets.put(sheet.id, sheet);
        folder.sheetIds.add(sheet.id);
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_SHEET_CREATE, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "draft_created sheetId=" + sheet.id + " folderId=" + folder.id);
        player.tell(Tr.t("Sheet created: %s: %s [DRAFT]", sheet.id, sheet.title));
        return true;
    }

    @Override
    public boolean editSheet(PlayerGateway player, String id, String content) {
        if (!canArchive(player)) {
            player.refuse("straja.archive.edit_rank", "straja.remedy.archivist");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Sheet sheet = store.sheets.get(id);
        ArchiveStore.Folder folder = sheet == null ? null : store.folders.get(sheet.folderId);
        if (sheet == null || folder == null || !canEditFolder(player, folder)) {
            player.refuse("straja.archive.sheet_missing", "straja.remedy.retry");
            return false;
        }
        if (!"DRAFT".equals(sheet.status)) {
            player.refuse("straja.archive.sheet_locked", "straja.remedy.archivist");
            return false;
        }
        if (content != null && content.length() > p().archiveMaxContentLength) {
            player.refuse("straja.archive.content_too_long", "straja.remedy.fix_retry", p().archiveMaxContentLength);
            return false;
        }
        sheet.content = content == null ? "" : content;
        sheet.updatedAt = now();
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_SHEET_WRITE, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "draft_updated sheetId=" + sheet.id);
        player.tell(Tr.t("Draft saved: %s.", sheet.id));
        return true;
    }

    @Override
    public boolean setRecipients(PlayerGateway player, String id, String rawRecipients) {
        if (!canArchive(player)) {
            player.refuse("straja.archive.recipients_rank", "straja.remedy.archivist");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Sheet sheet = store.sheets.get(id);
        ArchiveStore.Folder folder = sheet == null ? null : store.folders.get(sheet.folderId);
        if (sheet == null || folder == null || !canEditFolder(player, folder) || !"DRAFT".equals(sheet.status)) {
            player.refuse("straja.archive.recipients_draft", "straja.remedy.fix_retry");
            return false;
        }
        List<ArchiveStore.Recipient> unique = new ArrayList<>();
        for (String token : (rawRecipients == null ? "" : rawRecipients).split(",")) {
            String name = token.trim();
            if (name.isEmpty()) continue;
            name = name.substring(0, Math.min(40, name.length()));
            PlayerGateway online = ctx.server().findPlayer(name);
            String uuid = online == null || online.uuid() == null ? "" : online.uuid().toString();
            String resolvedName = online == null ? name : online.name();
            final String pinnedUuid = uuid;
            boolean duplicate = unique.stream().anyMatch(r ->
                    (!pinnedUuid.isEmpty() && pinnedUuid.equals(r.uuid))
                            || norm(r.name).equals(norm(resolvedName)));
            if (duplicate) continue;
            var recipient = new ArchiveStore.Recipient();
            recipient.name = resolvedName.substring(0, Math.min(40, resolvedName.length()));
            recipient.key = norm(resolvedName);
            recipient.uuid = pinnedUuid;
            unique.add(recipient);
        }
        if (unique.size() > p().archiveMaxRecipients) {
            player.refuse("straja.archive.too_many_recipients", "straja.remedy.fix_retry");
            return false;
        }
        sheet.recipients = unique;
        sheet.updatedAt = now();
        ctx.archive().write(store);
        player.tell(Tr.t("Recipients saved: %s.",
                (unique.isEmpty() ? Tr.t("none") : String.join(", ", unique.stream().map(r -> r.name).toList()))));
        return true;
    }

    @Override
    public boolean submitSheet(PlayerGateway player, String id) {
        if (!canArchive(player)) {
            player.refuse("straja.archive.submit_rank", "straja.remedy.archivist");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Sheet sheet = store.sheets.get(id);
        ArchiveStore.Folder folder = sheet == null ? null : store.folders.get(sheet.folderId);
        if (sheet == null || folder == null || !canEditFolder(player, folder) || !"DRAFT".equals(sheet.status)) {
            player.refuse("straja.archive.submit_draft", "straja.remedy.fix_retry");
            return false;
        }
        if (sheet.content == null || sheet.content.isEmpty()) {
            player.refuse("straja.archive.write_first", "straja.remedy.fix_retry");
            return false;
        }
        sheet.status = "PENDING_SIGNATURE";
        sheet.submittedAt = now();
        sheet.updatedAt = now();
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_SHEET_SUBMIT, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "pending_signature sheetId=" + sheet.id);
        player.tell(Tr.t("Sheet %s is waiting for the signature of the Commissioner or an officer (Captain+).", sheet.id));
        return true;
    }

    @Override
    public void readSheet(PlayerGateway player, String id) {
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Sheet sheet = store.sheets.get(id);
        if (sheet == null || !canReadSheet(player, store, sheet)) {
            player.refuse("straja.archive.sheet_no_access", "straja.remedy.retry");
            return;
        }
        player.tell(Tr.t("%s: %s [%s] type %s revision %s", sheet.id, sheet.title, sheet.status, sheet.type,
                sheet.revision));
        player.tell(Tr.t("Author: %s | Recipients: %s", sheet.author, String.join(", ",
                sheet.recipients.stream().filter(r -> r != null).map(r -> r.name).toList())));
        player.tell(sheet.content == null || sheet.content.isEmpty() ? Tr.t("(empty draft)") : sheet.content);
    }

    public void listSheets(PlayerGateway player, String folderId) {
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Folder folder = store.folders.get(folderId);
        if (folder == null || !canReadFolder(player, folder)) {
            player.refuse("straja.archive.dossier_missing", "straja.remedy.retry");
            return;
        }
        List<String> lines = new ArrayList<>();
        for (String sheetId : folder.sheetIds) {
            ArchiveStore.Sheet sheet = store.sheets.get(sheetId);
            if (sheet != null) lines.add(sheet.id + " [" + sheet.status + "] " + sheet.title);
        }
        player.tell(lines.isEmpty() ? Tr.t("The folder has no sheets.") : String.join(" | ", lines));
    }

    @Override
    public boolean signSheet(PlayerGateway player, String id, String reason) {
        if (!canSign(player)) {
            player.refuse("straja.archive.sign_rank", "straja.remedy.ask_commissioner");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Sheet sheet = store.sheets.get(id);
        ArchiveStore.Folder folder = sheet == null ? null : store.folders.get(sheet.folderId);
        if (sheet == null || folder == null || !canReadFolder(player, folder) || !"PENDING_SIGNATURE".equals(sheet.status)) {
            player.refuse("straja.archive.sign_not_ready", "straja.remedy.archivist");
            return false;
        }
        if (player.inventory().countOf("straja:archive_stamp") < 1) {
            player.refuse("straja.archive.need_stamp", "straja.remedy.fix_retry");
            return false;
        }
        if (reason != null && reason.length() > 240) {
            player.refuse("straja.archive.reason_too_long", "straja.remedy.fix_retry");
            return false;
        }
        sheet.status = "SIGNED";
        sheet.signedAt = now();
        var signer = new ArchiveStore.Signer();
        signer.key = norm(player.name());
        signer.uuid = player.uuid().toString();
        signer.name = player.name();
        sheet.signedBy = signer;
        sheet.signatureReason = reason == null || reason.isBlank() ? Tr.t("verified") : reason.trim();
        sheet.updatedAt = now();
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_SHEET_SIGN, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "signed sheetId=" + sheet.id + " signer=" + player.name());
        player.refuse("straja.archive.signed_locked", "straja.remedy.fix_retry", sheet.id);
        return true;
    }

    @Override
    public boolean revokeSheet(PlayerGateway player, String id) {
        if (!canSign(player) && !canArchive(player)) {
            player.refuse("straja.archive.revoke_rank", "straja.remedy.ask_commissioner");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Sheet sheet = store.sheets.get(id);
        if (sheet == null) {
            player.refuse("straja.archive.sheet_gone", "straja.remedy.retry");
            return false;
        }
        sheet.status = "REVOKED";
        sheet.revoked = true;
        sheet.updatedAt = now();
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_SHEET_REVOKE, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "revoked sheetId=" + sheet.id);
        player.tell(Tr.t("Document %s was revoked.", sheet.id));
        return true;
    }

    // ---------------------------------------------------------------- copies

    @Override
    public boolean copySheet(PlayerGateway player, String id, Integer rawCount, String rawTargets) {
        if (!canArchive(player) && !canSign(player)) {
            player.refuse("straja.archive.copy_rank", "straja.remedy.archivist");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Sheet sheet = store.sheets.get(id);
        ArchiveStore.Folder folder = sheet == null ? null : store.folders.get(sheet.folderId);
        if (sheet == null || folder == null || !canReadFolder(player, folder) || !"SIGNED".equals(sheet.status) || sheet.originId != null) {
            player.refuse("straja.archive.copy_original", "straja.remedy.fix_retry");
            return false;
        }
        List<String> targets = new ArrayList<>();
        if (rawTargets != null && !rawTargets.isBlank()) {
            for (String token : rawTargets.split(",")) if (!token.trim().isEmpty()) targets.add(token.trim());
        } else {
            for (var recipient : sheet.recipients) targets.add(recipient.name);
        }
        int requested = rawCount != null ? rawCount : targets.size();
        if (requested < 1 || requested > p().archiveMaxCopiesPerOperation) {
            player.refuse("straja.archive.copy_count", "straja.remedy.fix_retry");
            return false;
        }
        if (targets.isEmpty()) {
            player.refuse("straja.archive.need_recipient", "straja.remedy.fix_retry");
            return false;
        }
        while (targets.size() < requested) targets.add(targets.get(targets.size() % Math.max(1, targets.size())));
        if (targets.size() > requested) targets = new ArrayList<>(targets.subList(0, requested));
        String carbon = "straja:carbon_paper";
        if (player.inventory().countOf(carbon) < requested) {
            player.refuse("straja.archive.indigo_short", "straja.remedy.archivist", requested);
            return false;
        }
        // Capacity preflight for online targets — abort before consuming carbon.
        List<String> unavailable = new ArrayList<>();
        for (String target : targets) {
            PlayerGateway online = ctx.server().findPlayer(target);
            if (online == null) continue;
            var stack = copyStack(sheet);
            if (!online.inventory().canReceive(List.of(stack))) unavailable.add(target);
        }
        if (!unavailable.isEmpty()) {
            player.refuse("straja.archive.copy_inv_full", "straja.remedy.retry", String.join(", ", unavailable));
            return false;
        }
        ArchiveStore.Operation operation = new ArchiveStore.Operation();
        operation.id = "OP-" + now() + "-" + store.operations.size();
        operation.kind = "COPY";
        operation.status = "PREPARED";
        operation.actor = player.uuid().toString();
        operation.sheetId = sheet.id;
        operation.count = requested;
        operation.createdAt = now();
        store.operations.add(operation);
        if (!extractAll(player, carbon, requested)) {
            operation.status = "ABORTED";
            ctx.archive().write(store);
            player.refuse("straja.archive.indigo_consume_fail", "straja.remedy.retry");
            return false;
        }
        operation.status = "CONSUMED";
        int nextNumber = (int) store.copies.stream().filter(c -> sheet.id.equals(c.originalId)).count() + 1;
        for (String targetName : targets) {
            ArchiveStore.Copy copy = new ArchiveStore.Copy();
            copy.id = "CP-" + (store.nextCopyNumber++);
            copy.originalId = sheet.id;
            copy.folderId = folder.id;
            copy.copyNumber = nextNumber++;
            copy.totalCopies = requested;
            copy.recipientName = targetName;
            copy.recipientKey = norm(targetName);
            copy.status = "PENDING";
            copy.createdAt = now();
            PlayerGateway online = ctx.server().findPlayer(targetName);
            if (online != null) {
                copy.recipientUuid = online.uuid().toString();
                if (online.giveVerified(copyStack(sheet))) {
                    copy.status = "DELIVERED";
                    copy.deliveredAt = now();
                } else {
                    copy.deliveryError = "delivery_failed";
                }
            }
            store.copies.add(copy);
        }
        long pending = store.copies.stream().filter(c -> sheet.id.equals(c.originalId)
                && c.createdAt >= operation.createdAt && "PENDING".equals(c.status)).count();
        operation.status = pending > 0 ? "COMPLETED_WITH_PENDING" : "COMPLETED";
        operation.completedAt = now();
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_SHEET_COPY, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS,
                (pending > 0 ? "copies_created_with_pending" : "copies_created") + " sheetId=" + sheet.id + " count=" + requested + " pending=" + pending);
        player.tell(Tr.t("%s numbered copies of %s were made%s", requested, sheet.id,
                (pending > 0 ? Tr.t("; some are still pending and will be retried.") : ".")));
        return true;
    }

    private ItemSpec copyStack(ArchiveStore.Sheet sheet) {
        return ItemSpec.of("straja:archive_document", 1)
                .withData("ArchiveKind", "COPY")
                .withData("ArchiveCopyOf", sheet.id)
                .withData("ArchiveTitle", sheet.title)
                .named(Tr.t("Copy %s: %s", sheet.id, sheet.title));
    }

    private boolean extractAll(PlayerGateway player, String itemId, int amount) {
        int remaining = amount;
        var inventory = player.inventory();
        for (int slot = 0; slot < inventory.slots() && remaining > 0; slot++) {
            var stack = inventory.stackAt(slot);
            if (stack == null || !itemId.equals(stack.id())) continue;
            remaining -= inventory.extract(slot, remaining).count();
        }
        return remaining <= 0;
    }

    // ---------------------------------------------------------------- envelopes

    @Override
    public boolean packEnvelope(PlayerGateway player, String id, String targetName) {
        if (!canArchive(player) && !canSign(player)) {
            player.refuse("straja.archive.pack_rank", "straja.remedy.archivist");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Sheet sheet = store.sheets.get(id);
        ArchiveStore.Folder folder = sheet == null ? null : store.folders.get(sheet.folderId);
        if (sheet == null || folder == null || !canReadFolder(player, folder) || !"SIGNED".equals(sheet.status)) {
            player.refuse("straja.archive.pack_unsigned", "straja.remedy.fix_retry");
            return false;
        }
        if (targetName == null || targetName.isBlank()) {
            player.refuse("straja.archive.name_recipient", "straja.remedy.fix_retry");
            return false;
        }
        String envelopeId = "straja:official_envelope";
        if (player.inventory().countOf(envelopeId) < 1) {
            player.refuse("straja.archive.need_envelope", "straja.remedy.fix_retry");
            return false;
        }
        PlayerGateway target = ctx.server().findPlayer(targetName);
        ArchiveStore.Copy copy = new ArchiveStore.Copy();
        copy.id = "CP-" + (store.nextCopyNumber++);
        copy.originalId = sheet.id;
        copy.folderId = folder.id;
        copy.recipientName = targetName;
        copy.recipientKey = norm(targetName);
        copy.recipientUuid = target == null ? "" : target.uuid().toString();
        copy.issuerName = player.name();
        copy.issuerKey = player.uuid().toString();
        copy.kind = "ENVELOPE";
        copy.sourceState = "PREPARED";
        copy.status = "PENDING";
        copy.createdAt = now();
        var stack = ItemSpec.of(envelopeId, 1)
                .withData("ArchiveKind", "ENVELOPE")
                .withData("ArchiveDocumentId", sheet.id)
                .withData("ArchiveRecipient", targetName)
                .withData("ArchiveCopyId", copy.id)
                .named(Tr.t("Official Envelope: %s", sheet.title));
        if (target != null && !target.inventory().canReceive(List.of(stack))) {
            player.refuse("straja.archive.target_full_env", "straja.remedy.fix_retry");
            return false;
        }
        store.copies.add(copy);
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_ENVELOPE_PACK, player.name(), player.uuid().toString(), targetName, null, AuditResults.PENDING, "prepared_before_source_consume sheetId=" + sheet.id + " copyId=" + copy.id);
        copy.sourceState = "CONSUMING";
        copy.sourceConsumeStartedAt = now();
        ctx.archive().write(store);
        if (!extractAll(player, envelopeId, 1)) {
            copy.status = "FAILED";
            copy.sourceState = "NOT_CONSUMED";
            copy.deliveryError = "source_consume_failed";
            ctx.archive().write(store);
            audit.record(AuditActions.ARCHIVE_ENVELOPE_PACK, player.name(), player.uuid().toString(), targetName, null, AuditResults.FAILED, "source_consume_failed sheetId=" + sheet.id);
            player.refuse("straja.archive.env_consume_fail", "straja.remedy.retry");
            return false;
        }
        copy.sourceState = "CONSUMED";
        copy.sourceConsumedAt = now();
        ctx.archive().write(store);
        if (target != null) {
            if (target.giveVerified(stack)) {
                copy.status = "DELIVERED";
                copy.deliveredAt = now();
            } else {
                copy.deliveryError = "delivery_failed";
            }
        }
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_ENVELOPE_PACK, player.name(), player.uuid().toString(), targetName, null, AuditResults.SUCCESS,
                ("DELIVERED".equals(copy.status) ? "official_envelope" : "official_envelope_pending") + " sheetId=" + sheet.id + " copyId=" + copy.id);
        player.tell("DELIVERED".equals(copy.status)
                ? Tr.t("The official envelope for %s is ready.", targetName)
                : Tr.t("The official envelope is ready; delivery is pending and will be retried."));
        return true;
    }

    /**
     * Issues the signed document item to a named online player. The persisted
     * recipient grant and the DELIVERED record — not item metadata — carry the
     * read authority; a repeat issue for the same sheet/target delivers nothing.
     */
    @Override
    public boolean issueDocument(PlayerGateway player, String id, String targetName) {
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Sheet sheet = id == null ? null : store.sheets.get(id);
        if (sheet == null || !"SIGNED".equals(sheet.status) || sheet.revoked
                || sheet.originId != null
                || !(canArchive(player) || canSign(player))
                || !canReadSheet(player, store, sheet)) {
            player.refuse("straja.archive.act_missing", "straja.remedy.archivist");
            return false;
        }
        PlayerGateway target = targetName == null ? null : ctx.server().findPlayer(targetName);
        if (target == null || target.uuid() == null
                || target.uuid().equals(player.uuid())) {
            player.refuse("straja.archive.target_offline", "straja.remedy.fix_retry");
            return false;
        }
        String targetUuid = target.uuid().toString();
        for (var copy : store.copies) {
            if (copy != null && "DOCUMENT".equals(copy.kind) && "DELIVERED".equals(copy.status)
                    && sheet.id.equals(copy.originalId)
                    && PlayerService.identityMatches(target, copy.recipientUuid, copy.recipientName)) {
                player.refuse("straja.archive.already_issued", "straja.remedy.fix_retry", sheet.id, target.name());
                return false;
            }
        }
        var spec = ItemSpec.of("straja:archive_document", 1)
                .withData("ArchiveDocumentId", sheet.id)
                .named(Tr.t("Document: %s", sheet.title));
        if (!target.inventory().canReceive(List.of(spec))) {
            player.refuse("straja.archive.target_full_doc", "straja.remedy.fix_retry");
            return false;
        }
        if (!target.giveVerified(spec)) {
            player.refuse("straja.archive.doc_undelivered", "straja.remedy.retry");
            return false;
        }
        if (sheet.recipients.stream().noneMatch(r -> r != null
                && PlayerService.identityMatches(target, r.uuid, r.name))) {
            var recipient = new ArchiveStore.Recipient();
            recipient.name = target.name();
            recipient.key = norm(target.name());
            recipient.uuid = targetUuid;
            sheet.recipients.add(recipient);
        }
        var copy = new ArchiveStore.Copy();
        copy.id = "CP-" + (store.nextCopyNumber++);
        copy.originalId = sheet.id;
        copy.folderId = sheet.folderId;
        copy.recipientName = target.name();
        copy.recipientKey = norm(target.name());
        copy.recipientUuid = targetUuid;
        copy.issuerName = player.name();
        copy.issuerKey = player.uuid() == null ? "" : player.uuid().toString();
        copy.kind = "DOCUMENT";
        copy.status = "DELIVERED";
        copy.createdAt = now();
        copy.deliveredAt = now();
        store.copies.add(copy);
        ctx.archive().write(store);
        audit.record(AuditActions.ARCHIVE_DOCUMENT_ISSUE, player.name(), player.uuid().toString(),
                target.name(), targetUuid, AuditResults.SUCCESS,
                "sheetId=" + sheet.id + " copyId=" + copy.id);
        player.tell(Tr.t("Document %s was issued to %s.", sheet.id, target.name()));
        target.tell(Tr.t("You received the official document %s: %s.", sheet.id, sheet.title));
        return true;
    }

    /**
     * Retries pending copy deliveries for a player that came online. Malformed
     * records are discarded and audited; a revoked or missing source sheet can
     * never deliver.
     */
    @Override
    public void deliverPending(PlayerGateway player) {
        ArchiveStore store = ctx.archive().read();
        boolean changed = false;
        var iterator = store.copies.iterator();
        while (iterator.hasNext()) {
            ArchiveStore.Copy copy = iterator.next();
            boolean malformed = copy == null || copy.originalId == null || copy.originalId.isBlank()
                    || (copy.recipientUuid == null || copy.recipientUuid.isEmpty())
                            && (copy.recipientKey == null || copy.recipientKey.isEmpty());
            if (malformed) {
                iterator.remove();
                changed = true;
                audit.record(AuditActions.ARCHIVE_DELIVERY, player.name(), player.uuid().toString(),
                        "", "", AuditResults.SUCCESS, "malformed_copy_discarded");
                continue;
            }
            if (!"PENDING".equals(copy.status)) continue;
            // UUID-pinned recipients match by UUID only; name-only records
            // (offline at creation, or legacy) fall back to the name key.
            boolean recipient = copy.recipientUuid != null && !copy.recipientUuid.isEmpty()
                    ? copy.recipientUuid.equalsIgnoreCase(player.uuid().toString())
                    : norm(player.name()).equals(copy.recipientKey);
            if (!recipient) continue;
            ArchiveStore.Sheet sheet = store.sheets.get(copy.originalId);
            if (sheet == null || sheet.revoked) {
                copy.status = "FAILED";
                copy.deliveryError = sheet == null ? "missing_sheet" : "revoked";
                changed = true;
                audit.record(AuditActions.ARCHIVE_DELIVERY, player.name(), player.uuid().toString(),
                        copy.recipientName, copy.recipientUuid, AuditResults.SUCCESS,
                        "copy_discarded reason=" + copy.deliveryError + " copyId=" + copy.id);
                continue;
            }
            ItemSpec stack = "ENVELOPE".equals(copy.kind)
                    ? ItemSpec.of("straja:official_envelope", 1)
                            .withData("ArchiveKind", "ENVELOPE").withData("ArchiveDocumentId", sheet.id)
                            .withData("ArchiveRecipient", copy.recipientName).withData("ArchiveCopyId", copy.id)
                            .named(Tr.t("Official Envelope: %s", sheet.title))
                    : copyStack(sheet);
            if (player.giveVerified(stack)) {
                copy.status = "DELIVERED";
                copy.deliveredAt = now();
                changed = true;
                player.tell(Tr.t("You received the archived document %s: %s.", sheet.id, sheet.title));
            } else {
                copy.deliveryError = "delivery_failed";
                changed = true;
                audit.record(AuditActions.ARCHIVE_DELIVERY, player.name(), player.uuid().toString(),
                        copy.recipientName, copy.recipientUuid, AuditResults.FAILED,
                        "delivery_failed copyId=" + copy.id);
            }
        }
        if (changed) ctx.archive().write(store);
    }

    // ---------------------------------------------------------------- catalog

    public boolean catalogAdd(PlayerGateway player, String folderId, String alias) {
        if (!canArchive(player)) {
            player.refuse("straja.archive.catalog_rank", "straja.remedy.archivist");
            return false;
        }
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Folder folder = store.folders.get(folderId);
        if (folder == null || !canReadFolder(player, folder)) {
            player.refuse("straja.archive.dossier_missing", "straja.remedy.retry");
            return false;
        }
        if (folder.catalogIds.size() >= p().archiveMaxCatalogEntriesPerFolder) {
            player.refuse("straja.archive.catalog_limit", "straja.remedy.wait");
            return false;
        }
        var entry = new ArchiveStore.CatalogEntry();
        entry.id = "K-" + (store.nextCatalogNumber++);
        entry.folderId = folder.id;
        entry.alias = alias == null ? "" : alias.substring(0, Math.min(80, alias.length()));
        entry.fingerprint = folder.id + "|" + folder.title + "|" + folder.sheetIds.size();
        entry.addedAt = now();
        store.catalog.put(entry.id, entry);
        folder.catalogIds.add(entry.id);
        ctx.archive().write(store);
        player.tell(Tr.t("Catalog entry %s recorded for %s.", entry.id, folder.id));
        return true;
    }

    public void catalogList(PlayerGateway player, String folderId) {
        ArchiveStore store = ctx.archive().read();
        ArchiveStore.Folder folder = store.folders.get(folderId);
        if (folder == null || !canReadFolder(player, folder)) {
            player.refuse("straja.archive.dossier_missing", "straja.remedy.retry");
            return;
        }
        if (folder.catalogIds.isEmpty()) {
            player.refuse("straja.archive.no_catalog", "straja.remedy.archivist");
            return;
        }
        for (String id : folder.catalogIds) {
            var entry = store.catalog.get(id);
            if (entry != null) player.tell(entry.id + " — " + entry.alias + " | " + entry.fingerprint);
        }
    }
}
