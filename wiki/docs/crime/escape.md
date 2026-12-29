---
title: Break out
description: Five ways out of a cell, what each one needs, and what happens after.
keywords: [how to escape, get out, escape, break out, lockpick, pick lock, crowbar, bolt cutters, dig, tunnel, uniform, manhunt, jammed, prison break]
---

{{ shot("14-lockpick", "An open door is only the start.") }}

**First rule:** none of this works while a guard on duty is within **16 blocks** of the door.

<div class="stack" markdown="1">

| Way | You need | Takes | What can go wrong |
|---|---|---|---|
| **Pick the lock** | {{ item("lockpick") }} Lockpick | 6 seconds | 35% chance to jam the lock for 20 minutes. Weak locks never jam |
| **Cut the lock** | {{ item("bolt_cutters") }} Bolt cutters | 20 seconds | You must stay within 4 blocks |
| **Force the door** | {{ item("crowbar") }} Crowbar | 8 seconds | Works on weak locks only |
| **Dig** | Your hands | 12 swings a block | Works in dirt, gravel, sand, clay and mud. A search finds the tunnel |
| **Walk out** | {{ item("guard_uniform") }} Guard uniform | 45 seconds | A real guard nearby sees through it |

</div>

{{ picture("uniform", "Out the front way, with a Guard Uniform in your hands. An officer who is a player and on duty would notice.", "A prisoner carries a folded blue uniform past an officer who faces the other way") }}

The sixth way is [money](bribes.md).

A picked door stays open for 8 minutes, a broken one for 30. Friends can open your door from outside too. A guard on duty cannot.

{{ picture("dig", "The last swing opens the wall.", "A prisoner breaks a tunnel through a dirt wall opposite the iron bars") }}

**Digging:** hit the same block 12 times, and leave a second and a half between the swings. Clicking faster gains nothing. If your tunnel is found, you stay 30 minutes longer.

## The manhunt

{{ shot("02-escape", "Every guard who sees you gives chase. The building was made for this picture.") }}

The alarm starts a hunt of **15 minutes**. Every 30 seconds the guards get a hint where you are. It is never closer than 24 blocks, and it gets worse with every minute. So the first minutes are the hardest.

```text
/straja manhunt
```

shows how long it still lasts. After that you have an arrest warrant: nobody gets hints any more, but you stay wanted. If you are caught during the hunt, you serve **one more day**.
