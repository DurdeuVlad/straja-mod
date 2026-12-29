---
title: Bribes
description: Pay a guard to open your cell, take the money, or report the guard who did.
keywords: [bribe, corruption, corrupt, denounce, report guard, pay guard, open cell, money]
---

## Pay

{{ picture("bribe", "One coin through the bars, and hope for the right guard.", "A prisoner reaches through iron bars with a brass coin while a guard looks at it") }}

In your cell, with somebody bribable within 6 blocks:

```text
/straja bribe
```

It costs **64 bronze**, unless a post has its own price. The door is open for **90 seconds**.

- **An officer who is not a player** takes it or reports you. About 4 in 10 take it. It is part of their character: who refused once will always refuse.
- **A guard who is a player** gets an offer and has a minute to answer.

## Take

```text
/straja bribe accept
/straja bribe decline
```

If a second guard on duty stands within 8 blocks, both of you are caught. And every bribe leaves a trail in the books.

## Report a corrupt guard

Any player can do it, also when the guard is offline:

```text
/straja denounce <player>
```

The books decide. If there is a trail, the officer is dismissed and gets a warrant. If not, your report stays on file. You can report once every 5 minutes.
