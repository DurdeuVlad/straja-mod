---
title: Shifts and patrols
description: Start a shift, walk the checkpoints, answer calls and stop without losing pay.
keywords: [duty, checkpoint, patrol, beat, shift, stop, whistle, dispatch, afk, off duty, absence]
---

## Start and end

Start at the **Secretary**, and end there too: up to Sergeant you have to stand within 8 blocks. From Lieutenant on, you start and stop where you like.

`/straja stop` ends the shift.

## The round

{{ picture("patrol", "Two guards on their round at dusk.", "A guard with a baton and a second guard walk along a street with lanterns") }}

1. Follow the arrow above your hotbar to the next checkpoint.
2. When you have been there, the next one opens. After the first round, that takes 5 minutes.
3. After one full round the patrol is complete. A patrol lasts an hour at most.

Being late is not a failure. You only get a reminder, unless your server uses the strict [route mode](../settings/force.md#duty).

## What stops your wage

- **15 minutes without moving.** Chat counts as activity.
- **240 paid minutes in a day.** You can go on working, without pay.
- **More than 5 minutes offline.** The shift ends, but you keep what you earned.

## Calls

When somebody reports a crime or breaks out, the nearest guards on duty get a call.

```text
/straja dispatch
/straja dispatch accept <call>
/straja dispatch decline <call>
```

Help on somebody else's incident and your wage **doubles for 10 minutes**.

{{ item("alarm_whistle") }} **Alarm whistle:** use it to call the guards near you. It is heard 32 blocks away and needs 2 minutes to rest.

## Away for a while

Members who are silent for a week are marked as inactive. Say it before you go, up to 30 days:

```text
/straja absence 10 holiday
```

Once a week you also write a short activity report at the Secretary. If you forget, the game files one for you.
