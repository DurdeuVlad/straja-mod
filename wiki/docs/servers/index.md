---
title: Set it up
description: From the download to a working police station in about ten minutes.
keywords: [install, setup, start, commissioner, station, first time, server, download, requirements]
---

## Install

| Minecraft | You need |
|---|---|
| **1.21.1** | NeoForge 21.1, Java 21 |
| **1.20.1** | Forge 47.1.10 or newer, Java 17 |

Put the file into `mods` on the server **and on every player's computer**. No other mod is required.

Optional: [Envelope](https://www.curseforge.com/minecraft/mc-mods/envelope) 0.6.2 or newer brings official mail to mailboxes (1.21.1 only). [Vampirism](https://www.curseforge.com/minecraft/mc-mods/vampirism-become-a-vampire) and CustomNPCs work together with Straja.

## Six steps

You need operator level 4.

1. **Name the Commissioner**, the player who runs the force. It works at once.

    ```text
    /straja setup commissioner <player>
    ```

2. **Stand where the station should be:**

    ```text
    /straja setup here
    ```

3. **Stand in the middle of the area to patrol:**

    ```text
    /straja setup patrol
    ```

    This lays four checkpoints in a square around you.

4. **Bring in the officials:**

    ```text
    /straja setup npcs
    ```

5. **Build a cell.** One closed room with one door, marked with the {{ item("prison_marker", 22) }} Prison Marker. How: [Cells and prison](prison.md).
6. **Check it:**

    ```text
    /straja setup verify
    ```

At any time, `/straja setup` shows what is done and the one next step.

## Before the first players come

- [ID, exam, parole: too much?](simple-jail.md) Switch off what you do not want.
- **Tools.** Ropes, lockpicks and crowbars have no recipe. Decide [who gets them and how](../force/equipment.md#tools-that-nobody-sells).
- **Language.** English and Romanian are included. [Other languages](languages.md)
- **Give your players this link:** [Your first shift](../force/start.md)
