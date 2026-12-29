---
title: Only a simple jail
description: Switch off exams, bounties, escapes or anything else you do not want, with one command or one by one.
keywords: [disable, switch off, turn off, preset, simple-jail, full-roleplay, features, minimal, remove]
---

## One command

```text
/straja config preset apply simple-jail confirm
```

This leaves **guards, cuffs, fines, cells and sentences**. Off are, among others, the exam, bounties, posters, masks, manhunts, every way to break out, prison jobs, parole, ID cards, forgery, complaints, the archive, reputation, the army, reports and calls.

Look first, or change your mind:

```text
/straja config preset show simple-jail
/straja config preset apply previous confirm
/straja config preset apply full-roleplay confirm
```

`previous` undoes the last preset. `full-roleplay` puts every setting back to its default, your own changes too.

## One by one

```text
/straja config set quiz.enabled false
```

| Feature | Setting |
|---|---|
| Exam: everybody who signs up is a Trainee | `quiz.enabled` |
| Bounties | `bounty.enabled` |
| Wanted posters | `poster.enabled` |
| Masks | `mask.enabled` |
| Knocked out instead of dead | `downed.enabled` |
| Being wanted after a kill | `automark.kills` |
| Manhunts | `manhunt.enabled` |
| Digging out | `escape.diggingEnabled` |
| Picking and breaking locks | `escape.lockBreakingEnabled` |
| Bribes | `escape.bribesEnabled` |
| Walking out in uniform | `escape.disguiseEnabled` |
| Prison jobs | `jobs.enabled` |
| Trades between prisoners | `jobs.tradeEnabled` |
| Parole and appeals | `parole.enabled` |
| Fines | `fines.enabled` |
| Debts keep prisoners inside | `debt.enabled` |
| Reputation | `reputation.enabled` |
| ID cards | `identityCards.enabled` |
| Forgery | `forgery.enabled` |
| The army | `army.enabled` |
| Activity reports | `reports.enabled` |
| Calls to guards | `dispatch.enabled` |
| Complaints | `complaints.enabled` |

What is already running, for example a parole, goes on to its end.
