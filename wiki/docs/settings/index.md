---
title: Change a setting
description: How to find and change any setting, in the game or in the file.
keywords: [config, configuration, toml, straja-server.toml, options, straja config]
---

Straja has {{ setting_count() }} settings. You rarely need the list: search for a word instead.

```text
/straja config search bribe
/straja config get escape.npcBribeAcceptPercent
/straja config set escape.npcBribeAcceptPercent 10
/straja config reset escape.npcBribeAcceptPercent
/straja config changed
```

`changed` shows everything that is different from the default. You need operator level 4. Changes work at once, unless the answer asks for a restart.

**Lists** take several entries with `;` between them, or one at a time:

```text
/straja config set fines.allowedAmounts 10; 25; 50
/straja config add escape.tunnelBlocks minecraft:oak_planks
/straja config remove escape.contrabandItems straja:lockpick
```

Lists of items and blocks take ids (`minecraft:dirt`), tags (`#minecraft:logs`), a whole mod (`create:*`) and `*` for everything.

## In the file

`config/straja-server.toml`. Save it and the change counts. A copy in `<world>/serverconfig/` wins for that world.

Marked **Only in the file** are the settings about who controls the server. Change those by hand and restart.

## The list

<div class="cards">
<a class="card" href="force/"><span><b>The force</b><span>Wages, promotions, shifts, kits, missions, the army</span></span></a>
<a class="card" href="crime/"><span><b>Crime and arrest</b><span>Bounties, masks, patrol officers, cuffs, reputation</span></span></a>
<a class="card" href="prison/"><span><b>Prison</b><span>Sentences, escapes, jobs, parole, camps, fines</span></span></a>
<a class="card" href="papers/"><span><b>Papers</b><span>ID cards, forgery, complaints, the archive</span></span></a>
<a class="card" href="server/"><span><b>Server</b><span>Language, coins, command levels, Discord</span></span></a>
</div>
