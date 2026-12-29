---
title: Permissions
description: Let moderators jail players without making them operators, or take a command away from everybody.
keywords: [permission, luckperms, node, moderator, op level, straja.command, lp]
---

Without a permission mod the operator level decides: 3 for admin commands, 4 for setup, 2 for the payroll, none for players.

With LuckPerms or a similar mod, every command has the node

```text
straja.command.<command>
```

**A moderator who can jail:**

```text
/lp group moderator permission set straja.command.prison true
```

**Nobody can bribe:**

```text
/lp group default permission set straja.command.bribe false
```

Some parts of a command have their own node, for example `straja.command.checkpoint.add`. They need the node of the command as well.

If the permission mod has no answer for a node, the operator level counts.

## Command blocks

They have operator level 2. To let them use `/straja config`, set `commands.setupLevel` to `2`. That lets every operator of level 2 do it too.

## The Commissioner

This office is not a permission. The Commissioner uses the desk of the Secretary and needs no operator rights.
