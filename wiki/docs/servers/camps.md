---
title: Labour camps
description: A mine where prisoners earn their freedom, and what works in version 1.3.0.
keywords: [labour camp, labor camp, mine, camp, freedom price, exit, dormitory, risk zone, transfer, camp register, expected whitespace]
---

Prisoners who do not pay go here. They mine, sell what they find and are free when they have earned the price.

!!! warning "You cannot make your own camp in version 1.3.0"
    The game refuses `/straja camp register`, because it does not accept the commas in the corners: "Expected whitespace to end one argument". This is a bug of the mod, and it is reported. Prices for [trader desks](boards.md#trader-desk) have the same problem, so prisoners could not sell anything either.

    Nothing breaks without a camp. Prisoners with debts stay in their cell until somebody pays.

## Without a camp

Let people out when their time is over, even if they owe money:

```text
/straja config set debt.enabled false
```

Or let them out only up to a certain debt, in bronze:

```text
/straja config set debt.releaseBlockThreshold 500
```

Prisoners can still earn something with [prison jobs](boards.md#prison-jobs).

## The camp of the guided test

`/straja protocol start` builds a small camp named `protocol_camp`, 11 by 7 blocks, about 14 blocks to the south of you. It is good for a look at how camps work. Stand at the place and set where prisoners arrive, sleep and are released:

```text
/straja camp spawn protocol_camp intake
/straja camp spawn protocol_camp dormitory
/straja camp spawn protocol_camp release
```

The price of freedom is a fixed sum, or a multiple of the open fines:

```text
/straja camp set-freedom-price protocol_camp flat 1s
/straja camp set-freedom-price protocol_camp fines_multiplier 2
```

```text
/straja camp transfer <player> protocol_camp
/straja camp status
```

Guards have to walk a prisoner who is more than 64 blocks away. If no guard comes within 10 minutes, the prisoner goes back to the cell.

## Risk zones

On such a walk the prisoner can break loose inside a risk zone. Stand in the middle:

```text
/straja zone add <id> <radius> [name]
/straja zone list
/straja zone remove <id>
```
