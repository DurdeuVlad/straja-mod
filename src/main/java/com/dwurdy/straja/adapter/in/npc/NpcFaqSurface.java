package com.dwurdy.straja.adapter.in.npc;

import com.dwurdy.straja.domain.model.GuardState;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Context-aware FAQ tree shared by the four player-facing Straja NPCs.
 *
 * The tree is deliberately read-only: it explains the current path and never
 * grants authority. Mutating actions remain on the normal role surfaces.
 */
public final class NpcFaqSurface {
    private NpcFaqSurface() {}

    public record Context(boolean commissioner, int rank, String rankName, String applicationState,
                          boolean invited, boolean duty, boolean suspended, boolean resigned,
                          boolean fired, Map<String, String> stationMessages) {
        static Context from(GuardState state, boolean commissioner, String rankName) {
            return from(state, commissioner, rankName, Map.of(
                    "{station}", Tr.t("sediul Străjii"), "{fallbackStation}", Tr.t("stația de rezervă"),
                    "{receptionist}", Tr.t("Recepția"), "{secretariat}", Tr.t("Secretariatul"),
                    "{armorer}", Tr.t("Armuriera"), "{trainer}", Tr.t("Instructorul"),
                    "{commissionerOffice}", Tr.t("biroul Comisarului"), "{prison}", Tr.t("închisoarea")));
        }

        static Context from(GuardState state, boolean commissioner, String rankName,
                            Map<String, String> stationMessages) {
            GuardState safe = state == null ? new GuardState() : state;
            return new Context(commissioner, safe.rank,
                    rankName == null || rankName.isBlank() ? Rank.of(safe.rank).displayName() : rankName,
                    safe.applicationState == null ? "NONE" : safe.applicationState,
                    safe.invited, safe.duty, safe.suspended, safe.resigned, safe.fired,
                    stationMessages == null ? Map.of() : Map.copyOf(stationMessages));
        }

        String stationMessage(String key, String fallback) {
            String template = stationMessages.getOrDefault(key, fallback);
            if (template == null) return "";
            String rendered = template;
            for (Map.Entry<String, String> entry : stationMessages.entrySet()) {
                if (entry.getKey().startsWith("{")) rendered = rendered.replace(entry.getKey(), entry.getValue());
            }
            return rendered;
        }

        boolean candidate() {
            return !fired && !suspended && !resigned
                    && (invited || "APPLIED".equals(applicationState));
        }

        boolean memberRecord() {
            return rank >= Rank.STAGIAR.level() || invited || !"NONE".equals(applicationState)
                    || suspended || resigned || fired;
        }

        boolean activeMember() {
            return rank >= Rank.STAGIAR.level() && !suspended && !resigned && !fired;
        }

        String status() {
            if (commissioner) return Tr.t("Comisar");
            if (fired) return Tr.t("concediat");
            if (resigned) return Tr.t("demisionat / în cooldown");
            if (suspended) return Tr.t("suspendat");
            if (duty) return Tr.t("%s, în serviciu", rankName);
            if (rank >= Rank.STAGIAR.level()) return Tr.t("%s, în afara serviciului", rankName);
            if (invited) return Tr.t("invitat la recrutare");
            if ("APPLIED".equals(applicationState)) return Tr.t("candidat cu cerere depusă");
            return Tr.t("Civil");
        }
    }

    public record Target(String kind, String topic, String question, NpcPlayerSurface.RoleRoute origin) {}

    static NpcPlayerSurface.ChatAction entry(NpcPlayerSurface.RoleRoute origin) {
        return action(Tr.t("Am o întrebare"), "root_" + roleKey(origin));
    }

    public static Optional<Target> parseTarget(String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        String[] parts = id.split("_");
        if (parts.length < 2) return Optional.empty();
        NpcPlayerSurface.RoleRoute origin;
        String kind = parts[0];
        String topic = "";
        String question = "";
        String originKey;
        if ("root".equals(kind) && parts.length == 2) {
            originKey = parts[1];
        } else if ("menu".equals(kind) && parts.length == 3) {
            topic = parts[1];
            originKey = parts[2];
        } else if ("answer".equals(kind) && parts.length == 4) {
            topic = parts[1];
            question = parts[2];
            originKey = parts[3];
        } else {
            return Optional.empty();
        }
        origin = roleForKey(originKey);
        if (origin == NpcPlayerSurface.RoleRoute.UNKNOWN) return Optional.empty();
        return Optional.of(new Target(kind, topic, question, origin));
    }

    public static NpcPlayerSurface.RoleSurface root(NpcPlayerSurface.RoleRoute origin, Context context) {
        List<NpcPlayerSurface.ChatAction> actions = new ArrayList<>();
        addMenu(actions, Tr.t("Despre Strajă"), "about", origin);
        addMenu(actions, Tr.t("Înscriere și examen"), "entry", origin);
        addMenu(actions, Tr.t("Gradul și drepturile mele"), "rank", origin);
        addMenu(actions, Tr.t("Reguli, plângeri și amenzi"), "rules", origin);
        addMenu(actions, Tr.t("Unde găsesc fiecare serviciu?"), "locations", origin);
        if (context.memberRecord()) addMenu(actions, Tr.t("Statutul meu"), "status", origin);
        if (context.activeMember()) {
            addMenu(actions, Tr.t("Serviciu și patrule"), "duty", origin);
            addMenu(actions, Tr.t("Misiuni, rapoarte și audiențe"), "missions", origin);
            addMenu(actions, Tr.t("Monede și echipament"), "economy", origin);
        }
        if (context.commissioner()) addMenu(actions, Tr.t("Întrebări pentru Comisar"), "admin", origin);
        addMenu(actions, Tr.t("Ce pot face aici?"), "here", origin);
        return new NpcPlayerSurface.RoleSurface(origin, Tr.t("Întrebări frecvente"),
                Tr.t("Alege o întrebare. Răspunsurile respectă statutul și gradul tău: %s.", context.status()), List.copyOf(actions));
    }

    public static NpcPlayerSurface.RoleSurface menu(NpcPlayerSurface.RoleRoute origin,
                                                    Context context, String topic) {
        if (!topicAvailable(topic, context)) return root(origin, context);
        List<NpcPlayerSurface.ChatAction> actions = new ArrayList<>();
        switch (topic == null ? "" : topic) {
            case "about" -> {
                answer(actions, topic, "what", Tr.t("Ce este Straja?"), origin);
                answer(actions, topic, "ranks", Tr.t("Ce grade există?"), origin);
                answer(actions, topic, "faction", Tr.t("Pot rămâne în facțiunea mea?"), origin);
            }
            case "entry" -> {
                answer(actions, topic, "join", Tr.t("Cum intru în Strajă?"), origin);
                answer(actions, topic, "application", Tr.t("Ce se întâmplă cu cererea mea?"), origin);
                answer(actions, topic, "exam", Tr.t("Cum funcționează examenul?"), origin);
                answer(actions, topic, "cooldown", Tr.t("Ce se întâmplă dacă pic examenul?"), origin);
                answer(actions, topic, "afterpass", Tr.t("Ce primesc după promovare?"), origin);
            }
            case "rank" -> {
                answer(actions, topic, "current", Tr.t("Care este statutul și gradul meu?"), origin);
                answer(actions, topic, "powers", Tr.t("Ce pot face la gradul meu?"), origin);
                answer(actions, topic, "promotion", Tr.t("Cum promovez?"), origin);
            }
            case "duty" -> {
                answer(actions, topic, "start", Tr.t("Cum încep serviciul?"), origin);
                answer(actions, topic, "checkpoint", Tr.t("Cum funcționează checkpoint-urile?"), origin);
                answer(actions, topic, "stop", Tr.t("Cum închei serviciul?"), origin);
                answer(actions, topic, "report", Tr.t("De ce trebuie să depun raport?"), origin);
            }
            case "missions" -> {
                answer(actions, topic, "missions", Tr.t("Cum funcționează misiunile?"), origin);
                answer(actions, topic, "reports", Tr.t("Cum depun raportul de activitate?"), origin);
                answer(actions, topic, "audience", Tr.t("Cum cer audiență la Comisar?"), origin);
            }
            case "economy" -> {
                answer(actions, topic, "salary", Tr.t("Cum se calculează salariul?"), origin);
                answer(actions, topic, "coins", Tr.t("Unde primesc monedele?"), origin);
                answer(actions, topic, "equipment", Tr.t("Cum primesc și schimb echipamentul?"), origin);
                answer(actions, topic, "armory", Tr.t("De ce nu pot cumpăra un obiect?"), origin);
            }
            case "rules" -> {
                answer(actions, topic, "complaint", Tr.t("Cum depun o plângere?"), origin);
                answer(actions, topic, "fine", Tr.t("Cum plătesc sau contest o amendă?"), origin);
                answer(actions, topic, "discipline", Tr.t("Ce se întâmplă dacă încalc regulile?"), origin);
            }
            case "locations" -> {
                answer(actions, topic, "ground", Tr.t("Unde sunt Recepția și Instructorul?"), origin);
                answer(actions, topic, "first", Tr.t("Unde este Secretariatul și biroul Comisarului?"), origin);
                answer(actions, topic, "second", Tr.t("Unde sunt camerele și Armuriera?"), origin);
                answer(actions, topic, "basement", Tr.t("Unde este închisoarea?"), origin);
            }
            case "status" -> {
                answer(actions, topic, "current", Tr.t("Ce statut am acum?"), origin);
                answer(actions, topic, "blocked", Tr.t("De ce nu pot începe serviciul?"), origin);
                answer(actions, topic, "return", Tr.t("Cum revin după demisie sau suspendare?"), origin);
            }
            case "admin" -> {
                answer(actions, topic, "personnel", Tr.t("Ce poate face Comisarul?"), origin);
                answer(actions, topic, "emergency", Tr.t("Cum funcționează starea de urgență?"), origin);
                answer(actions, topic, "audit", Tr.t("Ce operațiuni sunt auditate?"), origin);
            }
            case "here" -> answer(actions, topic, "role", Tr.t("Ce face acest NPC?"), origin);
            default -> { return root(origin, context); }
        }
        actions.add(action(Tr.t("Înapoi la întrebări"), "root_" + roleKey(origin)));
        return new NpcPlayerSurface.RoleSurface(origin, title(topic),
                Tr.t("Alege întrebarea care te interesează."), List.copyOf(actions));
    }

    static boolean topicAvailable(String topic, Context context) {
        if (context == null) return false;
        return switch (topic == null ? "" : topic) {
            case "about", "entry", "rank", "rules", "locations", "here" -> true;
            case "status" -> context.memberRecord();
            case "duty", "missions", "economy" -> context.activeMember();
            case "admin" -> context.commissioner();
            default -> false;
        };
    }

    /** Checks the complete FAQ target, including the question allowlist. */
    public static boolean targetAvailable(Target target, Context context) {
        if (target == null || context == null || target.origin() == NpcPlayerSurface.RoleRoute.UNKNOWN) {
            return false;
        }
        if ("root".equals(target.kind())) return true;
        if (!topicAvailable(target.topic(), context)) return false;
        if ("menu".equals(target.kind())) return true;
        if (!"answer".equals(target.kind())) return false;
        String expected = "faq:answer_" + target.topic() + "_" + target.question()
                + "_" + roleKey(target.origin());
        return menu(target.origin(), context, target.topic()).actions().stream()
                .anyMatch(action -> expected.equals(action.actionId()));
    }

    public static String answer(NpcPlayerSurface.RoleRoute origin, String topic, String question,
                                Context context) {
        String key = (topic == null ? "" : topic) + ":" + (question == null ? "" : question);
        return switch (key) {
            case "about:what" ->
                    Tr.t("Straja este poliția și armata garnizoanei: protejează Castelul, face patrule, "
                            + "răspunde la incidente, ține evidența oficială și conduce operațiile militare "
                            + "ale unităților.");
            case "about:ranks" ->
                    Tr.t("Parcursul este Civil → Stagiar → Străjer → Locotenent → Căpitan → Colonel; "
                            + "meseriașii urmează Zilier → Meseriaș → Maistru. Comisarul este o funcție de "
                            + "autoritate, nu o treaptă obișnuită.");
            case "about:faction" ->
                    Tr.t("Da. Facțiunea nativă rămâne înregistrată, iar în timpul serviciului acționezi "
                            + "temporar ca membru al Străjii.");
            case "entry:join" -> entryAnswer(context);
            case "entry:application" -> applicationAnswer(context);
            case "entry:exam" ->
                    Tr.t("Examenul are întrebări succesive. Instructorul este și Recrutorul: aici depui "
                            + "răspunsurile, iar promovarea te autorizează ca Stagiar.");
            case "entry:cooldown" ->
                    Tr.t("Un răspuns greșit activează cooldown-ul configurat de server. După expirare poți "
                            + "relua examenul de la întrebarea curentă.");
            case "entry:afterpass" ->
                    Tr.t("După promovare devii Stagiar, primești acces la instruire și poți începe traseul "
                            + "de serviciu conform regulilor serverului.");
            case "rank:current" -> Tr.t("Statutul tău curent este: %s.", context.status());
            case "rank:powers" -> rankAnswer(context);
            case "rank:promotion" ->
                    Tr.t("Promovarea se face la Instructor după modulele cerute și punctele de serviciu. "
                            + "Treptele superioare pot necesita decizia Comisarului.");
            case "duty:start" ->
                    Tr.t("Serviciul începe la Secretariat. Dacă ai statut activ, apasă acțiunea de "
                            + "pornire; altfel vei vedea motivul exact al refuzului.");
            case "duty:checkpoint" ->
                    Tr.t("Patrula urmează checkpoint-urile în ordine. Activează fiecare punct când ajungi "
                            + "la el; traseul și timpul sunt validate de server.");
            case "duty:stop" ->
                    Tr.t("Serviciul normal se încheie la Secretariat. Gradele eligibile pentru tură liberă "
                            + "pot încheia serviciul de oriunde; patrula normală nu se oprește de la "
                            + "distanță.");
            case "duty:report" ->
                    Tr.t("Raportul de activitate păstrează evidența muncii, misiunilor, incidentelor și "
                            + "notelor pentru Comisar.");
            case "missions:missions" ->
                    Tr.t("Secretariatul afișează misiunile disponibile. De acolo poți intra, accepta, "
                            + "raporta, finaliza sau abandona o misiune, după statut.");
            case "missions:reports" ->
                    Tr.t("Raportul săptămânal se depune la Secretariat. Comisarul îl poate accepta, "
                            + "returna pentru completări sau te poate chema la audiență.");
            case "missions:audience" ->
                    Tr.t("Un membru poate cere o audiență la Comisar prin Secretariat. Cererea rămâne "
                            + "deschisă până când este rezolvată sau respinsă.");
            case "economy:salary" ->
                    Tr.t("Salariul se acumulează din timpul de serviciu validat. Valoarea este "
                            + "configurabilă; implicit crește odată cu gradul.");
            case "economy:coins" ->
                    Tr.t("Monedele și soldul salarial se verifică și se ridică la Secretariat, după ce "
                            + "plata devine disponibilă.");
            case "economy:equipment" ->
                    context.stationMessage("faq.economy.equipment",
                            Tr.t("Kitul de serviciu se ridică prin {secretariat}, iar schimbul se face la "
                                    + "{armorer}, în stația {station}."));
            case "economy:armory" ->
                    Tr.t("Armuriera afișează doar articolele permise gradului și soldului tău. Unele "
                            + "folosesc monede, altele puncte de rechiziție.");
            case "rules:complaint" ->
                    Tr.t("Plângerile se depun la Recepție și sunt prelucrate prin Secretariat, conform "
                            + "drepturilor membrilor desemnați.");
            case "rules:fine" ->
                    Tr.t("O amendă poate fi plătită sau contestată la Recepție. Refuzul plății urmează "
                            + "procedura disciplinară configurată.");
            case "rules:discipline" ->
                    Tr.t("Încălcările pot produce amendă, suspendare sau alte măsuri. Fiecare modificare "
                            + "relevantă este înregistrată în audit.");
            case "locations:ground" ->
                    context.stationMessage("faq.locations.ground",
                            Tr.t("{receptionist} și {trainer} sunt puncte distincte ale stației {station}; "
                                    + "cere direcția curentă personalului local."));
            case "locations:first" ->
                    context.stationMessage("faq.locations.first",
                            Tr.t("{secretariat} și {commissionerOffice} sunt în stația {station}; locația "
                                    + "exactă este cea configurată pentru această stație."));
            case "locations:second" ->
                    context.stationMessage("faq.locations.second",
                            Tr.t("Camerele străjerilor și {armorer} sunt în stația {station}; întreabă "
                                    + "personalul local pentru traseul curent."));
            case "locations:basement" ->
                    context.stationMessage("faq.locations.basement",
                            Tr.t("{prison} este în stația {station}; accesul și operațiunile de custodie "
                                    + "depind de statut și autorizație."));
            case "status:current" -> Tr.t("Statutul tău este: %s.", context.status());
            case "status:blocked" -> blockedAnswer(context);
            case "status:return" ->
                    Tr.t("Revenirea după demisie, suspendare sau concediere nu este automată. Urmează "
                            + "instrucțiunile afișate la Secretariat sau vorbește cu Comisarul.");
            case "admin:personnel" ->
                    Tr.t("Comisarul poate administra personalul, autoriza membri, aproba schimbări de grad "
                            + "și aplica măsuri disciplinare.");
            case "admin:emergency" ->
                    Tr.t("Starea de urgență este activată de Comisar și modifică temporar operațiunile de "
                            + "patrulare și recompensele.");
            case "admin:audit" ->
                    Tr.t("Recrutarea, promovările, sancțiunile, plățile, misiunile și schimbările "
                            + "administrative importante sunt auditate.");
            case "here:role" -> roleAnswer(origin, context);
            default -> Tr.t("Întrebarea nu are încă un răspuns configurat.");
        };
    }

    private static String entryAnswer(Context context) {
        if (context.activeMember()) return Tr.t("Ești deja membru activ: %s. Pentru progres mergi la "
                + "Instructor.", context.rankName);
        if (context.candidate()) return Tr.t("Cererea sau invitația ta este activă. Mergi la Instructor "
                + "pentru examenul de admitere.");
        if (context.suspended || context.resigned || context.fired) {
            return Tr.t("Statutul tău actual nu permite o nouă cerere. Verifică ramura «Statutul meu» și "
                    + "discută cu Comisarul.");
        }
        return Tr.t("Ca Civil, depui cererea la Recepție. După înregistrare mergi la Instructor, care este "
                + "și Recrutorul.");
    }

    private static String applicationAnswer(Context context) {
        if ("APPLIED".equals(context.applicationState)) {
            return Tr.t("Cererea este înregistrată. Următorul pas este examenul la Instructor.");
        }
        if (context.invited) return Tr.t("Ai o invitație activă și poți merge direct la Instructor pentru "
                + "examen.");
        if (context.activeMember()) return Tr.t("Cererea a fost depășită: ești deja %s.", context.rankName);
        return Tr.t("Nu există o cerere activă. Depune-o la Recepție pentru a începe recrutarea.");
    }

    private static String rankAnswer(Context context) {
        if (context.commissioner) return Tr.t("Ca Comisar ai autoritate administrativă și poți gestiona "
                + "personalul și politicile serverului.");
        return switch (Rank.of(context.rank)) {
            case CIVIL -> Tr.t("Ca Civil poți citi regulile și depune cererea, dar nu poți începe serviciul.");
            case STAGIAR -> Tr.t("Ca Stagiar urmezi instruirea și poți începe serviciul dacă îndeplinești "
                    + "condițiile configurate.");
            case GUARD -> Tr.t("Ca Străjer poți face patrule și operațiuni de teren în limitele "
                    + "capacităților tale.");
            case LOCOTENENT -> Tr.t("Ca Locotenent conduci operațiunile și supraveghiezi subalternii, după "
                    + "regulile serverului.");
            case CAPITAN -> Tr.t("Ca Căpitan ai atribuții superioare de administrare operațională și "
                    + "revizuire.");
            case COLONEL -> Tr.t("Ca Colonel ești vârful ierarhiei de teren sub Comisar.");
        };
    }

    private static String blockedAnswer(Context context) {
        if (context.fired) return Tr.t("Nu poți începe serviciul deoarece ești concediat din Strajă.");
        if (context.resigned) return Tr.t("Nu poți începe serviciul în perioada de cooldown după demisie.");
        if (context.suspended) return Tr.t("Nu poți începe serviciul cât timp ești suspendat.");
        if (!context.memberRecord()) return Tr.t("Nu ai încă statut de membru. Depune cererea la Recepție.");
        return Tr.t("Serviciul poate fi blocat de lipsa unui checkpoint, raport restant sau altă condiție "
                + "configurată.");
    }

    private static String roleAnswer(NpcPlayerSurface.RoleRoute origin, Context context) {
        String role = switch (origin == null ? NpcPlayerSurface.RoleRoute.UNKNOWN : origin) {
            case RECEPTIONIST -> Tr.t("Recepția înregistrează cereri și te îndrumă spre regulamente");
            case TRAINER, RECRUITER -> Tr.t("Instructorul face recrutarea și instruirea — el este și "
                    + "Recrutorul");
            case SECRETARY -> Tr.t("Secretariatul gestionează serviciul, misiunile, rapoartele, audiențele "
                    + "și copierea cărților ținute în mâna principală");
            case ARMORER -> Tr.t("Armuriera gestionează echipamentul și rezervele autorizate");
            case JAILER -> Tr.t("Custodia gestionează închisoarea și eliberările autorizate");
            case ARCHIVIST -> Tr.t("Arhiva gestionează dosarele și documentele oficiale");
            case INSPECTOR -> Tr.t("Inspectorul verifică marcile de serie ale documentelor și artefactelor");
            case COMMANDER -> Tr.t("Comandamentul conduce unitatea militară: înscrieri, operații "
                    + "planificate și muster");
            case UNKNOWN -> Tr.t("Acest punct nu are încă un rol configurat");
        };
        return Tr.t("%s. Statutul tău afișat este %s.", role, context.status());
    }

    private static void addMenu(List<NpcPlayerSurface.ChatAction> actions, String label,
                                String topic, NpcPlayerSurface.RoleRoute origin) {
        actions.add(action(label, "menu_" + topic + "_" + roleKey(origin)));
    }

    private static void answer(List<NpcPlayerSurface.ChatAction> actions, String topic,
                               String question, String label, NpcPlayerSurface.RoleRoute origin) {
        actions.add(action(label, "answer_" + topic + "_" + question + "_" + roleKey(origin)));
    }

    private static NpcPlayerSurface.ChatAction action(String label, String target) {
        return new NpcPlayerSurface.ChatAction(label,
                NpcPlayerSurface.parameterizedActionId("faq", target).orElseThrow());
    }

    private static String title(String topic) {
        return switch (topic == null ? "" : topic) {
            case "about" -> Tr.t("FAQ — Despre Strajă");
            case "entry" -> Tr.t("FAQ — Înscriere și examen");
            case "rank" -> Tr.t("FAQ — Grad și drepturi");
            case "duty" -> Tr.t("FAQ — Serviciu și patrule");
            case "missions" -> Tr.t("FAQ — Misiuni și rapoarte");
            case "economy" -> Tr.t("FAQ — Monede și echipament");
            case "rules" -> Tr.t("FAQ — Reguli și disciplină");
            case "locations" -> Tr.t("FAQ — Locații");
            case "status" -> Tr.t("FAQ — Statut personal");
            case "admin" -> Tr.t("FAQ — Comisar");
            case "here" -> Tr.t("FAQ — Acest NPC");
            default -> Tr.t("Întrebări frecvente");
        };
    }

    public static String roleKey(NpcPlayerSurface.RoleRoute origin) {
        return switch (origin == null ? NpcPlayerSurface.RoleRoute.UNKNOWN : origin) {
            case RECEPTIONIST -> "receptionist";
            case TRAINER, RECRUITER -> "trainer";
            case SECRETARY -> "secretary";
            case ARMORER -> "armorer";
            case JAILER -> "jailer";
            case ARCHIVIST -> "archivist";
            case INSPECTOR -> "inspector";
            case COMMANDER -> "commander";
            case UNKNOWN -> "unknown";
        };
    }

    static NpcPlayerSurface.RoleRoute roleForKey(String key) {
        return switch (key == null ? "" : key.toLowerCase(Locale.ROOT)) {
            case "receptionist" -> NpcPlayerSurface.RoleRoute.RECEPTIONIST;
            case "trainer" -> NpcPlayerSurface.RoleRoute.TRAINER;
            case "secretary" -> NpcPlayerSurface.RoleRoute.SECRETARY;
            case "armorer" -> NpcPlayerSurface.RoleRoute.ARMORER;
            case "jailer" -> NpcPlayerSurface.RoleRoute.JAILER;
            case "archivist" -> NpcPlayerSurface.RoleRoute.ARCHIVIST;
            case "inspector" -> NpcPlayerSurface.RoleRoute.INSPECTOR;
            case "commander" -> NpcPlayerSurface.RoleRoute.COMMANDER;
            default -> NpcPlayerSurface.RoleRoute.UNKNOWN;
        };
    }
}
