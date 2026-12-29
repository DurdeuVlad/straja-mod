---
title: Parole and appeal
description: Ask for an early release, find someone to speak for you, and keep the conditions.
keywords: [parole, appeal, hearing, early release, check in, checkin, standing, advocate, docket, petition]
---

## Can I ask?

`/straja parole` shows your list. You need all of it:

- half of your sentence is served
- a [standing](cell.md#work) of 50
- no escape in the last 48 hours
- no unpaid fines
- no refusal in the last 24 hours

## The hearing

1. **File it:** `/straja parole file I worked every day`
2. **Ask somebody to speak for you:** `/straja parole advocate <player>`. They answer with `/straja parole agree` or `/straja parole decline`.
3. **An officer opens the hearing.** You have to be online.
4. **The victims have 5 minutes** to object with `/straja parole object <id>`.
5. **The officer decides:**

| Decision | What it means |
|---|---|
| **Paroled** | You walk out, with conditions |
| **Conditional** | Pay 100 labour credit within 24 hours: `/straja parole settle` |
| **Denied** | Try again after 24 hours |

## On parole

It lasts **72 hours**. Every 12 hours you check in:

```text
/straja parole checkin
```

Miss one and you are wanted again.

## Appeal

You think the sentence is wrong? File an appeal instead. It needs the same list and goes through the same hearing, so it is no way out in the first minutes.

```text
/straja parole appeal I was not even online
```

For a fine, you appeal at the [Receptionist](../people/fines.md).

## For officers

```text
/straja parole docket
/straja parole open <id>
/straja parole decide <id> paroled
```

The other two decisions are `denied` and `conditional`.
