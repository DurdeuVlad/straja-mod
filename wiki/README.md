# The Straja wiki

Made for <https://durdeuvlad.github.io/straja-mod/>. A push to `main` that touches the wiki, or a new
release, builds and publishes it (`.github/workflows/wiki.yml`). A pull request only builds it.

## Build it on your computer

```
pip install -r wiki/requirements.txt
cd wiki
mkdocs serve
```

Then open <http://127.0.0.1:8000/straja-mod/>. You need the git tags: `git fetch --tags`.

The build stops on a dead link, a missing picture, a heading that does not exist, or an em dash.

## Where things are

| Path | What it is |
|---|---|
| `docs/` | the pages |
| `straja_data.py`, `straja_settings.py` | all settings, staff commands and item pictures, read from the newest release |
| `content/pictures/` | pictures made in Blender (`.webp`, 1280 by 720) |
| `brand/`, `templates/` | the looks: the notice board of the station, cream paper, navy ink, red wax |
| `shell/` | search, menu, page layout, checks. The same in the wikis of all Dwurdy mods |

## It describes the released version

Settings, staff commands and item pictures come from the newest `vX.Y.Z` tag (Minecraft 1.21.1). A new setting appears by
itself; a new section of the settings file stops the build until it has a place in `PAGES` in `straja_data.py`. The other
pages are written by hand: read the changes and correct them at every release. To preview the next version:
`WIKI_REF=HEAD mkdocs serve`.

## At every release: the version history

`/history/` shows players what each version has, what came later and what is broken in it. It is made from
`versions.txt`; how to write an entry stands at the top of that file.

1. Write the entry of the new version from its release notes, one per version number, and leave the date empty. It stays
   hidden until the tag exists. A tag without an entry only gets a link to its release notes, and the build says so.
2. If a version is only for one Minecraft version, or a line only true there, start the line with `[1.20.1]`.
3. Go through the `?` lines at the top: a problem that is fixed now becomes a `!` line of the new version, one that was
   found becomes a new `?` line.

## The download page for testers

The same workflow builds it with `tools/ci/changelog_site.py` and puts it at `/downloads/`. It used to be the front page
of this address, from a workflow of its own.
