---
title: Forged papers
description: How to forge a document or a serial mark, how good it gets, and who notices.
keywords: [forge, forgery, fake, counterfeit, seal stamp, serial, inspector, id card, smithing table, anvil, documents, expert]
---

## Copy a document

{{ picture("forgery", "A real card, an archive document and carbon paper.", "A player at a smithing table with an ID card and carbon paper beside a lantern") }}

At a **smithing table**:

| Slot | What goes in |
|---|---|
| Template | A real one: an ID card, a document or an official instrument |
| Base | {{ item("archive_document", 22) }} An archive document for a card, an {{ item("official_envelope", 22) }} official envelope for the others |
| Addition | {{ item("carbon_paper", 22) }} Carbon paper, one for every try |

You keep the real one. You cannot forge what you never held in your hands.

## Mark a weapon

At an **anvil**: the weapon on the left, a {{ item("seal_stamp", 22) }} seal stamp on the right. It costs 5 levels and the stamp. It works only for items your server [asks to be registered](../settings/papers.md#artifactregistry), and without a setting that is none.

## How good is it?

That is decided when you take the result. The preview does not show it.

| Quality | Chance | What gives it away |
|---|---|---|
| Near perfect | 3% | The number is real, but belongs to something or somebody else |
| Fine | 7% | A number just above the last real one |
| Passable | 15% | A number nobody ever issued |
| Crude | 30% | Mistakes, such as `#RC-15_` or `#rc15` |
| Absurd | 45% | Marks such as `#RUSTY-GUN-99` |

## Who notices

| Who checks | What they catch |
|---|---|
| **A gate**, if your server has one | Crude and absurd marks. An absurd one means arrest on the spot, a crude one a notice to all guards |
| **A guard on duty**, a junior Inspector | Absurd marks and fakes that were caught before |
| **An officer**, a guard who passed the training exam, a veteran Inspector | Fine ones too |
| **The Commissioner**, an expert Inspector | Near perfect ones too |

## Check papers as a guard

Stand within 8 blocks:

```text
/straja inspect <player>
```

The **patrol guide** of the day shows a real mark and three examples of mistakes, new ones every day. An admin hands it out with `/straja book give`.
