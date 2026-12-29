"""Reads every setting, its default and its explanation out of Straja's own source.

The mod has no list of its settings outside the game, so the wiki takes them
from StrajaServerConfig.java (texts, ranges) and StrajaPolicies.java (defaults).
"""
import re

STRING = r'"(?:[^"\\]|\\.)*"'


def statements(src):
    """Java statements, with comments removed and strings left alone."""
    src = re.sub(rf'({STRING})|//[^\n]*|/\*.*?\*/', lambda m: m[1] or "", src, flags=re.S)
    return re.findall(rf'(?:{STRING}|[^;"])+;', src)


def unquote(s):
    return s[1:-1].replace('\\"', '"').replace("\\n", " ").replace("\\\\", "\\")


def arguments(call):
    """Splits the inside of a call at its top level commas."""
    out, depth, cur = [], 0, ""
    for part in re.findall(rf'{STRING}|.', call, flags=re.S):
        if part in "([{" and len(part) == 1:
            depth += 1
        elif part in ")]}" and len(part) == 1:
            depth -= 1
            if depth < 0:
                break
        if part == "," and depth == 0:
            out.append(cur.strip())
            cur = ""
        else:
            cur += part
    return [a for a in out + [cur.strip()] if a]


def value(expr, fields, seen=()):
    """The default as a person would write it in the file, or None."""
    e = re.sub(r"\s+", " ", expr).strip()
    if re.fullmatch(STRING, e):
        return unquote(e)
    if re.fullmatch(r"-?[\d_]+(\.\d+)?[LdDfF]?", e):
        return re.sub(r"\.0$", "", e.replace("_", "").rstrip("LdDfF"))
    if e in ("true", "false"):
        return e
    if e == "StrajaLanguage.ENGLISH":
        return "en_us"
    m = re.match(r"(?:StrajaPolicies\.format\w+|new (?:java\.util\.)?(?:ArrayList|LinkedHashMap|LinkedHashSet)<>)\((.+)\)$", e)
    if m:
        return value(m[1], fields, seen)
    m = re.match(r"(?:java\.util\.)?Map\.of\(", e)
    if m:
        items = [value(a, fields, seen) for a in arguments(e[m.end():])]
        return None if None in items else [f"{k}={v}" for k, v in zip(items[::2], items[1::2])]
    if re.fullmatch(r"[-\d\s*+/().]+", e):
        n = eval(e)  # numbers only, see the pattern
        return str(int(n)) if n == int(n) else str(n)
    m = re.fullmatch(r"(?:defaults|this|StrajaPolicies)\.(\w+)", e) or re.fullmatch(r"([a-z]\w*)", e)
    if m and m[1] in fields and m[1] not in seen:
        return value(fields[m[1]], fields, (*seen, m[1]))
    m = re.match(r"(?:new (?:java\.util\.)?ArrayList<>\()?(?:java\.util\.)?(?:List|Set)\.of\(", e)
    if m:
        items = [value(a, fields, seen) for a in arguments(e[m.end():])]
        return None if None in items else items
    return None


def read(config, policies):
    fields = {}
    for s in statements(policies):
        m = re.match(r"\s*(?:@\w+\s*)*(?:public |private |static |final )+[\w.<>\[\], ]+? (\w+)\s*=\s*(.+);$", s, re.S)
        if m:
            fields.setdefault(m[1], m[2])
    out, path = {}, []
    for s in statements(config[config.index("static {"):]):
        for m in re.finditer(rf'\.push\(({STRING})\)|\bB\.pop\(\)', s):
            path.append(unquote(m[1])) if m[1] else path.pop()
        # lists are named List.of("name"), everything else just "name"
        d = re.search(rf'\.(define\w*)\(\s*(?:List\.of\()?({STRING})', s)
        if not d or not path:
            continue
        key = ".".join(path + [unquote(d[2])])
        comment = " ".join(unquote(x) for x in re.findall(STRING, s[:d.start()]))
        args = arguments(s[s.index("(", d.start()) + 1:])
        spread = None
        if d[1] == "defineInRange" and len(args) >= 4:
            spread = [value(a, fields) for a in args[2:4]]
            spread = None if None in spread else spread
        out[key] = {"text": re.sub(r"\s+", " ", comment).strip(), "range": spread,
                    "default": value(args[1], fields) if len(args) > 1 else None,
                    "file_only": ".fileOnly(" in s, "restart": ".afterRestart(" in s}
    return out
