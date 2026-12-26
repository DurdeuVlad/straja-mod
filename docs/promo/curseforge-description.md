![Straja](https://media.forgecdn.net/attachments/2448/619/banner-png.png)

**Straja turns a roleplay server's police into a working institution.** NPC officials staff a station, players apply, sit an exam and earn wages in real coins, patrols arrest wanted players, and prisoners serve sentences, pay bail or appeal. It keeps running when no admin is online.

Most police mods add handcuffs and a `/jail` command. Straja adds everything around them: the careers, the paperwork, the money, the prison and the consequences.

> **Languages:** English and Romanian. Menus, forms and chat follow each player's own game language, so both can play on one server. Any other language is one file, no mod update needed: [how to translate](https://github.com/DurdeuVlad/straja-mod/blob/main/docs/translating.md).
>
> *Straja* (say STRAH-zhah) is Romanian for "the watch". It is the name of the force in the game.

## What players do

| | |
|---|---|
| **Join** | Apply at the Receptionist, pass a 6-question exam at the Instructor (5 to pass) and start as a Trainee with a kit and a signing bonus. |
| **Work** | Start a shift, walk the patrol checkpoints and earn an hourly wage paid every minute in physical coins. Trades earn on work shifts. |
| **Rise** | File a written promotion petition. The Commissioner reads it and approves or refuses. Officers go Lieutenant, Captain, Colonel. |
| **Take orders from a board** | Pick a mission from a mission board: kill 10 zombies, bring 32 bread, defeat a rival. Progress is counted for you and the pay arrives as soon as the goal is met. |
| **Serve in the army** | Enlist at the Commander, sign up for drills and sweeps, report at muster. Turnout raises unit readiness and pays service points. |
| **Break the law** | Get marked wanted, dodge patrols behind a mask, bribe a guard with coins, forge documents on an anvil. |
| **Do the time** | Cells, sentences, prison work, trades between prisoners, bail that any friend can pay, parole hearings. |

## The station runs itself

- **NPC desks instead of commands.** Receptionist, Instructor, Secretary, Armorer, Archivist, Jailer and Commander each open their own screen with labeled actions, tooltips and a yes/no page before anything costly.
- **Native forms** for everything players write: incident reports, complaints, fine appeals, mission reports.
- **Patrol NPCs** scan their post, engage wanted players, cuff them and book them into a free cell.
- **Automatic criminal marking.** An unlawful kill writes the incident, the wanted notice and, after a grace period, a state bounty.
- **Wanted posters** on your walls show each active bounty's face, name and reward and change on their own.
- **Emergency mode.** The Commissioner declares an emergency: hazard pay up to the configured multiplier and patrols of fixed full rounds.

## Roleplay depth

- **Custody:** cuffs, rope, head sack, a downed state with surrender or give-up, escort, cells with one door, bolt cutters.
- **Money:** salaries, fines, bounties, bail and bribes all move physical coins on a 64:1 ladder (bronze, brass, silver, gold).
- **Corruption:** every pocketed bribe leaves a ledger entry. Any citizen can denounce a guard, and the ledger decides.
- **Papers, please:** registered documents carry serials. Forgers strike fakes in 5 quality tiers; trained inspectors catch more of them.
- **Masks:** a carved pumpkin or head sack beats casual recognition. Checkpoints and officers up close still catch you.

## For server owners and modpack makers

- **Setup in three commands:** `/straja setup here`, `/straja setup patrol`, `/straja setup npcs`. `/straja setup` always shows a checklist of what is left.
- **Admin tools as items:** NPC Wand, Patrol Wand, Survey Rod, Prison Marker, Room Marker and NPC Cloner. Every use is re-checked on the server, so a stolen wand does nothing.
- **Change it from the game:** `/straja config` shows, explains and changes over 400 settings, from the console and command blocks too. Changes apply at once.
- **Coins included, or bring your own:** Straja has bronze, brass, silver and gold coins. Set any four item IDs to use another mod's coins or vanilla items.
- **Payroll for anyone:** put a judge, a mayor or a builder on a wage with `/straja payroll`.
- **Letters:** send a summons, an order or a parcel with `/straja letter`. It waits until the player is online.
- **Audited and backed up:** arrests, payments, promotions and admin actions go to an audit log; `/straja backup` snapshots the data.
- **No scripting runtime:** a native mod. No KubeJS, no CustomNPCs needed. CustomNPCs hosts are supported if you already use them.
- **Console and RCON** can arrest, release, change policies, declare an emergency and make backups.

## Make it your own

You need no code and no scripts, and an update never changes how your server plays.

- **Switch off what you don't want:** the exam, manhunts, parole, bribes, digging out, prison jobs, activity reports, army units, bounties and more each have a switch.
- **Presets:** `/straja config preset apply simple-jail confirm` leaves just guards, cuffs, fines, cells and sentences. Undo it with one command.
- **Modpacks:** ship `config/straja-server.toml`, or your own presets in `config/straja/presets/`.
- **Permissions:** every command has a node for LuckPerms and similar mods, such as `straja.command.prison`. Without one, op levels decide.
- **Your words:** reword any message in `config/straja/lang/<language>.json`.
- **Your items:** contraband, masks, coins and diggable blocks take item ids, tags and whole mods.

## Requirements

- Minecraft **1.21.1** with NeoForge **21.1.x** and Java 21, or
- Minecraft **1.20.1** with Forge **47.1.10** or newer (or NeoForge for 1.20.1) and Java 17
- No other mod is required
- Optional: [Envelope](https://www.curseforge.com/minecraft/mc-mods/envelope) 0.6.2+, to deliver official mail to mailboxes (1.21.1 only)
- Optional: Vampirism. When it is present, vampires use Vampirism's own downed and resurrection rules.

Install Straja on the server and on every client: it adds items, NPCs and screens.

## Links

- Source: [github.com/DurdeuVlad/straja-mod](https://github.com/DurdeuVlad/straja-mod)
- Issues: [github.com/DurdeuVlad/straja-mod/issues](https://github.com/DurdeuVlad/straja-mod/issues)
- License: LGPL-3.0-only
- Modpacks: free to include in any modpack, public or private. No need to ask.

Straja is not affiliated with Mojang or Microsoft.

***

Found a bug, or have an idea for this mod? Tell us in the [Dwurdy Workshop Discord](https://discord.gg/JEEffxDDMW), where we maintain it. Developers, testers, 3D modellers and 2D artists are welcome, and any help is appreciated.

We also maintain: [Create: Contour](https://www.curseforge.com/minecraft/mc-mods/create-contour), [Dawnmine](https://www.curseforge.com/minecraft/mc-mods/dawnmine), [Dungeon World](https://www.curseforge.com/minecraft/mc-mods/dungeon-world), [Dwurdy Sharks](https://www.curseforge.com/minecraft/mc-mods/dwurdy-sharks), [Gatehouse](https://www.curseforge.com/minecraft/mc-mods/gatehousemc), [HeapHammer](https://www.curseforge.com/minecraft/mc-mods/heaphammer), [ItemGraph](https://www.curseforge.com/minecraft/mc-mods/itemgraph), [Lifepath](https://www.curseforge.com/minecraft/mc-mods/lifepath).
