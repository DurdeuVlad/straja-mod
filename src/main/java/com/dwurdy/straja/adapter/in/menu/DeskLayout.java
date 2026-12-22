package com.dwurdy.straja.adapter.in.menu;

import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure page builder: turns ordered content items into a paged desk page —
 * content occupies sequential slots from 0 (the client renders each as one
 * labeled row), chrome slots sit above the content range («Înapoi», page
 * arrows, the guidance/info item). Max {@link #CONTENT_SLOTS} items per page;
 * page-turn and back buttons only appear when applicable.
 */
public final class DeskLayout {
    private DeskLayout() {}

    /** Logical page rows carried on the wire view (bounded by DeskWire.MAX_ROWS). */
    public static final int ROWS = 6;
    // Slot indices are the wire contract between server page and client screen.
    // Content slots 0..CONTENT_SLOTS-1 are sequential; the client lays them out
    // as a vertical labeled list — the old 9-column chest-grid look is gone.
    public static final int CONTENT_SLOTS = 8;
    public static final int BACK_SLOT = 45;
    public static final int PREV_SLOT = 48;
    public static final int INFO_SLOT = 49;
    public static final int NEXT_SLOT = 50;
    // The detail body tile sits above the content range, outside the
    // 0..CONTENT_SLOTS-1 list — it can never collide with a row.
    public static final int DETAIL_SLOT = 51;
    public static final int YES_SLOT = 21;
    public static final int NO_SLOT = 23;
    static final int LORE_WRAP = 35;

    /** Page count for {@code items} content buttons at {@link #CONTENT_SLOTS} per page (≥1). */
    public static int pageCount(int items) {
        return Math.max(1, (items + CONTENT_SLOTS - 1) / CONTENT_SLOTS);
    }

    /**
     * Builds a paged list: slots 0..CONTENT_SLOTS-1 carry content in order;
     * the chrome slots carry «Înapoi» (when a nav trail exists), «Pagina x/y»
     * arrows (when a page exists in that direction) and the header info item
     * (always).
     */
    public static DeskPage grid(String title, DeskIcon header, List<DeskButton> items,
                                int page, boolean hasBack) {
        var content = items == null ? List.<DeskButton>of() : items;
        title = title == null ? "" : title;
        int pages = pageCount(content.size());
        int current = Math.min(Math.max(page, 0), pages - 1);
        var placed = new ArrayList<DeskButton>();
        int start = current * CONTENT_SLOTS;
        for (int i = start; i < Math.min(start + CONTENT_SLOTS, content.size()); i++) {
            DeskButton item = content.get(i);
            placed.add(new DeskButton(i - start, item.icon(), item.actionId()));
        }
        if (hasBack) placed.add(backButton(Tr.t("Go back to the previous page.")));
        if (current > 0) {
            placed.add(new DeskButton(PREV_SLOT,
                    new DeskIcon("minecraft:spectral_arrow",
                            Tr.t("« Page %s/%s", current, pages),
                            List.of(Tr.t("Previous page."))),
                    DeskPageSource.PREV));
        }
        placed.add(new DeskButton(INFO_SLOT, withPage(header, current, pages), DeskPageSource.INFO));
        if (current < pages - 1) {
            placed.add(new DeskButton(NEXT_SLOT,
                    new DeskIcon("minecraft:spectral_arrow",
                            Tr.t("Page %s/%s »", (current + 2), pages),
                            List.of(Tr.t("Next page."))),
                    DeskPageSource.NEXT));
        }
        String pageTitle = pages > 1 ? title + " — " + (current + 1) + "/" + pages : title;
        return new DeskPage(pageTitle, ROWS, placed);
    }

    /**
     * Two-item YES/NO confirm page for a mutating action: the subject item
     * carries the consequence lore; NO and «Back» both return to the page
     * the click came from.
     */
    public static DeskPage confirm(String title, DeskIcon subject, boolean hasBack) {
        var buttons = new ArrayList<DeskButton>();
        buttons.add(new DeskButton(DETAIL_SLOT, subject, DeskPageSource.INFO));
        buttons.add(new DeskButton(YES_SLOT,
                new DeskIcon("minecraft:lime_dye", Tr.t("YES"),
                        List.of(Tr.t("Runs the action."))),
                DeskPageSource.YES));
        buttons.add(new DeskButton(NO_SLOT,
                new DeskIcon("minecraft:red_dye", Tr.t("NO"),
                        List.of(Tr.t("Go back without running it."))),
                DeskPageSource.NO));
        if (hasBack) buttons.add(backButton(Tr.t("Go back to the previous page.")));
        return new DeskPage(title, ROWS, buttons);
    }

    /** Single info-item page (FAQ answers): the text body plus «Înapoi». */
    public static DeskPage info(String title, DeskIcon body, boolean hasBack) {
        var buttons = new ArrayList<DeskButton>();
        buttons.add(new DeskButton(DETAIL_SLOT, body, DeskPageSource.INFO));
        if (hasBack) buttons.add(backButton(Tr.t("Go back to the questions.")));
        return new DeskPage(title, ROWS, buttons);
    }

    private static DeskButton backButton(String lore) {
        return new DeskButton(BACK_SLOT,
                new DeskIcon("minecraft:arrow", Tr.t("« Back"), List.of(lore)),
                DeskPageSource.BACK);
    }

    private static DeskIcon withPage(DeskIcon header, int page, int pages) {
        if (header == null || pages <= 1) return header;
        var lore = new ArrayList<>(header.lore());
        lore.add(Tr.t("Page %s of %s.", (page + 1), pages));
        return new DeskIcon(header.itemId(), header.name(), lore);
    }

    /**
     * Word-wrap for lore lines at {@code width} characters — never loses
     * words; a word longer than the line breaks hard mid-word.
     */
    public static List<String> wrapLore(String text, int width) {
        if (text == null || text.isBlank() || width < 1) return List.of();
        var lines = new ArrayList<String>();
        var line = new StringBuilder();
        for (String word : text.trim().split("\\s+")) {
            while (word.length() > width) {
                if (line.length() > 0) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                lines.add(word.substring(0, width));
                word = word.substring(width);
            }
            if (line.length() > 0 && line.length() + 1 + word.length() > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) lines.add(line.toString());
        return List.copyOf(lines);
    }
}
