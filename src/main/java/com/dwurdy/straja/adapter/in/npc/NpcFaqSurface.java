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
                    "{station}", Tr.t("Straja headquarters"), "{fallbackStation}", Tr.t("the fallback station"),
                    "{receptionist}", Tr.t("the reception desk"), "{secretariat}", Tr.t("the Secretary"),
                    "{armorer}", Tr.t("the Armory"), "{trainer}", Tr.t("the Instructor"),
                    "{commissionerOffice}", Tr.t("the Commissioner's office"), "{prison}", Tr.t("the prison")));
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
            return rank >= Rank.TRAINEE.level() || invited || !"NONE".equals(applicationState)
                    || suspended || resigned || fired;
        }

        boolean activeMember() {
            return rank >= Rank.TRAINEE.level() && !suspended && !resigned && !fired;
        }

        String status() {
            if (commissioner) return Tr.t("Commissioner");
            if (fired) return Tr.t("dismissed");
            if (resigned) return Tr.t("resigned / in cooldown");
            if (suspended) return Tr.t("suspended");
            if (duty) return Tr.t("%s, on duty", rankName);
            if (rank >= Rank.TRAINEE.level()) return Tr.t("%s, off duty", rankName);
            if (invited) return Tr.t("invited to recruitment");
            if ("APPLIED".equals(applicationState)) return Tr.t("applicant");
            return Tr.t("Civilian");
        }
    }

    public record Target(String kind, String topic, String question, NpcPlayerSurface.RoleRoute origin) {}

    static NpcPlayerSurface.ChatAction entry(NpcPlayerSurface.RoleRoute origin) {
        return action(Tr.t("I have a question"), "root_" + roleKey(origin));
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
        addMenu(actions, Tr.t("About Straja"), "about", origin);
        addMenu(actions, Tr.t("Joining and the exam"), "entry", origin);
        addMenu(actions, Tr.t("My rank and rights"), "rank", origin);
        addMenu(actions, Tr.t("Rules, complaints and fines"), "rules", origin);
        addMenu(actions, Tr.t("Where do I find each service?"), "locations", origin);
        if (context.memberRecord()) addMenu(actions, Tr.t("My status"), "status", origin);
        if (context.activeMember()) {
            addMenu(actions, Tr.t("Duty and patrols"), "duty", origin);
            addMenu(actions, Tr.t("Missions, reports and audiences"), "missions", origin);
            addMenu(actions, Tr.t("Coins and equipment"), "economy", origin);
        }
        if (context.commissioner()) addMenu(actions, Tr.t("Questions for the Commissioner"), "admin", origin);
        addMenu(actions, Tr.t("What can I do here?"), "here", origin);
        return new NpcPlayerSurface.RoleSurface(origin, Tr.t("Frequently asked questions"),
                Tr.t("Choose a question. The answers match your status and rank: %s.", context.status()), List.copyOf(actions));
    }

    public static NpcPlayerSurface.RoleSurface menu(NpcPlayerSurface.RoleRoute origin,
                                                    Context context, String topic) {
        if (!topicAvailable(topic, context)) return root(origin, context);
        List<NpcPlayerSurface.ChatAction> actions = new ArrayList<>();
        switch (topic == null ? "" : topic) {
            case "about" -> {
                answer(actions, topic, "what", Tr.t("What is Straja?"), origin);
                answer(actions, topic, "ranks", Tr.t("What ranks are there?"), origin);
                answer(actions, topic, "faction", Tr.t("Can I stay in my faction?"), origin);
            }
            case "entry" -> {
                answer(actions, topic, "join", Tr.t("How do I join Straja?"), origin);
                answer(actions, topic, "application", Tr.t("What happens to my application?"), origin);
                answer(actions, topic, "exam", Tr.t("How does the exam work?"), origin);
                answer(actions, topic, "cooldown", Tr.t("What happens if I fail the exam?"), origin);
                answer(actions, topic, "afterpass", Tr.t("What do I get after passing?"), origin);
            }
            case "rank" -> {
                answer(actions, topic, "current", Tr.t("What are my status and rank?"), origin);
                answer(actions, topic, "powers", Tr.t("What can I do at my rank?"), origin);
                answer(actions, topic, "promotion", Tr.t("How do I get promoted?"), origin);
            }
            case "duty" -> {
                answer(actions, topic, "start", Tr.t("How do I start a shift?"), origin);
                answer(actions, topic, "checkpoint", Tr.t("How do checkpoints work?"), origin);
                answer(actions, topic, "stop", Tr.t("How do I end a shift?"), origin);
                answer(actions, topic, "report", Tr.t("Why do I have to file a report?"), origin);
            }
            case "missions" -> {
                answer(actions, topic, "missions", Tr.t("How do missions work?"), origin);
                answer(actions, topic, "reports", Tr.t("How do I file an activity report?"), origin);
                answer(actions, topic, "audience", Tr.t("How do I ask to see the Commissioner?"), origin);
            }
            case "economy" -> {
                answer(actions, topic, "salary", Tr.t("How is my salary calculated?"), origin);
                answer(actions, topic, "coins", Tr.t("Where do I collect my coins?"), origin);
                answer(actions, topic, "equipment", Tr.t("How do I get and swap equipment?"), origin);
                answer(actions, topic, "armory", Tr.t("Why can't I buy an item?"), origin);
            }
            case "rules" -> {
                answer(actions, topic, "complaint", Tr.t("How do I file a complaint?"), origin);
                answer(actions, topic, "fine", Tr.t("How do I pay or contest a fine?"), origin);
                answer(actions, topic, "discipline", Tr.t("What happens if I break the rules?"), origin);
            }
            case "locations" -> {
                answer(actions, topic, "ground", Tr.t("Where are Reception and the Instructor?"), origin);
                answer(actions, topic, "first", Tr.t("Where are the Secretary and the Commissioner's office?"), origin);
                answer(actions, topic, "second", Tr.t("Where are the rooms and the Armory?"), origin);
                answer(actions, topic, "basement", Tr.t("Where is the prison?"), origin);
            }
            case "status" -> {
                answer(actions, topic, "current", Tr.t("What is my status now?"), origin);
                answer(actions, topic, "blocked", Tr.t("Why can't I start a shift?"), origin);
                answer(actions, topic, "return", Tr.t("How do I return after resigning or a suspension?"), origin);
            }
            case "admin" -> {
                answer(actions, topic, "personnel", Tr.t("What can the Commissioner do?"), origin);
                answer(actions, topic, "emergency", Tr.t("How does the state of emergency work?"), origin);
                answer(actions, topic, "audit", Tr.t("Which operations are audited?"), origin);
            }
            case "here" -> answer(actions, topic, "role", Tr.t("What does this NPC do?"), origin);
            default -> { return root(origin, context); }
        }
        actions.add(action(Tr.t("Back to the questions"), "root_" + roleKey(origin)));
        return new NpcPlayerSurface.RoleSurface(origin, title(topic),
                Tr.t("Choose the question you are interested in."), List.copyOf(actions));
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
                    Tr.t("Straja, Romanian for “the watch”, is the garrison's police and army: it protects the Castle, patrols, answers "
                            + "incidents, keeps the official records and runs the units' military operations.");
            case "about:ranks" ->
                    Tr.t("The path is Civilian → Trainee → Guard → Lieutenant → Captain → Colonel; "
                            + "tradespeople go Day Laborer → Tradesman → Master. Commissioner is an office of "
                            + "authority, not an ordinary rank.");
            case "about:faction" ->
                    Tr.t("Yes. Your native faction stays on record, and while on duty you act temporarily as "
                            + "a member of Straja.");
            case "entry:join" -> entryAnswer(context);
            case "entry:application" -> applicationAnswer(context);
            case "entry:exam" ->
                    Tr.t("The exam asks its questions one after another. The Instructor is also the "
                            + "Recruiter: you answer here, and passing makes you a Trainee.");
            case "entry:cooldown" ->
                    Tr.t("A wrong answer starts the cooldown set by the server. When it ends, you can resume "
                            + "the exam from the current question.");
            case "entry:afterpass" ->
                    Tr.t("Once you pass you become a Trainee, gain access to training and can start the duty "
                            + "route under the server's rules.");
            case "rank:current" -> Tr.t("Your current status is: %s.", context.status());
            case "rank:powers" -> rankAnswer(context);
            case "rank:promotion" ->
                    Tr.t("The Instructor handles promotion after the required modules and service points. "
                            + "Higher steps may need the Commissioner's decision.");
            case "duty:start" ->
                    Tr.t("Duty starts at the Secretary. If your status is active, press the start action; "
                            + "otherwise you will see the exact reason for the refusal.");
            case "duty:checkpoint" ->
                    Tr.t("The patrol follows the checkpoints in order. Activate each point when you reach it; "
                            + "the server validates the route and the time.");
            case "duty:stop" ->
                    Tr.t("Normal duty ends at the Secretary. Ranks allowed free duty can end it anywhere; a "
                            + "normal patrol cannot be stopped from a distance.");
            case "duty:report" ->
                    Tr.t("The activity report keeps a record of work, missions, incidents and notes for the "
                            + "Commissioner.");
            case "missions:missions" ->
                    Tr.t("The Secretary shows the available missions. From there you can join, accept, "
                            + "report, complete or abandon a mission, depending on your status.");
            case "missions:reports" ->
                    Tr.t("The weekly report is filed at the Secretary. The Commissioner can accept it, return "
                            + "it for more detail or call you to an audience.");
            case "missions:audience" ->
                    Tr.t("A member can ask for an audience with the Commissioner through the Secretary. The "
                            + "request stays open until it is resolved or dismissed.");
            case "economy:salary" ->
                    Tr.t("Salary builds up from validated duty time. The amount is configurable; by default "
                            + "it grows with rank.");
            case "economy:coins" ->
                    Tr.t("Check your salary balance and collect your coins at the Secretary once the payment "
                            + "is available.");
            case "economy:equipment" ->
                    context.stationMessage("faq.economy.equipment",
                            Tr.t("Collect the service kit from {secretariat} and change at {armorer}, in station "
                                    + "{station}."));
            case "economy:armory" ->
                    Tr.t("The Armory only shows items your rank and balance allow. Some cost coins, others "
                            + "requisition points.");
            case "rules:complaint" ->
                    Tr.t("Complaints are filed at Reception and handled through the Secretary, under the "
                            + "rights of the assigned members.");
            case "rules:fine" ->
                    Tr.t("A fine can be paid or contested at Reception. Refusing to pay follows the "
                            + "configured disciplinary procedure.");
            case "rules:discipline" ->
                    Tr.t("Violations can lead to a fine, a suspension or other measures. Every relevant "
                            + "change is recorded in the audit log.");
            case "locations:ground" ->
                    context.stationMessage("faq.locations.ground",
                            Tr.t("{receptionist} and {trainer} are separate points of station {station}; ask the "
                                    + "local staff for directions."));
            case "locations:first" ->
                    context.stationMessage("faq.locations.first",
                            Tr.t("{secretariat} and {commissionerOffice} are in station {station}; the exact place is "
                                    + "the one configured for that station."));
            case "locations:second" ->
                    context.stationMessage("faq.locations.second",
                            Tr.t("The guards' rooms and {armorer} are in station {station}; ask the local staff for "
                                    + "the way."));
            case "locations:basement" ->
                    context.stationMessage("faq.locations.basement",
                            Tr.t("{prison} is in station {station}; access and custody operations depend on status "
                                    + "and authorization."));
            case "status:current" -> Tr.t("Your status is: %s.", context.status());
            case "status:blocked" -> blockedAnswer(context);
            case "status:return" ->
                    Tr.t("Returning after a resignation, suspension or dismissal is not automatic. Follow the "
                            + "instructions shown at the Secretary or talk to the Commissioner.");
            case "admin:personnel" ->
                    Tr.t("The Commissioner can manage personnel, authorize members, approve rank changes and "
                            + "apply disciplinary measures.");
            case "admin:emergency" ->
                    Tr.t("The Commissioner activates the state of emergency, which temporarily changes patrol "
                            + "operations and rewards.");
            case "admin:audit" ->
                    Tr.t("Recruitment, promotions, sanctions, payments, missions and important admin changes "
                            + "are audited.");
            case "here:role" -> roleAnswer(origin, context);
            default -> Tr.t("This question has no answer configured yet.");
        };
    }

    private static String entryAnswer(Context context) {
        if (context.activeMember()) return Tr.t("You are already an active member: %s. To progress, go to the Instructor.", context.rankName);
        if (context.candidate()) return Tr.t("Your application or invitation is active. Go to the Instructor for the admission exam.");
        if (context.suspended || context.resigned || context.fired) {
            return Tr.t("Your current status does not allow a new application. Check the \"My status\" topic "
                    + "and talk to the Commissioner.");
        }
        return Tr.t("As a Civilian, you apply at Reception. Once registered, go to the Instructor, who "
                + "is also the Recruiter.");
    }

    private static String applicationAnswer(Context context) {
        if ("APPLIED".equals(context.applicationState)) {
            return Tr.t("Your application is registered. The next step is the exam at the Instructor.");
        }
        if (context.invited) return Tr.t("You have an active invitation and can go straight to the Instructor for the exam.");
        if (context.activeMember()) return Tr.t("You are past the application stage: you are already %s.", context.rankName);
        return Tr.t("There is no active application. File one at Reception to start recruitment.");
    }

    private static String rankAnswer(Context context) {
        if (context.commissioner) return Tr.t("As Commissioner you have administrative authority and can manage the server's "
                + "personnel and policies.");
        return switch (Rank.of(context.rank)) {
            case CIVIL -> Tr.t("As a Civilian you can read the rules and apply, but you cannot start a shift.");
            case TRAINEE -> Tr.t("As a Trainee you follow training and can start a shift if you meet the configured "
                    + "conditions.");
            case GUARD -> Tr.t("As a Guard you can run patrols and field operations within your abilities.");
            case LIEUTENANT -> Tr.t("As a Lieutenant you lead operations and supervise subordinates under the server's rules.");
            case CAPTAIN -> Tr.t("As a Captain you hold senior duties in operational administration and review.");
            case COLONEL -> Tr.t("As a Colonel you are the top of the field hierarchy, just under the Commissioner.");
        };
    }

    private static String blockedAnswer(Context context) {
        if (context.fired) return Tr.t("You cannot start a shift because you were dismissed from Straja.");
        if (context.resigned) return Tr.t("You cannot start a shift during the cooldown after a resignation.");
        if (context.suspended) return Tr.t("You cannot start a shift while suspended.");
        if (!context.memberRecord()) return Tr.t("You are not a member yet. Apply at Reception.");
        return Tr.t("A missing checkpoint, an overdue report or another configured condition can block "
                + "your shift.");
    }

    private static String roleAnswer(NpcPlayerSurface.RoleRoute origin, Context context) {
        String role = switch (origin == null ? NpcPlayerSurface.RoleRoute.UNKNOWN : origin) {
            case RECEPTIONIST -> Tr.t("Reception registers requests and points you to the rules");
            case TRAINER, RECRUITER -> Tr.t("The Instructor handles recruitment and training; and is also the Recruiter");
            case SECRETARY -> Tr.t("The Secretary handles duty, missions, reports, audiences and copying books held in "
                    + "the main hand");
            case ARMORER -> Tr.t("The Armory manages equipment and authorized reserves");
            case JAILER -> Tr.t("Custody manages the prison and authorized releases");
            case ARCHIVIST -> Tr.t("The Archive manages the official folders and documents");
            case INSPECTOR -> Tr.t("The Inspector checks the serial marks of documents and artifacts");
            case COMMANDER -> Tr.t("Command runs the military unit: sign-ups, planned operations and muster");
            case UNKNOWN -> Tr.t("This point has no role configured yet");
        };
        return Tr.t("%s. Your displayed status is %s.", role, context.status());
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
            case "about" -> Tr.t("FAQ: About Straja");
            case "entry" -> Tr.t("FAQ: Joining and the exam");
            case "rank" -> Tr.t("FAQ: Rank and rights");
            case "duty" -> Tr.t("FAQ: Duty and patrols");
            case "missions" -> Tr.t("FAQ: Missions and reports");
            case "economy" -> Tr.t("FAQ: Coins and equipment");
            case "rules" -> Tr.t("FAQ: Rules and discipline");
            case "locations" -> Tr.t("FAQ: Locations");
            case "status" -> Tr.t("FAQ: Personal status");
            case "admin" -> Tr.t("FAQ: Commissioner");
            case "here" -> Tr.t("FAQ: This NPC");
            default -> Tr.t("Frequently asked questions");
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
