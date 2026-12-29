---
title: Discord and backups
description: Send events to Discord, make backups, send letters and find out who did what.
keywords: [remove cuffs, uncuff, stuck in cuffs, discord, webhook, backup, log, audit, letter, mail, doctor, repair, check, maintenance, broken]
---

## Discord

Put the link of your webhook into `config/straja-common.toml` and restart the server:

```toml
[outbound]
discordWebhookUrl = "https://discord.com/api/webhooks/..."
```

!!! warning "Not in straja-server.toml"
    That file is sent to every player who joins. Whoever has the link can write in your channel.

## Backups

```text
/straja backup
```

saves the data of Straja inside the world. It does not replace a backup of the world itself.

## Something looks wrong

```text
/straja setup verify
/straja doctor consistency
```

Both only look and change nothing. The first checks the station, the second the books: missions, payments, equipment.

If a player is stuck in cuffs:

```text
/straja cuffs release <player>
```

## Letters

```text
/straja letter templates
/straja letter send <player> <template>
/straja letter queue
/straja letter cancel <id>
```

The templates are `summons`, `project`, `request`, `questioning` and `order`. With `held` you send the item in your hand. A letter waits until the player is online and has a free slot.

## Test everything

On a test world, `/straja protocol start` builds a gate, a cell and a camp and leads you through every feature with a fake suspect.
