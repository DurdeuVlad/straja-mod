---
title: Equipment
description: What the Armorer sells, what every tool does, and where the tools come from that nobody sells.
keywords: [armorer, baton, whip, cuffs, handcuffs, rope, lockpick, crowbar, bolt cutters, key, head sack, give, craft, recipe, buy, get]
---

{{ shot("11-armorer", "The Armorer.") }}

## What the Armorer sells

| Item | Bronze | Points | From rank |
|---|---|---|---|
| Iron sword, shield | | 3 | Trainee |
| {{ item("baton") }} Baton | 200 | 5 | Guard |
| {{ item("whip") }} Whip | 200 | 5 | Guard |
| {{ item("cuffs") }} Handcuffs | 200 | 5 | Guard |
| Diamond sword | 500 | 10 | Lieutenant |
| Diamond chestplate | 800 | | Captain |

You pay with coins, or with requisition points: one for every service point you earn.

**Food** comes from the Secretary: 8 bread every 30 minutes.

## Tools that nobody sells

These have no recipe, and no chest or mob holds them. The server hands them out.

| Item | What it is for |
|---|---|
| {{ item("rope") }} Rope | Tie somebody who is knocked out or has surrendered, and lead them away |
| {{ item("head_sack") }} Head sack | Blinds a tied player. On your own head it is a [mask](../crime/wanted.md#hide-your-face) |
| {{ item("lockpick") }} Lockpick | Opens a cell door in 6 seconds, but can jam it |
| {{ item("bolt_cutters") }} Bolt cutters | Open any cell door in 20 seconds, and cut a rope |
| {{ item("crowbar") }} Crowbar | Opens weak cell doors in 8 seconds, and cuts a rope |
| {{ item("guard_uniform") }} Guard uniform | Lets a prisoner walk out unnoticed for 45 seconds |
| {{ item("cuff_key") }} Cuff key | Opens handcuffs |
| {{ item("alarm_whistle") }} Alarm whistle | Calls the guards near you |
| {{ item("carbon_paper") }} Carbon paper | Copies documents, [honest or not](../crime/forgery.md) |

!!! note "For server owners"
    Hand them out with `/give <player> straja:rope`, a shop, a quest or a loot table of your own. The ids are `rope`, `head_sack`, `lockpick`, `bolt_cutters`, `crowbar`, `guard_uniform`, `cuff_key`, `alarm_whistle` and `carbon_paper`, all with `straja:` in front.
