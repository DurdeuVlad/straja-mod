---
title: Officials and patrols
description: Place, move, rename and dress the officials, and add patrol officers that hunt criminals.
keywords: [npc, wand, spawn, skin, name, patrol officer, guard npc, customnpcs, villager, checkpoint, route, cloner, survey rod]
---

`/straja setup tools` gives you all the tools below. They work only for operators and the Commissioner. In other hands they do nothing.

| Tool | What it does |
|---|---|
| {{ item("npc_wand") }} NPC Wand | Give an NPC a role, move it, turn an NPC of another mod into an official |
| {{ item("npc_cloner") }} NPC Cloner | Click an official to copy it, click the ground to place the copy |
| {{ item("patrol_wand") }} Patrol Wand | Click blocks to draw the patrol route. Sneak and click the air to finish |
| {{ item("survey_rod") }} Survey Rod | Click a block to put one of the station's locations there |
| {{ item("prison_marker") }} Prison Marker | Two corners make a cell |
| {{ item("room_marker") }} Room Marker | Two corners make a staff room |

## Commands

```text
/straja npc list
/straja npc spawn <role>
/straja npc set-name <npc> <name>
/straja npc set-skin <npc> <skin>
/straja npc remove <npc>
```

## Patrol officers

They do not need a player on duty. They look for wanted players within 24 blocks, stay within 24 blocks of their post, hit until three hearts are left and then arrest. Masks fool them until 3 blocks.

How far they see and how hard they are: [Patrol officers](../settings/crime.md#patrol).

## The route of the players

```text
/straja checkpoint add
/straja set-checkpoint <id>
/straja checkpoint remove <id>
```

`add` makes a new, empty checkpoint, `set-checkpoint` puts it where you stand. A route has 2 to 16 checkpoints, all in one dimension.

## The places of the station

```text
/straja set-location <name>
```

The names are `receptionist`, `secretary`, `trainer`, `armorer`, `prisonRelease`, `infirmary`, `hq`, `commissionerOffice`, `commissionerMailbox` and `reportsLectern`. Prisoners walk out at `prisonRelease`, and the Jailer stands there.

## CustomNPCs and other mods

With CustomNPCs, hit an NPC with the NPC Wand and choose a Straja profile. A villager or a creature of another mod becomes an official too. The command needs the UUID of the creature:

```text
/straja npc bind-desk <uuid> <role>
```
