---
title: Hunt a bounty
description: Catch a wanted player without being a guard, and get paid for it.
keywords: [bounty, hunter, hunt, rope, capture, reward, bounty hunter, catch, checkpoint]
---

You do not have to be a guard. You need a {{ item("rope", 22) }} rope, and that is [handed out by the server](../force/equipment.md#tools-that-nobody-sells).

{{ picture("hunter", "To the nearest guard, and don't get too far ahead.", "A bounty hunter with a coil of rope walks a captive to a guarded iron door") }}

1. **See who is wanted:** `/straja bounty list`
2. **Knock them out**, or make them surrender. A deadly hit does it.
3. **Use the rope on them** from close by. It works on nobody who is still on their feet, unless they gave up.
4. **Lead them to a guard** who arrests them, or through an arrest gate if your server has one. Stay close. If you lose them for 20 seconds, the rope breaks.
5. **You are paid** the moment they are arrested. The money is yours, not the guard's.

!!! note "No body, no money"
    If they die on the way, you get nothing. And nobody can collect a bounty they posted.

Officers post bounties from 64 to 65536 bronze, for 7 days:

```text
/straja bounty post <player> <amount> [reason]
/straja bounty cancel <player>
```
