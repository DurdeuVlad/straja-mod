"""Everything the wiki takes from Straja itself.

Settings, staff commands and item pictures come from the newest released version
(the git tag). Set WIKI_REF to build another version.
"""
import html
import io
import re
import sys
from pathlib import Path

from PIL import Image

sys.path[:0] = [str(Path(__file__).parent), str(Path(__file__).parent / "shell")]
import straja_settings  # noqa: E402
from base import Base, png  # noqa: E402

E = html.escape
JAVA = "src/main/java/com/dwurdy/straja/"
CONFIG = JAVA + "config/StrajaServerConfig.java"
POLICIES = JAVA + "domain/model/StrajaPolicies.java"
HELP = JAVA + "adapter/in/command/AdminCommandHelp.java"
ITEMS = "src/main/resources/assets/straja/textures/item/"

# Every section of the settings file, on the page where people look for it.
# The build stops when a release adds a section that is not listed here.
PAGES = {
    "force": {
        "quiz": "The exam", "salary": "Wages", "timers": "Patrol rounds and waiting times", "duty": "Shifts",
        "promotion": "Promotions", "ranks": "Rank names", "merit": "Bonuses and points", "equipment": "Kits and food",
        "armory": "The Armorer", "mission": "Missions", "army": "The army", "emergency": "Emergency",
        "reports": "Activity reports", "audiences": "Audiences", "delegation": "Decisions without the Commissioner",
        "v2Settlements": "Weekly pay and activity", "trainer": "The training manual"},
    "crime": {
        "automark": "Who becomes wanted", "bounty": "Bounties", "poster": "Wanted posters", "mask": "Masks",
        "surrender": "Surrender", "patrol": "Patrol officers", "dispatch": "Dispatch calls",
        "incidents": "Incidents and the whistle", "bolo": "Wanted notices", "downed": "Knocked out",
        "custody": "Cuffs, rope and carrying", "cuffs": "How cuffs work", "restraints": "How rope and sack work",
        "frisk": "Asking for a search", "evidence": "Evidence", "arrestRewards": "Rewards for arrests", "whip": "The whip",
        "corruption": "Corruption", "reputation": "Reputation", "recovery": "Log out, restart, death"},
    "prison": {
        "prison": "Cells and sentences", "rooms": "Size of cells and rooms", "jailer": "The Jailer", "escape": "Escapes",
        "manhunt": "Manhunts", "jobs": "Prison jobs and trades", "parole": "Parole", "transfer": "Transfers",
        "labor_camp": "Labour camps", "debt": "Debt", "fines": "Fines and appeals"},
    "papers": {
        "identityCards": "ID cards", "artifactRegistry": "Serial marks", "forgery": "Forgery",
        "detection": "Checks at the gate", "inspection": "The gate's log", "complaints": "Complaints",
        "archive": "The archive", "envelope": "Letters"},
    "server": {
        "general": "Language", "economy": "Coins", "identity": "The Commissioner", "commands": "Command levels",
        "npc": "Officials and officers", "npcMenus": "Desks", "storage": "Guarded goods", "audit": "The audit log",
        "outbound": "Discord", "protocol": "Guided test", "security": "Safety checks", "debug": "Debugging",
        "testing": "Testing"},
}
# Defaults that are worked out in code and so cannot be read from it
DEFAULTS = {
    "bounty.minPosterRank": "3",
    "salary.perHour": ["1=64", "2=128", "3=512", "4=1024", "5=2048"],
    "quiz.questions": "six questions about the rules",
    "quiz.trainingQuestions": "the questions of the mod",
    "equipment.kits": "see [Ranks and pay](../../force/ranks.md)",
    "armory.stock": "see [Equipment](../../force/equipment.md)",
    "armory.reserves": "see [Equipment](../../force/equipment.md)",
}
# Texts that only make sense to somebody who knows the code
TEXTS = {
    "salary.perHour": "Hourly wage in bronze coins, by rank level: 1 Trainee, 2 Guard, 3 Lieutenant, 4 Captain, 5 Colonel. "
                      "Used only for a grade that salary.perGrade does not list. Entries: \"level=coins\".",
    "salary.perGrade": "Hourly wage in bronze coins for each grade. Entries: \"GRADE=coins\".",
    "salary.granularitySeconds": "How often the wage grows, in seconds. Time below that is kept for the next step.",
    "salary.activityGraceSeconds": "The wage pauses after this many seconds without movement. Chat counts as activity.",
    "duty.routeMode": "FREE_BEAT: the route is a guide, a missed checkpoint is only a reminder. ROUTE: a missed checkpoint ends the shift.",
    "forgery.tierWeights": "Chances for the five qualities, from near perfect to absurd. Wrong values fall back to the default.",
    "poster.enabled": "Wanted posters show the active bounties one after another. The face changes only while nobody watches.",
    "poster.holdRadius": "A player this close stops the face from changing, in blocks.",
    "poster.cycleSeconds": "Seconds until the next face, while nobody watches.",
    "storage.watchedItems": "Items (ids, #tags, modid:*, *) that belong to the treasury, with their value: \"item=units\". Taking them "
                            "inside the marked zone makes a player a thief. Putting them back clears the debt.",
    "npc.providerMode": "customnpcs, or desk-menu for villagers and entities of other mods that open a Straja desk. debug-text is for tests.",
    "npcMenus.enabled": "Officials open a desk with buttons. false: the same actions appear as lines to click in chat.",
    "npcMenus.deskProviderEnabled": "Lets entities of other mods open a desk after `/straja npc bind-desk`.",
    "protocol.enabled": "Lets testers without operator rights use `/straja protocol`. It hands out officer rank, so only on a test world.",
    "inspection.ledgerRetentionLimit": "How many checkpoint crossings are kept. 0 keeps all of them, which grows large at a busy gate.",
    "parole.bailAmount": "Labour credit a prisoner pays when the officer decides \"conditional\".",
}


def plain(text):
    text = E(text, quote=False)
    text = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", lambda m: f'<a href="{m[2].replace(".md", "/")}">{m[1]}</a>', text)
    return re.sub(r"`([^`]+)`", r"<code>\1</code>", text)


def clean(text):
    text = re.sub(r"\s*\(bronze = 1\)", "", text)
    text = text.replace("base units", "bronze coins").replace("base-coin", "bronze").replace("Labor", "Labour").replace("labor-", "labour-")
    text = re.sub(r"\blabor (camp|account)", r"labour \1", text)
    return re.sub(r"\s*[\u2013\u2014]\s*", ": ", text)


class Wiki(Base):
    ARCHIVE = [CONFIG, POLICIES, HELP, ITEMS]
    LOGO = "src/main/resources/straja_logo.png"

    def __init__(self, root):
        super().__init__(root)
        self.settings = {}
        for key, s in straja_settings.read(self.text(CONFIG), self.text(POLICIES)).items():
            self.settings.setdefault(key.split(".")[0], []).append((key, s))
        placed = {section for page in PAGES.values() for section in page}
        if placed != set(self.settings):
            raise SystemExit(f"straja_data.py: PAGES and the settings file differ: {sorted(placed ^ set(self.settings))}")
        for key in {**TEXTS, **DEFAULTS}:
            if not any(k == key for k, _ in self.settings[key.split(".")[0]]):
                raise SystemExit(f"straja_data.py: the setting {key} does not exist any more")
        self.staff = {}
        for syntax, text, level, section in re.findall(
                r'new RootEntry\((?:Tr\.n\()?"([^"]+)"\)?, Tr\.n\("([^"]+)"\), (\w+), Tr\.n\("([^"]+)"\)\)', self.text(HELP)):
            level = {"ADMIN_PERMISSION": 3, "SETUP_PERMISSION": 4}.get(level) or int(level)
            if level:
                self.staff.setdefault(level, []).append((syntax, text))

    def text(self, path):
        return self.tree[path].decode("utf-8")

    def files(self):
        out = super().files()
        for path, data in self.tree.items():
            if path.startswith(ITEMS) and path.endswith(".png"):
                icon = Image.open(io.BytesIO(data)).convert("RGBA")
                icon = icon.crop((0, 0, icon.width, icon.width))  # first frame of an animated item
                out["items/" + path.rsplit("/", 1)[1]] = png(icon.resize((48, 48), Image.NEAREST))
        return out

    # ---- macros --------------------------------------------------------

    def m_item(self, link, name, size=28):
        return f'<img class="px" src="{link(f"items/{name}.png")}" width="{size}" height="{size}" alt="">'

    def m_setting_count(self, link):
        return str(sum(map(len, self.settings.values())))

    def m_settings(self, link, page):
        out = []
        for section, title in PAGES[page].items():
            out.append(f'\n## {title} {{ #{section.lower()} }}\n\n'
                       f'<p class="section">Section <code>{section}</code></p>')
            for key, s in self.settings[section]:
                default = DEFAULTS.get(key, s["default"])
                if default is None and key != "rooms.allowedAccessBlocks":
                    raise SystemExit(f"straja_data.py: no default found for {key}, add it to DEFAULTS")
                if isinstance(default, list):
                    default = " ; ".join(f"`{d}`" for d in default)
                elif default and not default.startswith("see "):
                    default = f"`{default}`" if " " not in default else default
                meta = [f"Default: {plain(default or 'empty')}"]
                if s["range"]:
                    meta.append(f"From {s['range'][0]} to {s['range'][1]}")
                if s["file_only"]:
                    meta.append("Only in the file")
                elif s["restart"]:
                    meta.append("After a restart")
                anchor = re.sub("[^a-z0-9]+", "-", key.lower())
                out.append(f'<div class="setting"><h3 id="{anchor}">{key}</h3><p>{plain(TEXTS.get(key, clean(s["text"])))}</p>'
                           f'<p class="meta">{"".join(f"<span>{m}</span>" for m in meta)}</p></div>')
        return "\n".join(out)

    def m_staff_commands(self, link, level):
        rows = "".join(f"<tr><td><code>{E(s)}</code></td><td>{E(t)}</td></tr>" for s, t in self.staff[int(level)])
        return f"<table><thead><tr><th>Command</th><th>What it does</th></tr></thead><tbody>{rows}</tbody></table>"
