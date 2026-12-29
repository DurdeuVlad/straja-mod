---
title: Make an arrest
description: Who you may arrest, how to cuff, escort, search and hand over a prisoner.
keywords: [arrest, cuff, handcuff, escort, search, frisk, evidence, warrant, bolo, confiscate, jail someone, reward, take prisoner]
---

{{ shot("04-arrest", "Knocked out first, then cuffed.") }}

1. **Be on duty.** Without a shift you are a civilian.
2. **Knock them out, or let them surrender.** A lethal hit does not kill, it knocks the player out for 60 seconds.
3. **Use the {{ item("cuffs", 22) }} handcuffs** on them.
4. **Walk them to the station.** They follow you. Beyond 32 blocks for 10 seconds the cuffs come off.
5. **Hand them to the Jailer.** You have 5 minutes for the way.

{{ picture("arrest", "To the station, on foot.", "A guard with handcuffs leads a player in a red hood down a street at night") }}

You earn 25 to 1000 bronze per arrest, and at most 1000 a day. Bringing somebody in alive pays four times as much.

## Who you may arrest

- A player who is **wanted**.
- A player with an unpaid fine that has turned into an arrest task.
- A player with a **warrant**.

A **BOLO** is only a notice: keep your eyes open. It is no permission to arrest. From Lieutenant on, you can write one.

!!! warning "Never kill a prisoner"
    Killing somebody who is tied or cuffed costs you 250 reputation and goes on your record.

## Search somebody

**Prisoners** you can search when they are cuffed, knocked out or jailed and stand within 4 blocks. What you take goes into an {{ item("evidence_bag", 22) }} evidence bag. Bring it to the Archivist.

**Everybody else** has to agree:

```text
/straja frisk <player>
```

They have 30 seconds to choose **Accept** or **Refuse**. This one is open to all players.

## Search a cell

Stand at the door, within 6 blocks:

```text
/straja search
```

It finds tunnels, and takes lockpicks, cutters, crowbars and uniforms.

## Take somebody to a camp

A prisoner on the way to a labour camp needs an escort, up to two guards. It pays, and it can go wrong.

```text
/straja transfer list
/straja transfer join <id>
/straja transfer pickup <id>
```
