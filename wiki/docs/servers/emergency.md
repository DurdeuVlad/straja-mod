---
title: Emergency
description: Call all guards, raise their pay and tighten the patrols for an event, a raid or a riot.
keywords: [emergency, alert, hazard pay, event, raid, riot, bonus, state of emergency]
---

The Commissioner does this at the Secretary, an admin with commands. It works from the console too.

## A call to everybody

```text
/straja emergency alert Everybody to the gate
/straja emergency clear
```

Every member hears it once, also those who log in later. It ends after an hour.

## State of emergency

```text
/straja emergency start 2 3 Riot in the harbour
/straja emergency end
/straja emergency status
```

The first number multiplies all wages (at most 5), the second is how many rounds a patrol must walk. Without numbers it is double pay and 2 rounds. It stays on after a restart, until you end it.
