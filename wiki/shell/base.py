"""What every mod's `Wiki` class needs: the released files, pictures, the logo."""
import html
import io
import os
import re
import subprocess
import tarfile
from pathlib import Path

from PIL import Image

E = html.escape


class Base:
    ARCHIVE = []       # paths read from the newest release
    LOGO = ""          # the mod's icon, read from the working tree
    GALLERY = "docs/promo/gallery"

    def __init__(self, root):
        self.root = Path(root)
        self.repo = self.root.parent
        self.ref = os.environ.get("WIKI_REF") or self.newest_release()
        self.version = self.ref.removeprefix("v")
        self.tree = self.read_ref()

    def git(self, *args):
        return subprocess.run(["git", "-C", str(self.repo), *args],
                              check=True, capture_output=True).stdout

    def newest_release(self):
        tags = self.git("tag", "--list", "v*", "--sort=-v:refname").decode().split()
        plain = [t for t in tags if re.fullmatch(r"v\d+\.\d+\.\d+", t)]
        if not plain:
            raise SystemExit("No release tag found. Fetch the tags: git fetch --tags")
        return plain[0]

    def read_ref(self):
        if not self.ARCHIVE:
            return {}
        tar = tarfile.open(fileobj=io.BytesIO(self.git("archive", self.ref, *self.ARCHIVE)))
        return {m.name: tar.extractfile(m).read() for m in tar if m.isfile()}

    # ---- what the shell asks for ---------------------------------------

    def pages(self):
        return {}

    def nav(self, name):
        return []

    def nav_icon(self, url):
        return None

    def files(self):
        out = {}
        for f in sorted((self.root / "content" / "pictures").glob("*.webp")):
            out[f"pictures/{f.name}"] = f.read_bytes()
        logo = Image.open(self.repo / self.LOGO).convert("RGBA")
        small = logo.resize((128, 128), Image.NEAREST if logo.width <= 128 else Image.LANCZOS)
        out["logo.png"] = png(small)
        for f in sorted((self.repo / self.GALLERY).glob("*.*")):
            if f.suffix not in (".jpg", ".png", ".webp"):
                continue
            shot = Image.open(f).convert("RGB").resize((1280, 720), Image.LANCZOS)
            buf = io.BytesIO()
            shot.save(buf, "WEBP", quality=80)
            out[f"shots/{f.stem}.webp"] = buf.getvalue()
        return out

    # ---- macros every wiki uses ----------------------------------------

    def m_version(self, link):
        return self.version

    def figure(self, link, path, caption, alt):
        return (f'<figure class="shot"><a href="{link(path)}"><img src="{link(path)}" '
                f'width="1280" height="720" loading="lazy" alt="{E(alt or caption)}"></a>'
                f'<figcaption>{E(caption)}</figcaption></figure>')

    def m_shot(self, link, name, caption, alt=None):
        """A real screenshot from the gallery."""
        return self.figure(link, f"shots/{name}.webp", caption, alt)

    def m_picture(self, link, name, caption, alt):
        """A picture made in Blender, from content/pictures. Never call it a screenshot."""
        return self.figure(link, f"pictures/{name}.webp", caption, alt)


def png(image):
    buf = io.BytesIO()
    image.save(buf, "PNG", optimize=True)
    return buf.getvalue()
