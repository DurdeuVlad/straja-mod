package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.port.out.Clock;
import com.dwurdy.straja.application.port.out.LetterRepository;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.application.port.out.ServerGateway;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.LetterStore;
import com.dwurdy.straja.domain.model.LetterStore.Letter;
import com.dwurdy.straja.domain.model.Tr;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * The Straja post: puts a written letter, or an item, straight into the
 * recipient's inventory. A letter for a player who is offline or has no free
 * slot waits in a saved queue, so it is never lost.
 */
public final class LetterService {
    private static final int RETRY_TICKS = 200;
    private static final int PAGE_LENGTH = 240;
    private static final int TITLE_LENGTH = 32;
    private static final ItemSpec ONE_FREE_SLOT = ItemSpec.of("minecraft:written_book", 1);

    /** A ready-made letter. The key is what the sender types. */
    public record Template(String key, String legacyKey, String title, String purpose, String body) {}

    private static final List<Template> TEMPLATES = List.of(
            new Template("summons", "comisariat", Tr.n("Citație Straja"), Tr.n("convocare la comisariat"),
                    Tr.n("Prin prezenta ești convocat să te prezinți la Comisariatul Straja cât mai curând "
                            + "posibil.\n\nAdu-ți actele și răspunde la întrebări.")),
            new Template("project", "proiect", Tr.n("Înștiințare Straja"), Tr.n("avem un proiect pentru tine"),
                    Tr.n("Comisariatul Straja are un proiect pentru tine.\n\nPrezintă-te la comisariat pentru "
                            + "detalii și atribuire.")),
            new Template("request", "cerere", Tr.n("Înștiințare Straja"),
                    Tr.n("avem o solicitare pentru tine"),
                    Tr.n("Comisariatul Straja are o solicitare pentru tine.\n\nPrezintă-te la comisariat.")),
            new Template("questioning", "interogatoriu", Tr.n("Citație Straja"),
                    Tr.n("prezintă-te pentru interogatoriu"),
                    Tr.n("Ești somat să te prezinți la Comisariatul Straja pentru interogatoriu.\n\n"
                            + "Neprezentarea se notează și poate atrage măsuri.")),
            new Template("order", "prezentare", Tr.n("Citație Straja"), Tr.n("ordin de prezentare"),
                    Tr.n("Ordinul comisarului: prezintă-te la Comisariatul Straja.\n\nFără întârziere. "
                            + "Acesta este un ordin.")));

    private final LetterRepository repository;
    private final ServerGateway server;
    private final Clock clock;
    private final AuditService audit;
    private int ticks;

    public LetterService(LetterRepository repository, ServerGateway server, Clock clock, AuditService audit) {
        this.repository = repository;
        this.server = server;
        this.clock = clock;
        this.audit = audit;
    }

    public static List<String> templateKeys() {
        return TEMPLATES.stream().map(Template::key).toList();
    }

    // ------------------------------------------------------------ sending

    /** Sends a ready-made letter to a player who may be offline. */
    public boolean sendTemplate(PlayerGateway sender, String recipient, String key) {
        Template template = TEMPLATES.stream()
                .filter(t -> t.key().equalsIgnoreCase(key) || t.legacyKey().equalsIgnoreCase(key))
                .findFirst().orElse(null);
        if (template == null) {
            sender.refuse("straja.letter.template_unknown", "straja.remedy.fix_retry", key,
                    String.join(", ", templateKeys()));
            return false;
        }
        String title = Tr.t(template.title());
        Letter letter = newLetter(sender, recipient, title);
        letter.pages.add(Tr.t("%s\n\nComisariatul Straja\nCătre: %s\nData: %s", title, recipient, stamp()));
        letter.pages.add(Tr.t(template.body()));
        letter.pages.add(Tr.t("Emis de: %s\nComisariatul Straja\n\nDocument oficial, a se păstra.",
                sender.name()));
        confirm(sender, letter, send(letter));
        return true;
    }

    /** Forwards the held stack. It leaves the sender only once the letter is saved. */
    public boolean sendHeld(PlayerGateway sender, String recipient) {
        var inventory = sender.inventory();
        int slot = sender.selectedSlot();
        var held = sender.mainHand();
        if (inventory == null || held == null || held.isEmpty() || slot < 0) {
            sender.refuse("straja.letter.hand_empty", "straja.remedy.fix_retry");
            return false;
        }
        Letter letter = newLetter(sender, recipient, Tr.t("un colet"));
        letter.itemId = held.id();
        letter.itemCount = held.count();
        letter.itemSnbt = inventory.snbtAt(slot) == null ? "" : inventory.snbtAt(slot);
        if (inventory.extract(slot, held.count()).count() != held.count()) {
            sender.refuse("straja.letter.hand_empty", "straja.remedy.fix_retry");
            return false;
        }
        confirm(sender, letter, send(letter));
        return true;
    }

    /** Sends free text on behalf of a Straja service. True when it was handed over at once. */
    public boolean sendText(PlayerGateway sender, String recipient, String title, String body) {
        Letter letter = newLetter(sender, recipient,
                title == null || title.isBlank() ? Tr.t("Scrisoare Straja") : title);
        letter.pages.addAll(paginate(body == null ? "" : body));
        return send(letter);
    }

    private Letter newLetter(PlayerGateway sender, String recipient, String title) {
        Letter letter = new Letter();
        letter.recipient = recipient;
        letter.sender = sender == null ? "Straja" : sender.name();
        letter.senderUuid = sender == null || sender.uuid() == null ? "" : sender.uuid().toString();
        letter.title = title;
        letter.createdAt = clock.nowMillis();
        return letter;
    }

    /** Saves first, then delivers: a crash in between can only delay a letter. */
    private boolean send(Letter letter) {
        LetterStore store = repository.read();
        letter.id = "L" + store.nextNumber++;
        store.letters.add(letter);
        repository.write(store);
        boolean delivered = deliverTo(server.findPlayer(letter.recipient)) > 0
                && find(letter.id) == null;
        audit.record(AuditActions.LETTER_SEND, letter.sender, letter.senderUuid, letter.recipient, "",
                delivered ? AuditResults.SUCCESS : AuditResults.PENDING,
                "letterId=" + letter.id + (letter.itemId.isEmpty() ? "" : " item=" + letter.itemId));
        return delivered;
    }

    private static void confirm(PlayerGateway sender, Letter letter, boolean delivered) {
        sender.tellKey(delivered ? "straja.letter.delivered" : "straja.letter.queued",
                letter.title, letter.recipient);
    }

    // ----------------------------------------------------------- delivery

    public void tick() {
        if (++ticks % RETRY_TICKS != 0 || repository.read().letters.isEmpty()) return;
        for (PlayerGateway player : server.onlinePlayers()) deliverTo(player);
    }

    /** Hands over every letter the player has room for; returns how many. */
    public int deliverTo(PlayerGateway player) {
        if (player == null || !player.isOnline()) return 0;
        LetterStore store = repository.read();
        int delivered = 0;
        for (Letter letter : List.copyOf(store.letters)) {
            if (!letter.recipient.equalsIgnoreCase(player.name())) continue;
            var inventory = player.inventory();
            if (inventory == null || !inventory.canReceive(List.of(ONE_FREE_SLOT))) break;
            store.letters.remove(letter);
            repository.write(store);
            if (letter.itemId.isEmpty()) {
                player.giveWrittenBook(bookTitle(letter.title), letter.sender, letter.pages);
            } else {
                player.giveStack(letter.itemId, letter.itemCount, letter.itemSnbt);
            }
            player.tellKey("straja.letter.received", letter.title, letter.sender);
            delivered++;
        }
        return delivered;
    }

    // -------------------------------------------------------------- admin

    public void showTemplates(PlayerGateway viewer) {
        viewer.tellKey("straja.letter.templates");
        for (Template template : TEMPLATES) {
            viewer.tell("§e" + template.key() + " §7— " + Tr.t(template.purpose()));
        }
    }

    public void showQueue(PlayerGateway viewer) {
        List<Letter> waiting = repository.read().letters;
        if (waiting.isEmpty()) {
            viewer.tellKey("straja.letter.queue_empty");
            return;
        }
        viewer.tellKey("straja.letter.queue", waiting.size());
        for (Letter letter : waiting) {
            viewer.tell(Tr.t("§e%s §f%s §7către §f%s §7de la %s", letter.id, letter.title,
                    letter.recipient, letter.sender));
        }
    }

    /**
     * Cancels waiting letters by id, by recipient, or all of them. A forwarded
     * item goes back to its sender through the same queue.
     */
    public int cancel(PlayerGateway actor, String which) {
        LetterStore store = repository.read();
        boolean all = "all".equalsIgnoreCase(which) || "toate".equalsIgnoreCase(which);
        List<Letter> cancelled = store.letters.stream()
                .filter(letter -> all || letter.id.equalsIgnoreCase(which)
                        || letter.recipient.equalsIgnoreCase(which))
                .toList();
        if (cancelled.isEmpty()) {
            actor.refuse("straja.letter.none_match", "straja.remedy.fix_retry", which);
            return 0;
        }
        store.letters.removeAll(cancelled);
        for (Letter letter : cancelled) {
            boolean returnable = !letter.itemId.isEmpty() && !letter.senderUuid.isEmpty()
                    && !letter.sender.equalsIgnoreCase(letter.recipient);
            if (returnable) {
                letter.recipient = letter.sender;
                store.letters.add(letter);
            }
            audit.record(AuditActions.LETTER_CANCEL, actor.name(),
                    actor.uuid() == null ? "" : actor.uuid().toString(), letter.recipient, "",
                    AuditResults.SUCCESS, "letterId=" + letter.id + (returnable ? " item returned" : ""));
        }
        repository.write(store);
        for (Letter letter : cancelled) deliverTo(server.findPlayer(letter.recipient));
        actor.tellKey("straja.letter.cancelled", cancelled.size());
        return cancelled.size();
    }

    private Letter find(String id) {
        return repository.read().letters.stream()
                .filter(letter -> letter.id.equals(id)).findFirst().orElse(null);
    }

    // --------------------------------------------------------------- text

    private String stamp() {
        return DateTimeFormatter.ISO_LOCAL_DATE.format(
                Instant.ofEpochMilli(clock.nowMillis()).atOffset(ZoneOffset.UTC));
    }

    /** Written books refuse titles longer than 32 characters. */
    private static String bookTitle(String title) {
        return title.length() <= TITLE_LENGTH ? title : title.substring(0, TITLE_LENGTH - 1) + "…";
    }

    /** Splits text into book pages at a space or line break where possible. */
    static List<String> paginate(String body) {
        List<String> pages = new ArrayList<>();
        String rest = body.strip();
        while (rest.length() > PAGE_LENGTH) {
            int cut = Math.max(rest.lastIndexOf(' ', PAGE_LENGTH), rest.lastIndexOf('\n', PAGE_LENGTH));
            if (cut <= 0) cut = PAGE_LENGTH;
            pages.add(rest.substring(0, cut).strip());
            rest = rest.substring(cut).strip();
        }
        pages.add(rest);
        return pages;
    }
}
