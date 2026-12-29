---
title: Boards, desks and posts
description: Mission boards, trader desks, wanted posters, prison jobs and guards who take money.
keywords: [set-price, bad price, mission board, deposit, trader, shop, desk, poster, job post, bribe post, chest, sell, quartermaster]
---

## Mission board

```text
/straja mission board
```

Then right-click a chest. How orders are written: [Mission boards](../force/missions.md#write-an-order).

```text
/straja mission deposit
```

makes a chest where players leave what an order asks for. Do the same on the chest again to take it away.

## Wanted posters

Stand where the poster should hang:

```text
/straja poster add <id>
/straja poster list
/straja poster remove <id>
```

It shows the active bounties one after another.

## Trader desk

Players sell goods to an NPC, and the goods land in your chests.

!!! warning "Prices do not work in version 1.3.0"
    The game refuses `/straja desk set-price`, because it does not accept the `:` in the name of an item. A desk without prices buys nothing. This is a bug of the mod, and it is reported. Until it is fixed, use the shop of another mod.

1. `/straja desk create <id> <npc>`
2. `/straja desk add-chest <id>`, then right-click the chests
3. `/straja desk set-price <id> <item> <bronze>`. A price of 0 takes the item off the list.

Players type `/straja desk sell <id>` next to the desk and sell everything it takes. If the chests are full, nothing is sold and nobody loses anything.

## Prison jobs

Stand where prisoners bring the goods:

```text
/straja jobpost add <id> <job> [radius]
/straja jobpost list
/straja jobpost remove <id>
```

The jobs are `kitchen`, `laundry`, `smithing` and `supply`. Without a work point, prisoners see no jobs. Change them or add your own in [Prison jobs and trades](../settings/prison.md#jobs).

## Gates

A gate checks everybody who walks through: forbidden goods, forged marks, wanted players. Version 1.3.0 has **no command to build one**. The only gates are the two that the [guided test](upkeep.md#test-everything) builds around you: `protocol_gate`, which turns people back, and `protocol_intake`, which arrests.

You can change what they do:

```text
/straja checkpoint roleban add <gate> <role>
/straja checkpoint pick <gate> evidence
/straja checkpoint pick <gate> door
/straja checkpoint pick off
/straja checkpoint ledger <player>
```

After `pick`, right-click the chests for confiscated goods, or the doors. `ledger` shows who crossed.

## A post that looks away

A place near the cells where a [bribe](../crime/bribes.md) always works:

```text
/straja post add <id> <price> [radius]
/straja post list
/straja post remove <id>
```
