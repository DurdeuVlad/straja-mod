"""Shared wiki shell for the Dwurdy mods: MkDocs glue, nothing about any one mod.

The mod itself comes in through three things in mkdocs.yml:
  extra.data_module   Python file next to mkdocs.yml with a class `Wiki`
  extra.brand         names, links and wordmark shown by the theme
  brand/              colours, fonts, logo (copied to /brand/)

`Wiki` gives: macros (methods starting with `m_`), generated pages, generated
files and nav groups. A page calls a macro with {{ name("arg") }}.
"""
import html
import importlib.util
import json
import re
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urljoin, urlsplit

from jinja2 import ChoiceLoader, FileSystemLoader
from mkdocs.exceptions import PluginError
from mkdocs.structure.files import File
from mkdocs.utils import get_relative_url

MACRO = re.compile(r"\{\{\s*(\w+)\((.*?)\)\s*\}\}", re.S)
DASHES = ("\u2014", "\u2015")

wiki = None
sections = []

_spec = importlib.util.spec_from_file_location(
    "shell_history", Path(__file__).with_name("history.py"))
history = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(history)


def on_config(config):
    global wiki
    root = Path(config.config_file_path).parent
    spec = importlib.util.spec_from_file_location(
        "wiki_data", root / config.extra["data_module"])
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    wiki = module.Wiki(root)
    config.extra["data"] = wiki
    config.nav = expand(config.nav)
    sections.clear()
    return config


def expand(nav):
    """Replaces "@name" entries by the nav group of that name."""
    out = []
    for item in nav:
        if isinstance(item, str) and item.startswith("@"):
            out.extend(wiki.nav(item[1:]))
        elif isinstance(item, dict):
            out.append({k: expand(v) if isinstance(v, list) else v
                        for k, v in item.items()})
        else:
            out.append(item)
    return out


def on_files(files, config):
    root = Path(config.config_file_path).parent
    for path, text in wiki.pages().items():
        files.append(File.generated(config, path, content=text))
    if text := history.page(root, config):      # versions.txt gives "Version history"
        files.append(File.generated(config, "history.md", content=text))
        files.append(File.generated(config, "history.js", content=history.SCRIPT))
    for path, data in wiki.files().items():
        files.append(File.generated(config, path, content=data))
    for f in sorted((root / "brand").rglob("*")):
        if f.is_file():
            files.append(File.generated(
                config, f"brand/{f.relative_to(root / 'brand').as_posix()}",
                content=f.read_bytes()))
    return files


def on_env(env, config, files):
    """Templates of this mod (templates/) win over the ones of the shell."""
    root = Path(config.config_file_path).parent
    env.loader = ChoiceLoader([FileSystemLoader(root / "templates"), env.loader])
    env.globals["data"] = wiki
    return env


FENCE = re.compile(r"^( +)```\w*[ \t]*\n(.*?)^\1```[ \t]*$", re.S | re.M)


def fences(markdown):
    """Code between ``` inside a list. MkDocs only knows it at the start of a line."""
    def block(m):
        code = "\n".join("    " + line if line.strip() else "" for line in m[2].rstrip("\n").split("\n"))
        return "\n" + code + "\n"
    return FENCE.sub(block, markdown)


def on_page_markdown(markdown, page, config, files):
    def link(path):
        """Site path such as "species/phoenix/" as seen from this page."""
        path, _, anchor = path.partition("#")
        url = get_relative_url(path or ".", page.url)
        return url + ("#" + anchor if anchor else "")

    def run(match):
        macro = getattr(wiki, "m_" + match[1], None)
        if macro is None:
            raise PluginError(f"{page.file.src_uri}: no macro {match[1]}")
        args = eval(f"dict(a=({match[2]},))" if match[2].strip() else "dict(a=())",
                    {"__builtins__": {}, "dict": dict})["a"]
        return macro(link, *args)

    return MACRO.sub(run, fences(markdown))


class Sections(HTMLParser):
    """Splits a rendered page at its h2 and h3 headings, for the search."""

    def __init__(self):
        super().__init__()
        self.parts = [["", "", []]]
        self.heading = self.skip = 0

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag in ("h2", "h3"):
            self.parts.append([attrs.get("id", ""), "", []])
            self.heading = 1
        elif tag in ("script", "style") or "headerlink" in (attrs.get("class") or ""):
            self.skip = 1

    def handle_endtag(self, tag):
        if tag in ("h2", "h3"):
            self.heading = 0
        elif tag in ("script", "style", "a"):
            self.skip = 0

    def handle_data(self, data):
        if self.skip:
            return
        if self.heading:
            self.parts[-1][1] += data
        else:
            self.parts[-1][2].append(data)


def on_page_content(content, page, config, files):
    # A wide table scrolls by itself, never the whole page.
    content = re.sub(r'(<div class="scroll">)?<table>(.*?)</table>(</div>)?',
                     r'<div class="scroll"><table>\2</table></div>', content, flags=re.S)
    parser = Sections()
    parser.feed(content)
    group = page.parent.title if page.parent else ""
    for i, (anchor, heading, text) in enumerate(parser.parts):
        text = re.sub(r"\s+", " ", " ".join(text)).strip()
        if not text and i:
            continue
        sections.append({
            "u": page.url + ("#" + anchor if anchor else ""),
            "p": page.meta.get("title") or page.title,
            "g": group,
            "h": heading.strip(),
            "k": " ".join(map(str, page.meta.get("keywords", []))) if i == 0 else "",
            "t": (page.meta.get("description", "") + " " + text).strip() if i == 0 else text,
        })
    return content


class Refs(HTMLParser):
    def __init__(self):
        super().__init__()
        self.refs, self.ids = [], set()

    def handle_starttag(self, tag, attrs):
        for k, v in attrs:
            if k == "id":
                self.ids.add(v)
            elif k in ("href", "src") and v:
                self.refs.append(v)


def on_post_build(config):
    site = Path(config.site_dir)
    (site / "search.json").write_text(
        json.dumps(sections, ensure_ascii=False, separators=(",", ":")), "utf-8")
    check(site)


def check(site):
    """Every local link, picture and anchor must exist; no em dashes anywhere."""
    pages = {}
    for f in site.rglob("*.html"):
        parser = Refs()
        text = f.read_text("utf-8")
        parser.feed(text)
        pages[f] = parser
        for dash in DASHES:
            if dash in html.unescape(text):
                at = html.unescape(text).index(dash)
                raise PluginError(f"em dash in {f.relative_to(site)}: "
                                  f"...{html.unescape(text)[max(0, at - 60):at + 20]}...")
    bad = []
    for f, parser in pages.items():
        if f.name == "404.html":
            continue  # its links are absolute, made for the live address
        base = "/" + f.relative_to(site).as_posix()
        for ref in parser.refs:
            if urlsplit(ref).scheme or ref.startswith("//"):
                continue
            url = urlsplit(urljoin(base, ref))
            target = site / unquote(url.path).lstrip("/")
            if target.is_dir():
                target = target / "index.html"
            if not target.is_file():
                bad.append(f"{base}: {ref}")
            elif url.fragment and target in pages \
                    and unquote(url.fragment) not in pages[target].ids:
                bad.append(f"{base}: {ref} (no such heading)")
    if bad:
        raise PluginError("Broken links:\n  " + "\n  ".join(sorted(set(bad))))
