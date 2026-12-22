package com.dwurdy.straja;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwurdy.straja.application.service.AuditService;
import com.dwurdy.straja.application.service.EquipmentService;
import com.dwurdy.straja.application.service.GuardService;
import com.dwurdy.straja.application.service.PlayerService;
import com.dwurdy.straja.support.Fakes;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Issue #204 convention: every player-facing refusal carries a reason key and a
 * concrete {@code straja.remedy.*} next step, every referenced key exists in
 * every shipped lang file (en_us canonical), placeholder counts
 * match the call args, and no bare denial text reaches a player outside the
 * {@code refuse}/{@code refusal} helper.
 */
class RefusalConventionTest {
    private static final Path SRC = Path.of("src/main/java/com/dwurdy/straja");
    private static final Path LANG = Path.of("src/main/resources/assets/straja/lang");

    private static final Pattern CALL = Pattern.compile(
            "\\b(tell|tellKey|sendFailure|sendSystemMessage|sendSuccess|"
            + "displayClientMessage|sendToolPrompt|sendToolMenu|notify|"
            + "openButtonGui|toolButton|refuse|refusal)\\s*\\(");
    private static final Pattern STRING_LIT = Pattern.compile("\"(?:[^\"\\\\]|\\\\.)*\"");
    private static final Pattern DENIAL_RE = Pattern.compile(
"(?i)\\b(?:cannot|can't|can only|may only|only (?:the|a|an|active|officers|guards|works|captures)"
            + "|must|do(?:es)? not|not enough|insufficient|cannot afford|disabled|forbidden"
            + "|not allowed|requires?|unknown|already|limit|used up|unavailable"
            + "|not available|offline|no longer|locked|blocked|invalid|failed|exceeds?|too many"
            + "|too far|too small|too large|expired|not running)\\b");

    /** Post-event notifications and guidance that intentionally stay literal. */
    private static final List<String> NOTIFICATION_WHITELIST = List.of(
            // maintainer tools
            "Granting ranks via the test surface is disabled", "Test commands disabled",
            "Unknown virtual player", "straja.protocol.disabled",
            // item and status descriptions
            "is reusable and never used up", "its look does not change",
            "is no longer tied up", "cannot be killed by Straja mechanics",
            "cannot create authority to arrest", "no longer exists; you have no team now",
            "does not have the function", "the selection is lost",
            "this shift requires", "Fine review", "time limit",
            "\"disabled\"", "disabled; enable it once adjusted", "%s blocks",
            // guidance while something is under way
            "Only another player can cut it", "The revival has started",
            "The handcuffs are loosening", "Working on the lock",
            // outcomes told after the fact, to one side or both
            "you are back in custody", "Exam failed", "expired without a response",
            "#%s failed", "marked as failed", "The mission failed", "#%s expired",
            "The payment failed", "the attempt failed",
            "Offline mail", "is already watched", "is already assigned to camp",
            "Time already worked is paid", "Offline players get theirs", "for offline participants",
            "Rescue and resuscitation are no longer possible", "was released while offline",
            "Leave the banned goods behind",
            "was not issued (player offline)", "will be delivered when they return");

    private record Call(Path file, int line, String method, List<String> args) {
    }

    /** Blank comment text in place (line numbers stay stable). */
    private static String stripComments(String src) {
        StringBuilder sb = new StringBuilder(src);
        boolean inStr = false, inChar = false, line = false, block = false;
        for (int i = 0; i < sb.length(); i++) {
            char c = sb.charAt(i);
            char next = i + 1 < sb.length() ? sb.charAt(i + 1) : 0;
            if (line) {
                if (c == '\n') line = false;
                else sb.setCharAt(i, ' ');
                continue;
            }
            if (block) {
                if (c == '*' && next == '/') { sb.setCharAt(i, ' '); sb.setCharAt(i + 1, ' '); i++; block = false; }
                else if (c != '\n') sb.setCharAt(i, ' ');
                continue;
            }
            if (inStr) {
                if (c == '\\') i++;
                else if (c == '"') inStr = false;
                continue;
            }
            if (inChar) {
                if (c == '\\') i++;
                else if (c == '\'') inChar = false;
                continue;
            }
            if (c == '"') inStr = true;
            else if (c == '\'') inChar = true;
            else if (c == '/' && next == '/') line = true;
            else if (c == '/' && next == '*') { block = true; sb.setCharAt(i, ' '); sb.setCharAt(i + 1, ' '); i++; }
        }
        return sb.toString();
    }

    /** Balanced-paren call extraction; args are raw top-level arg strings. */
    private static List<Call> calls() throws IOException {
        List<Call> out = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SRC)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String src = stripComments(Files.readString(file));
                Matcher m = CALL.matcher(src);
                while (m.find()) {
                    int open = m.end() - 1;
                    int end = callEnd(src, open);
                    if (end < 0) {
                        continue;
                    }
                    int line = src.substring(0, m.start()).split("\n", -1).length;
                    out.add(new Call(file, line, m.group(1),
                            splitArgs(src.substring(open + 1, end))));
                }
            }
        }
        return out;
    }

    private static int callEnd(String s, int open) {
        int depth = 0;
        boolean inStr = false, inChar = false;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inStr) {
                if (c == '\\') i++;
                else if (c == '"') inStr = false;
                continue;
            }
            if (inChar) {
                if (c == '\\') i++;
                else if (c == '\'') inChar = false;
                continue;
            }
            if (c == '"') inStr = true;
            else if (c == '\'') inChar = true;
            else if (c == '(' || c == '[') depth++;
            else if (c == ')' || c == ']') {
                if (--depth == 0) return i;
            }
        }
        return -1;
    }

    private static List<String> splitArgs(String argText) {
        List<String> args = new ArrayList<>();
        int depth = 0, start = 0;
        boolean inStr = false, inChar = false;
        for (int i = 0; i < argText.length(); i++) {
            char c = argText.charAt(i);
            if (inStr) {
                if (c == '\\') i++;
                else if (c == '"') inStr = false;
                continue;
            }
            if (inChar) {
                if (c == '\\') i++;
                else if (c == '\'') inChar = false;
                continue;
            }
            if (c == '"') inStr = true;
            else if (c == '\'') inChar = true;
            else if (c == '(' || c == '[' || c == '{') depth++;
            else if (c == ')' || c == ']' || c == '}') depth--;
            else if (c == ',' && depth == 0) {
                args.add(argText.substring(start, i).trim());
                start = i + 1;
            }
        }
        String last = argText.substring(start).trim();
        if (!last.isEmpty()) args.add(last);
        return args;
    }

    private static String literalOf(String arg) {
        arg = arg.trim();
        return arg.startsWith("\"") && arg.endsWith("\"")
                ? arg.substring(1, arg.length() - 1) : null;
    }

    /** Concatenated literal parts of an expression (ignores code args). */
    private static String literalText(String expr) {
        Matcher m = STRING_LIT.matcher(expr.replaceAll("\"\\s*\\+\\s*\"", ""));
        StringBuilder sb = new StringBuilder();
        while (m.find()) sb.append(m.group());
        return sb.toString();
    }

    private static JsonObject lang(String name) throws IOException {
        try (var in = Files.newInputStream(LANG.resolve(name + ".json"))) {
            return JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static Set<String> keySet(JsonObject o) {
        return o.keySet();
    }

    @Test
    void everyRefusalNamesARemedy() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Call c : calls()) {
            if (!c.method().equals("refuse") && !c.method().equals("refusal")) continue;
            if (c.args().size() < 2) {
                violations.add(c.file().getFileName() + ":" + c.line()
                        + " -> refusal call with <2 args");
                continue;
            }
            String remedy = literalOf(c.args().get(1));
            if (remedy == null) continue; // computed remedy — checked separately
            if (!remedy.startsWith("straja.remedy.")) {
                violations.add(c.file().getFileName() + ":" + c.line()
                        + " -> second refusal arg is not a straja.remedy.* key: " + remedy);
            }
        }
        assertTrue(violations.isEmpty(),
                "refusals without a remedy key:\n" + String.join("\n", violations));
    }

    /** Computed-key refusal paths (e.g. refuseCore) must still pass remedies. */
    @Test
    void computedRemediesAreRemedyKeys() throws IOException {
        Path guard = SRC.resolve("application/service/GuardService.java");
        String src = Files.readString(guard);
        // every string literal returned from coreRemedy must be a remedy key
        Matcher body = Pattern.compile(
                "String coreRemedy\\(.*?\\)(\\s|\\S)*?\\n    \\}").matcher(src);
        assertTrue(body.find(), "coreRemedy lookup not found");
        Matcher lit = STRING_LIT.matcher(body.group());
        List<String> bad = new ArrayList<>();
        while (lit.find()) {
            String v = lit.group();
            if (v.startsWith("\"straja.") && !v.startsWith("\"straja.remedy.")) {
                bad.add(v);
            }
        }
        assertTrue(bad.isEmpty(),
                "coreRemedy returns non-remedy keys: " + bad);
    }

    @Test
    void everyRefusalKeyIsTranslated() throws IOException {
        var sites = calls().stream()
                .filter(c -> c.method().equals("refuse") || c.method().equals("refusal"))
                .toList();
        assertTrue(!sites.isEmpty(), "no refusal call sites found");
        Set<String> keys = new TreeSet<>();
        for (Call c : sites) {
            if (c.args().size() < 2) continue;
            String reason = literalOf(c.args().get(0));
            String remedy = literalOf(c.args().get(1));
            if (reason != null && reason.startsWith("straja.")) keys.add(reason);
            if (remedy != null && remedy.startsWith("straja.")) keys.add(remedy);
        }
        // tellKey paths must resolve too
        for (Call c : calls()) {
            if (!c.method().equals("tellKey") || c.args().isEmpty()) continue;
            String k = literalOf(c.args().get(0));
            if (k != null && k.startsWith("straja.")) keys.add(k);
        }
        Set<String> ro = keySet(lang("ro_ro"));
        Set<String> en = keySet(lang("en_us"));
        List<String> missing = keys.stream()
                .filter(k -> !ro.contains(k) || !en.contains(k))
                .toList();
        assertTrue(missing.isEmpty(),
                "refusal keys missing from a lang file:\n" + String.join("\n", missing));
    }

    /** The en_us value's %s count must equal the args passed to refuse(). */
    @Test
    void refusalArgsMatchPlaceholders() throws IOException {
        JsonObject en = lang("en_us");
        List<String> violations = new ArrayList<>();
        for (Call c : calls()) {
            if (!c.method().equals("refuse") && !c.method().equals("refusal")) continue;
            if (c.args().size() < 2) continue;
            String reason = literalOf(c.args().get(0));
            if (reason == null || !en.has(reason)) continue; // computed or unknown
            long expected = en.get(reason).getAsString().split("%s", -1).length - 1;
            long actual = c.args().size() - 2;
            if (expected != actual) {
                violations.add(c.file().getFileName() + ":" + c.line()
                        + " -> " + reason + " expects " + expected
                        + " args, call passes " + actual);
            }
        }
        assertTrue(violations.isEmpty(),
                "refusal arg/placeholder mismatches:\n" + String.join("\n", violations));
    }

    /** ro_ro and en_us must agree on %s placeholder count for every shared key. */
    @Test
    void langPlaceholderParity() throws IOException {
        JsonObject ro = lang("ro_ro");
        JsonObject en = lang("en_us");
        List<String> violations = new ArrayList<>();
        for (String key : keySet(ro)) {
            if (!en.has(key)) continue; // key-set parity is checked separately
            long roCount = ro.get(key).getAsString().split("%s", -1).length - 1;
            long enCount = en.get(key).getAsString().split("%s", -1).length - 1;
            if (roCount != enCount) {
                violations.add(key + " ro=" + roCount + " en=" + enCount);
            }
        }
        assertTrue(violations.isEmpty(),
                "ro/en placeholder mismatches:\n" + String.join("\n", violations));
    }

    /** Message channels that can carry a player-facing denial. */
    private static final Set<String> MESSAGE_METHODS = Set.of(
            "tell", "tellKey", "sendFailure", "sendSystemMessage", "sendSuccess",
            "displayClientMessage", "sendToolPrompt", "sendToolMenu", "notify",
            "openButtonGui", "toolButton");

    /** No bare denial text may reach players outside refuse()/refusal(). */
    @Test
    void noBareDenialText() throws IOException {
        List<String> violations = new ArrayList<>();
        JsonObject en = lang("en_us");
        for (Call c : calls()) {
            if (!MESSAGE_METHODS.contains(c.method())) continue;
            String text;
            if (c.method().equals("tellKey") && !c.args().isEmpty()) {
                String key = literalOf(c.args().get(0));
                text = key != null && en.has(key) ? en.get(key).getAsString() : null;
            } else {
                String joined = String.join(" ", c.args());
                if (joined.contains("refusal(") || joined.contains(".refuse(")) {
                    continue; // already routed through the convention
                }
                text = literalText(joined);
            }
            if (text == null || !DENIAL_RE.matcher(text).find()) continue;
            boolean whitelisted = NOTIFICATION_WHITELIST.stream()
                    .anyMatch(text::contains);
            if (!whitelisted) {
                violations.add(c.file().getFileName() + ":" + c.line()
                        + " -> denial text bypasses refusal convention: "
                        + text.substring(0, Math.min(80, text.length())));
            }
        }
        assertTrue(violations.isEmpty(),
                "bare denial messages:\n" + String.join("\n", violations));
    }

    /** Computed error helpers must flow through refuse(), not tell()/sendFailure(). */
    private static final Pattern ERROR_VALUE = Pattern.compile(
            "(?i)^\\s*[\\w$]+(?:\\.[\\w$]+)*\\s*(?:\\(\\s*\\))?\\s*$");
    private static final Pattern ERROR_IDENT = Pattern.compile(
            "(?i)(error|problem|denial|reason)");

    private static String innerLiteral(String arg) {
        Matcher m = Pattern.compile("Component\\s*\\.\\s*literal\\s*\\(").matcher(arg);
        if (!m.find()) return arg;
        int open = arg.indexOf('(', m.end() - 1);
        int end = callEnd(arg, open);
        return end > open ? arg.substring(open + 1, end) : arg;
    }

    @Test
    void noComputedErrorBypass() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Call c : calls()) {
            if (!MESSAGE_METHODS.contains(c.method())) continue;
            String joined = String.join(" ", c.args());
            if (joined.contains("refusal(") || joined.contains(".refuse(")) continue;
            for (String arg : c.args()) {
                String inner = innerLiteral(arg).trim();
                // flag only when the message IS the error value:
                // a bare identifier chain (optionally a no-arg call) whose
                // name says error/problem/denial/reason
                if (ERROR_VALUE.matcher(inner).matches()
                        && ERROR_IDENT.matcher(inner).find()) {
                    String trimmed = joined.trim().replaceAll("\\s+", " ");
                    violations.add(c.file().getFileName() + ":" + c.line()
                            + " -> computed error value bypasses refusal convention: "
                            + trimmed.substring(0, Math.min(90, trimmed.length())));
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "computed denial values sent via tell():\n"
                        + String.join("\n", violations));
    }

    @Test
    void langFilesStayInParity() throws IOException {
        Set<String> ro = keySet(lang("ro_ro"));
        Set<String> en = keySet(lang("en_us"));
        Set<String> roOnly = new TreeSet<>(ro);
        roOnly.removeAll(en);
        Set<String> enOnly = new TreeSet<>(en);
        enOnly.removeAll(ro);
        assertTrue(roOnly.isEmpty() && enOnly.isEmpty(),
                "lang parity drift — ro-only: " + roOnly + " en-only: " + enOnly);
    }

    /** Spot check: a fired applicant hears why, and who can fix it. */
    @Test
    void refusalRendersReasonAndRemedy() {
        var server = new Fakes.TestServer();
        var ctx = Fakes.context(server, new Fakes.FixedClock(0), Fakes.policies());
        var players = new PlayerService(ctx);
        var guards = new GuardService(ctx, players, new AuditService(ctx),
                new EquipmentService(ctx));

        var player = server.add("fired_recruit");
        var state = players.state(player.uuid());
        state.fired = true;
        players.save(player.uuid(), state);

        guards.applyForStraja(player);

        String last = player.lastMessage();
        assertTrue(last.contains("removed"), "refusal names the reason: " + last);
        assertTrue(last.contains("Commissioner"), "refusal names the remedy: " + last);
    }
}
