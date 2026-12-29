---
title: Cells and prison
description: Build a cell, mark it, choose the lock, set up lockers and jail somebody by hand.
keywords: [unjail, unarrest, release prisoner, free prisoner, cell not working, invalid cell, cell, jail, prison, build, marker, arrest, release, lock, weak, locker, room size, door, iron bars]
---

## Build a cell

- Closed on all sides, with **exactly one door**. Iron bars and glass count as wall.
- Inside at least **2 by 3 blocks, and 3 high**.
- Outside at most **8 blocks** on each side.

{{ picture("cell-build", "Four wide, three deep, three high, with one iron door. The near wall is left out so that you can see inside. Yours needs it.", "A small stone room with a barred wall and one iron door, open at the front") }}

Then take the {{ item("prison_marker", 22) }} Prison Marker (`/straja setup tools`), click two opposite corners and confirm in the chat.

You can also type the corners:

```text
/straja prison cell create <id> <minX> <minY> <minZ> <maxX> <maxY> <maxZ>
/straja prison cell remove <id>
/straja prison cells
```

A server can have 32 cells. If all are full, prisoners wait in cuffs.

## Dirt, bars and locks

What you build with decides how prisoners [get out](../crime/escape.md).

- **Dirt, gravel, sand, clay and mud** can be dug through. Stone cannot.
- **Locks** are standard or weak. A weak one opens with a crowbar in 8 seconds.

```text
/straja prison locktier <cell> WEAK
/straja prison locktier <cell> STANDARD
```

## Lockers

The things of prisoners go into chests that you choose. Type the first line, then right-click the chests:

```text
/straja prison pick locker
/straja prison pick off
/straja prison lockers
```

One prisoner uses up to two chests.

## Jail and release by hand

```text
/straja prison arrest <player> <days>
/straja prison release <player>
/straja prison status
```

This works from the console too. One day is 20 minutes online, and seven days are the most.
