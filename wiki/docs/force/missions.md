---
title: Mission boards
description: Take an order, do it, and get paid at once.
keywords: [mission, quest, order, board, kill, fetch, reward, job, carnet]
---

A mission board is a chest with orders on it, for members of the Straja.

{{ picture("board", "An order book and a board that needs one more order.", "Two guards beside a wooden chest, one holds a blue order book") }}

1. **Right-click the board**, or stand within 8 blocks and type `/straja board`.
2. **Take an order.** You can have three open at a time.
3. **Do it.** Kills and items count by themselves.
4. **Turn it in at the board.** You are paid at once.

```text
/straja board
/straja board take <id>
/straja board turnin <id>
```

An order nobody takes comes down after 7 days.

## Write an order

Officers write orders in an {{ item("order_book", 22) }} order book from the Secretary, seal it, and right-click the board with it. Put the goal in square brackets, anywhere in the text:

| Goal | Meaning |
|---|---|
| `[kill zombie 10]` | Kill 10 zombies |
| `[kill mymod:troll 3]` | Kill 3 creatures of another mod |
| `[fetch bread 32]` | Bring 32 bread |
| `[player Name 1]` | Defeat that player once |

One order pays at most 1280 bronze, and up to four players can hold a copy of it.

To put up a board, see [Boards, desks and posts](../servers/boards.md).
