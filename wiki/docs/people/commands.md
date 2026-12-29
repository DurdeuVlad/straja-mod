---
title: Player commands
description: Every command that works without operator rights.
keywords: [commands, slash, help, list, straja help]
---

Almost everything also works at an official. The commands are the shortcut.

## Everybody

| Command | What it does |
|---|---|
| `/straja` | Tells you the next step |
| `/straja status` | Your rank and state |
| `/straja rules` | The rules of the server |
| `/straja frisk <player>` | Ask to search somebody |
| `/straja frisk accept` | Agree. `decline` refuses |
| `/straja denounce <player>` | Report a corrupt guard |

## Wanted and bounties

| Command | What it does |
|---|---|
| `/straja surrender` | Turn yourself in |
| `/straja bounty list` | Who is wanted, and for how much |
| `/straja bounty surrender` | Give up to a hunter within 8 blocks |
| `/straja bail <player>` | Pay somebody's bail |
| `/straja debt <player>` | See open debts: yours, or anybody's if you are an officer |
| `/straja debt pay <player> [amount]` | Pay somebody's debts |
| `/straja manhunt` | How long the hunt for you lasts |

## In prison

| Command | What it does |
|---|---|
| `/straja job` | Jobs and what they pay |
| `/straja trade <player> <price>` | Offer what you hold. `accept` and `decline` answer |
| `/straja iou <player> <text>` | Write an IOU |
| `/straja bribe` | Offer a bribe |
| `/straja parole` | What you still need for parole |
| `/straja parole file [reason]` | Ask for parole. `appeal` files an appeal |
| `/straja parole checkin` | Check in while on parole |

## Members of the Straja

| Command | What it does |
|---|---|
| `/straja stop` | End your shift |
| `/straja absence <days> [reason]` | Say that you will be away |
| `/straja board` | Orders on the board next to you |
| `/straja dispatch` | Open calls |
| `/straja inspect <player>` | Check somebody's papers |
| `/straja search` | Search the cell in front of you |
| `/straja transfer` | Your prisoner transport |
| `/straja bribe accept` | Take a bribe. `decline` refuses |
| `/strajasalary claim` | Collect pay from the payroll |

## Officers

| Command | What it does |
|---|---|
| `/straja bounty post <player> <amount> [reason]` | Put a price on somebody |
| `/straja bounty cancel <player>` | Take it back |
| `/straja manhunt off <id>` | Call off a manhunt |
| `/straja parole docket` | Cases that wait |

A server can [take any of them away](../servers/permissions.md). What admins type is on [Staff commands](../servers/commands.md).
