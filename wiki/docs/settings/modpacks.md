---
title: For modpacks
description: Ship your own settings and presets, hand out the tools, and use items of other mods.
keywords: [modpack, pack, preset, ship, default config, license, permission, items, integration]
---

You may put Straja into any modpack, public or private. You do not have to ask.

## Ship your settings

Put `straja-server.toml` into the `config` folder of the pack. Only the lines you change are needed, the rest is filled in at the first start.

## Ship a choice

Your own presets show up beside the built-in ones. Make them in the game:

```text
/straja config preset save hard-prison
```

or write `config/straja/presets/hard-prison.json`:

```json
{
  "description": "Hard prison",
  "settings": {
    "escape.digClicks": 40,
    "escape.bribesEnabled": false
  }
}
```

Players start it with `/straja config preset apply hard-prison confirm`.

## What a pack should decide

- **Tools.** Ropes, lockpicks and the others have no recipe and are in no chest. [Add them](../force/equipment.md#tools-that-nobody-sells) to a shop, a quest or a loot table.
- **Coins.** Use the coins of your pack: [Coins](../servers/payroll.md#coins).
- **Kits.** `equipment.kits` takes items of any mod: [Kits and food](force.md#equipment).
- **Masks and forbidden goods.** `mask.itemIds` and `escape.contrabandItems` take ids, tags and whole mods.
- **Weapons to register.** With `artifactRegistry.regulatedItemIds`, guns of another mod need a serial mark at gates.
- **Handcuff keys.** Items of other mods open cuffs when their id contains `key`, `keycard` or `lockpick`.
