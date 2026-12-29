---
title: Languages and wording
description: Which language players see, how to add one, and how to call the Commissioner a Sheriff.
keywords: [language, translate, translation, romanian, german, wording, rename, sheriff, text, lang, messages]
---

## Who sees what

- **Desks, forms and chat** come in the language of each player's game: English or Romanian.
- **Books, letters and records** are read by many, so they use the language of the server.

```text
/straja config set general.language ro_ro
/straja config set general.playerLanguage false
```

The second line shows everybody the language of the server.

## Change a word

Make the file `config/straja/lang/en_us.json`. On the left is the English text, on the right yours:

```json
{
  "Commissioner": "Sheriff",
  "Trainee": "Deputy"
}
```

Restart the server. Keep every `%s` and every `{name}`: the game puts names and numbers there.

## Add a language

The same, with the code of the language as the name, for example `config/straja/lang/de_de.json`. What you leave out stays English. All texts are on the left side of [this file](https://github.com/DurdeuVlad/straja-mod/blob/main/src/main/resources/data/straja/text/ro_ro.json).

Names of items come from a resource pack: `assets/straja/lang/de_de.json`.

## Only the ranks

Those are settings: [Rank names](../settings/force.md#ranks).
