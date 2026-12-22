# Languages and translating

Straja is written in English. Every other language is a translation in three
files, and a server owner can add or change one without a new version of the
mod.

## Which language a player sees

- **Item names, tooltips, refusals and buttons on the screen** follow each
  player's own game language.
- **Desks, forms, the FAQ, status answers and chat messages** also follow the
  player's game language. A message to several players reaches each of them in
  their own. `[general] playerLanguage = false` in `config/straja-server.toml`
  gives everyone the server's language instead.
- **Books, letters and records** are written once and read by several people, so
  they use the server's language: `[general] language`, `en_us` by default. Lists
  put together line by line and the replies to admin commands use it too.

If Straja does not have a player's language, that player sees the server's
language. A regional variant uses its closest relative: `es_mx` uses `es_es`.
A message without a translation shows in English.

## Add or reword a language on your server

Create `config/straja/lang/<language>.json`, for example `de_de.json`. The key is
the English text, the value is yours:

```json
{
  "Trainee": "Rekrut",
  "Guard": "Wächter",
  "Shift started. First beat: %s.": "Dienst begonnen. Erster Posten: %s."
}
```

You do not have to translate everything: what is missing stays in English. A
file named `en_us.json` rewords the English text, for example to call the
Commissioner a Sheriff. Keep every `%s` and every `{name}`. If the order
changes, write `%1$s`, `%2$s`. Restart the server afterwards.

The full list of texts is the left side of
[text/ro_ro.json](../src/main/resources/data/straja/text/ro_ro.json).

Item names and other client text come from the usual Minecraft language file
`assets/straja/lang/<language>.json`, which a resource pack can add.

## Contribute a language to the mod

1. Copy these files and translate the values:
   - `src/main/resources/data/straja/text/ro_ro.json` (server text)
   - `src/main/resources/assets/straja/lang/en_us.json` (items and client text)
   - `src/main/resources/data/straja/manual/en_us.json` (the training manual)
2. Add the language code to `TRANSLATIONS` in
   `src/main/java/com/dwurdy/straja/config/StrajaLanguage.java`.
3. Run `./gradlew test`. It names every text that is missing, every text that is
   no longer used and every placeholder that got lost.

## Writing new text

Write it in English inside `Tr.t("...", args)`, or `Tr.n("...")` for a constant,
and add it to every file in `data/straja/text`. The unit tests fail on a message
that no translation has, and on text in another language in the code. Do not
quote a message in code to find something out later: compare ids, not text.

## Romanian names that stay in saves and configs

Straja began on a Romanian server. These names are stored in worlds and configs,
so they stay as they are, and the English ones work next to them:

| Saved or old name | English name |
|---|---|
| `MILITARY_STAGIAR`, `MILITARY_STRAJER` | Trainee, Guard |
| `PROFESSIONAL_ZILIER`, `PROFESSIONAL_MESERIAS`, `PROFESSIONAL_MESTER` | Day Laborer, Tradesman, Master |
| `OFFICER_LOCOTENENT`, `OFFICER_CAPITAN`, `OFFICER_MAIOR` | Lieutenant, Captain, Major |
| `INSTRUCTIE`, `PATRULA`, `EXERCITIU` (army operations) | training, patrol, exercise |
| `comandant`, `patrulier` (NPC roles) | commander, patrol_guard |
| `comisarTitle`, `meseriasNames` (`straja-server.toml`, `[ranks]`) | the Commissioner's title, the trade rank names |
| `rank.comisarTitle`, `rank.meseriasNames` (policy keys) | `rank.commissionerTitle`, `rank.tradeRankNames` |

These commands work under both names:

| English | Romanian |
|---|---|
| `/straja help` | `/straja ajutor` |
| `/straja rules` | `/straja regulament` |
| `/straja recruit` | `/straja recrute` |
| `/straja resign` | `/straja demisie` |
| `/straja frisk` | `/straja verificare` |
| `/straja surrender` | `/straja predare` |
| `/straja denounce` | `/straja denunt` |

"Straja" itself (say STRAH-zhah) is Romanian for "the watch". It is the name of
the mod and of the force in the game, like a proper name, in every language.
