---
title: Life in a cell
description: How long you stay, how to earn credit, trade with other prisoners and get out sooner.
keywords: [cell, jail, prison, sentence, time, days, job, work, trade, iou, prisoner, how long, afk, standing]
---

{{ shot("05-cell", "Prisoners are let out when their time is over.") }}

## How long

- **One day is 20 minutes online.** Without another rule you get one day, and never more than seven.
- **Standing still stops the clock** after 60 seconds.
- Offline time does not count.

The **Jailer** tells you how much is left.

## Work

```text
/straja job
```

shows the jobs of the prison. Bring what a job asks for to its work point. You are paid in **labour credit** and earn **standing**.

| Job | Bring | Credit | Standing | Again after |
|---|---|---|---|---|
| Kitchen | 4 bread | 6 | 1 | 10 minutes |
| Laundry | 2 white wool | 4 | 1 | 5 minutes |
| Smithy | 3 iron ingots | 10 | 2 | 15 minutes |
| Supply | 8 cobblestone | 8 | 1 | 20 minutes |

You need a standing of 50 for [parole](parole.md). A tunnel that is found costs you 3, a jammed lock 1.

## Trade with other prisoners

Hold the goods in your hand:

```text
/straja trade <player> <price>
/straja trade accept
/straja trade decline
```

The price is labour credit. With the price 0 it is a favour, and you get a signed {{ item("iou_note", 22) }} IOU instead. You can also write one yourself:

```text
/straja iou <player> two bread and a favour
```

## Out before your time

- [Pay the bail](bail.md), or let a friend do it
- [Ask for parole](parole.md)
- [Break out](escape.md)
