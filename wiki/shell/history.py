"""The page "Version history": what each version has, and what is broken in it.

Written in versions.txt (and versions-lite.txt for a plugin with numbers of its own).
How to write an entry is explained at the top of versions.txt.
"""
import html
import re
import subprocess
from datetime import date
from pathlib import Path

KINDS = {"+": "new", "*": "changed", "!": "fixed", "?": "open"}
NAMES = {"new": "New", "changed": "Changed", "fixed": "Fixed", "open": "Not fixed yet"}
MONTHS = ("January February March April May June July August September October "
          "November December").split()


def key(version):
    """1.10.0 comes after 1.9.0, and 1.0.0-beta.2 before 1.0.0."""
    number, _, pre = version.partition("-")
    return ([int(n) for n in number.split(".")], not pre,
            [int(n) for n in re.findall(r"\d+", pre)])


def inline(text):
    text = html.escape(text, quote=False)
    text = re.sub(r"`([^`]+)`", r"<code>\1</code>", text)
    text = re.sub(r"\*\*([^*]+)\*\*", r"<strong>\1</strong>", text)
    return re.sub(r"\[([^\]]+)\]\((https?://[^)]+)\)", r'<a href="\2">\1</a>', text)


class Entry:
    def __init__(self, version, day="", games=()):
        self.version, self.day, self.games = version, day, list(games)
        self.say, self.need, self.lines, self.old = [], [], [], False
        self.id = "v" + re.sub(r"[^0-9a-z]+", "-", version)


def read(path):
    head, entries, current = {}, [], None
    for n, raw in enumerate(path.read_text("utf-8").splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        mark, _, rest = line.partition(" ")
        if mark == "=":
            part = [p.strip() for p in rest.split("|")] + ["", ""]
            current = Entry(part[0], part[1], part[2].split())
            current.old = "nolink" in part[3:]
            entries.append(current)
        elif current is None or mark == "?":
            if mark in KINDS:
                head.setdefault("open", []).append(item("open", rest))
            else:
                head[mark] = rest
        elif mark == "~":
            current.say.append(rest)
        elif mark == "&":
            current.need.append(rest)
        elif mark in KINDS:
            current.lines.append(item(KINDS[mark], rest))
        else:
            raise SystemExit(f"{path.name}, line {n}: starts with none of = ~ & + * ! ?")
    return head, entries


def item(kind, text):
    """[1.20.1 1.21.1] only there, [since 1.2.0] older versions did not have the bug."""
    games = since = ""
    while m := re.match(r"\[([^\]]+)\] ", text):
        if m[1].startswith("since "):
            since = m[1][6:]
        else:
            games = m[1]
        text = text[m.end():]
    return dict(kind=kind, games=games.split(), since=since, text=text)


class History:
    def __init__(self, root, name, repo, source):
        self.source = source.rstrip("/")
        self.head, entries = read(root / name)
        self.tags = {}
        if self.head.get("tags") != "no":
            out = subprocess.run(["git", "-C", str(repo), "for-each-ref", "refs/tags/v*",
                                  "--format=%(refname:short) %(creatordate:short)"],
                                 check=True, capture_output=True, text=True).stdout
            self.tags = dict(line.split() for line in out.splitlines())
        self.main = self.head.get("main", "").split()
        self.entries = self.released(entries)

    def tag(self, version, game):
        """The tag of a version for one Minecraft version, or None."""
        mine = [t for t in self.tags if t == "v" + version or t.startswith(f"v{version}-")]
        for t in mine:
            if re.search(rf"-mc{re.escape(game)}$", t) and "-rc" not in t:
                return t
        plain = "v" + version
        return plain if plain in self.tags else None

    def released(self, entries):
        if self.head.get("tags") == "no":
            return entries
        out = []
        for e in entries:
            if not e.day:                        # written before the release
                found = {g: t for g in e.games if (t := self.exact(e.version, g))}
                if not found:
                    print(f"versions.txt: {e.version} is not shown, it has no tag yet")
                    continue
                e.games = list(found)
                e.day = min(self.tags[t] for t in found.values())
            out.append(e)
        known = {e.version for e in entries}
        for t, day in self.tags.items():         # a release nobody wrote down
            m = re.fullmatch(r"v(\d+\.\d+\.\d+)(?:-mc([\d.]+))?", t)
            if not m or m[1] in known or m[1] in self.head.get("skip", "").split():
                continue
            e = next((e for e in out if e.version == m[1]), None)
            if e is None:
                print(f"versions.txt: no entry for {m[1]}, the page only links its release notes")
                e = Entry(m[1], day)
                e.say.append("What is new is in the release notes on GitHub.")
                out.append(e)
            e.games += [g for g in ([m[2]] if m[2] else self.main) if g not in e.games]
            e.day = min(e.day, day)
        return sorted(out, key=lambda e: key(e.version), reverse=True)

    def exact(self, version, game):
        t = f"v{version}-mc{game}"
        if t in self.tags:
            return t
        return f"v{version}" if game in self.main and f"v{version}" in self.tags else None

    # ---- html ------------------------------------------------------------

    def render(self, h):
        games = sorted({g for e in self.entries for g in e.games},
                       key=lambda g: [int(n) for n in g.split(".")], reverse=True)
        out = [f'<div class="history" data-name="{html.escape(self.head["name"])}">']
        first = next((g for g in self.main if g in games), games[0])
        pick = "".join(f'<option{" selected" if g == first else ""}>{g}</option>' for g in games)
        out.append(f'<form class="mine" hidden><label>{self.head.get("game", "Minecraft")} '
                   f'<select name="mc">{pick}</select></label>'
                   f'<label>Your version <select name="v"></select></label></form>'
                   '<div class="yours" aria-live="polite" hidden></div>')
        if notes := self.head.get("open"):
            out.append(f'<{h} id="{self.head.get("id", "")}not-fixed-yet">Not fixed yet</{h}>'
                       "<p>These problems are in the newest version too.</p>"
                       + self.items(notes, games))
        out.append(f'<{h} id="{self.head.get("id", "")}all-versions">All versions</{h}>'
                   '<p>Each version also has everything from the ones below it. '
                   'What is under "Fixed" can still be broken in the versions below.</p>')
        out += [self.entry(e, "h3" if h == "h2" else "h4") for e in self.entries]
        if end := self.head.get("before"):
            out.append(f"<p>{inline(end)}</p>")
        out.append("</div>")
        return "\n".join(out)

    def items(self, lines, games):
        def one(x):
            only = "" if not x["games"] or set(x["games"]) == set(games) else (
                f'<span class="tag">Only {" and ".join(x["games"])}</span> ')
            since = f'<span class="tag">Since {x["since"]}</span> ' if x["since"] else ""
            return (f'<li data-kind="{x["kind"]}" data-mc="{" ".join(x["games"])}" '
                    f'data-since="{x["since"]}">{only}{since}{inline(x["text"])}</li>')
        return f'<ul>{"".join(map(one, lines))}</ul>'

    def entry(self, e, h):
        y, m, d = map(int, e.day.split("-"))
        date(y, m, d)
        links = []
        for g in e.games:
            t = None if e.old else self.tag(e.version, g)
            links.append(f'<a href="{self.source}/releases/tag/{t}">{g}</a>' if t else g)
        where = f'{self.head.get("game", "Minecraft")} ' + ", ".join(links)
        body = [f'<section class="v" data-v="{e.version}" data-mc="{" ".join(e.games)}">'
                f'<{h} id="{self.head.get("id", "")}{e.id}">{e.version}</{h}>'
                f'<p class="when">{d} {MONTHS[m - 1]} {y}. {where}</p>']
        body += [f'<p class="say">{inline(s)}</p>' for s in e.say]
        body += [f'<p class="need">{inline(s)}</p>' for s in e.need]
        for kind in ("new", "changed", "fixed"):
            lines = [x for x in e.lines if x["kind"] == kind]
            if lines:
                body.append(f'<p class="kind {kind}">{NAMES[kind]}</p>{self.items(lines, e.games)}')
        return "".join(body) + "</section>"


STYLE = """<style>
.history .mine{display:flex;flex-wrap:wrap;gap:1.25rem;background:var(--panel);border:1px solid var(--line);border-radius:var(--r) var(--r) 0 0;padding:1.5rem 1.75rem;margin:2rem 0 0}
.history [hidden]{display:none!important}
.history .mine label{display:grid;gap:.5rem;flex:1 1 10.625rem;color:var(--soft);font-size:.9375rem;line-height:1.4}
.history select{font:1.0625rem/1.3 var(--body);color:var(--ink);border:1px solid var(--soft);border-radius:var(--r-small);height:3rem;padding:0 2.5rem 0 .875rem;width:100%;appearance:none;background:linear-gradient(45deg,transparent 50%,var(--soft) 0) right 1.375rem center/.375rem .375rem no-repeat,linear-gradient(-45deg,transparent 50%,var(--soft) 0) right 1rem center/.375rem .375rem no-repeat,var(--bg)}
.history .yours{margin:0 0 4rem;padding:1.5rem 1.75rem;border:1px solid var(--line);border-top:0;border-radius:0 0 var(--r) var(--r)}
.history .yours>p{margin:0 0 .75rem}
.history .yours details{border-top:1px solid var(--line);margin-top:1.25rem;padding-top:1.25rem}
.history .yours summary{font:calc(1.1875rem*var(--k))/1.4 var(--heading);color:var(--ink);cursor:pointer}
.history .v{padding:0 0 2.5rem;margin:0 0 2.5rem;border-bottom:1px solid var(--line)}
.history .v:last-child{border:0}
.history .v :is(h3,h4){font:calc(1.75rem*var(--k))/1.2 var(--heading);margin:0 0 .375rem}
.history .when{color:var(--soft);font-size:.9688rem;margin:0 0 1.25rem}
.history .say,.history .need{margin:.75rem 0}.history .need{color:var(--ink);font-weight:650}
.history .kind{font:600 1.0625rem/1.4 var(--body);margin:1.5rem 0 0;color:var(--ink)}
.history ul{margin:.625rem 0 1rem}
.history .got{color:var(--soft);white-space:nowrap}
</style>"""

SCRIPT = r"""
// The picker on the page "Version history". Without it the full list below still says everything.
for (const box of document.querySelectorAll('.history')) {
  const form = box.querySelector('.mine'), out = box.querySelector('.yours');
  const all = [...box.querySelectorAll('.v')];               // newest first
  const has = (e, mc) => e.dataset.mc.split(' ').includes(mc);
  const fits = (li, mc) => !li.dataset.mc || li.dataset.mc.split(' ').includes(mc);
  const name = box.dataset.name;
  const el = (tag, text) => Object.assign(document.createElement(tag), text ? {textContent: text} : {});

  function versions() {
    const old = form.v.value;
    form.v.replaceChildren(...all.filter(e => has(e, form.mc.value)).map(e => el('option', e.dataset.v)));
    if ([...form.v.options].some(o => o.value === old)) form.v.value = old;
  }
  function group(title, lines, open) {
    if (!lines.length) return;
    const d = el('details'), ul = el('ul');
    d.open = open;
    d.append(el('summary', title + ' (' + lines.length + ')'), ul);
    for (const [li, got] of lines) {
      const copy = li.cloneNode(true);
      copy.querySelectorAll('.tag').forEach(t => t.remove());
      if (got) copy.append(' ', Object.assign(el('span', got), {className: 'got'}));
      ul.append(copy);
    }
    out.append(d);
  }
  function show() {
    const mc = form.mc.value, at = all.findIndex(e => e.dataset.v === form.v.value);
    const mine = all.filter(e => has(e, mc)), newest = mine[0].dataset.v, v = form.v.value;
    const order = e => all.indexOf(e);
    // The first version for this Minecraft version that holds what came with entry e.
    const gotIn = e => { const f = mine.filter(m => order(m) <= order(e)).pop(); return f && f.dataset.v; };
    const pick = (list, kinds, tell) => list.flatMap(e => [...e.querySelectorAll('li')]
      .filter(li => kinds.includes(li.dataset.kind) && fits(li, mc) && tell(li, e) !== false)
      .map(li => [li, tell(li, e)]));
    const tell = (li, e) => {
      const s = li.dataset.since && all.findIndex(x => x.dataset.v === li.dataset.since);
      if (s !== '' && s !== undefined && s >= 0 && at > s) return false;   // the bug came after this version
      const g = gotIn(e);
      return g ? '(' + (li.dataset.kind === 'fixed' ? 'fixed in ' : '') + g + ')' : false;
    };
    const after = all.slice(0, at);
    out.replaceChildren();
    out.append(el('p', v === newest
      ? name + ' ' + v + ' is the newest version for Minecraft ' + mc + '.'
      : 'The newest version for Minecraft ' + mc + ' is ' + newest + '.'));
    const need = e => has(e, mc) ? [...e.querySelectorAll('.need')] : [];
    for (const p of need(all[at])) out.append(p.cloneNode(true));
    const safe = x => x[0].querySelector('strong')?.textContent === 'Security:' ? 0 : 1;       // these come first
    group('Problems ' + v + ' can have', pick(after, ['fixed'], tell).sort((a, b) => safe(a) - safe(b)), true);
    group('Before you update', after.flatMap(e => need(e).map(p => {
      const li = el('li');
      li.innerHTML = p.innerHTML;
      return [li, '(' + e.dataset.v + ')'];
    })), true);
    group('Not fixed in any version yet', [...box.querySelectorAll('li[data-kind=open]')]
      .filter(li => fits(li, mc)).filter(li => { const s = all.findIndex(x => x.dataset.v === li.dataset.since); return s < 0 || at <= s; })
      .map(li => [li, '']), v === newest);
    group('Came after ' + v, pick(after, ['new', 'changed'], tell), true);
    group(v + ' has', pick(all.slice(at), ['new'], () => ''), v === newest);
  }
  form.mc.addEventListener('change', () => { versions(); show(); });
  form.v.addEventListener('change', show);
  const ask = new URLSearchParams(location.search);            // a link such as ?mc=1.20.1&v=1.0.1
  if (ask.get('v') && box === document.querySelector('.history')) {
    const wish = ask.get('mc');
    if ([...form.mc.options].some(o => o.value === wish)) form.mc.value = wish;
  }
  versions();
  if ([...form.v.options].some(o => o.value === ask.get('v'))) form.v.value = ask.get('v');
  show();
  form.hidden = out.hidden = false;
}
"""


def page(root, config):
    """The Markdown of history.md, or None if this wiki has no versions.txt."""
    if not (root / "versions.txt").is_file():
        return None
    source = config.extra["brand"]["source"]
    main = History(root, "versions.txt", root.parent, source)
    lite = root / "versions-lite.txt"
    out = ["---", "title: Version history",
           f'description: "Pick your version of {main.head["name"]}: what it has, what came later, '
           'and what is broken in it."',
           "keywords: [version, versions, changelog, change log, release notes, update, updates, "
           "old version, older, bug, fixed, new]", "---", "", STYLE, ""]
    if lite.is_file():
        plugin = History(root, "versions-lite.txt", root.parent, source)
        out += [f'<p>For servers with Paper: <a href="#lite">{plugin.head["name"]}</a> has version '
                "numbers of its own.</p>", ""]
    out += [main.render("h2"), ""]
    if lite.is_file():
        out += [f'<h2 id="lite">{plugin.head["name"]}</h2>',
                f'<p>{inline(plugin.head["about"])}</p>', plugin.render("h3"), ""]
    out.append('<script src="../history.js" defer></script>')
    return "\n".join(out)
