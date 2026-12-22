# Forgery: the black market in marks

Anyone can try to strike an authentic mark. Without an Inspector license the
result goes through the quality pyramid below, and every fake shows its flaw in
the mark on the item.

## Where forging happens

### Anvil: weapons and regulated items

Put a `seal_stamp` in the right slot and an item from
`artifactRegistry.regulatedItemIds` in the left one.

- **A licensed Inspector** gets an authentic `#RC-<n>` mark and a pending record
  in the registry (24 hours until it is legal). Cost: `forgery.anvilXpLicensed`
  levels.
- **Anyone else** gets a roll of the pyramid. Cost: `forgery.anvilXpUnlicensed`
  levels and one `seal_stamp` per strike.

Each strike makes exactly one marked item, however many are in the stack, and
costs at least one level: a vanilla anvil does not hand out a result for free.
An item that already carries `ArtifactSerial` cannot be struck again, so the
anvil shows no result. The dice are rolled only when the player takes the
result. The preview gives nothing away.

### Smithing table: documents and books

There are three copying recipes: card, document and instrument.

| Slot | What goes in |
|---|---|
| Template | **The exemplar**: a real, issued document (it carries `IdentityCardId`, `DocumentId`, `InstrumentId` or `ArtifactSerial`) |
| Base | Blank stock: `archive_document` for books, `official_envelope` for documents and instruments |
| Addition | `carbon_paper`, used up by each attempt |

The exemplar is **not used up**: one real reference can inspire any number of
copies. The rule behind it is physical: you cannot forge a kind of document you
have never held. `forgery.exemplarRequired = false` turns the rule off, for
staged admin scenes.

The assembled result is marked as waiting. The dice are rolled when the item
really reaches the inventory, by click, shift-click or any other way, and the
exemplar comes back untouched. A slip of the mouse does not burn the reference.

Licensed inspectors make copies here too. Their copy carries the exemplar's
issue data: it is an authorized copy, not a fake, and the registry can still
tell it from the original.

## The quality pyramid

| Tier | Chance | Quality | What gives it away |
|---|---|---|---|
| N1 | 3% | Near perfect | It steals a serial that really exists. The format is flawless; only the registry shows that item or holder do not match |
| N2 | 7% | Fine | Flawless format, with a serial slightly above the last one issued |
| N3 | 15% | Passable | A valid format with a fantasy number that is in no registry |
| N4 | 30% | Crude | Visible format mistakes (`#RC-15_`, `#RC--15`, `#rc15`) |
| N5 | 45% | Absurd | Marks like `#RUSTY-GUN-99`, caught by any machine at once |

About 75% of fakes die at the machines (N4 and N5), about 22% need a trained
eye, and the top 3% are almost real paper: only the registry burns them.

The weights are `forgery.tierWeights = [3, 7, 15, 30, 45]`. An invalid value
falls back to the pyramid above, so a bad config cannot make better fakes.

## What the item says and what the registry knows

A forged item **lies in its data**. `ArtifactSerial` holds the claimed serial,
stolen or invented. `ArtifactMark` holds the visible mark, flawed according to
its tier. `ArtifactForgery` keeps the internal tier.

The registry keeps the truth apart. Every attempt writes a **shadow record**
`FRG-n` with `status=FORGED`. It is never legal and never among the authentic
serials, but it stays as a trail: who forged, which mark came out, and when.
Every claimed serial is indexed, so a claim that matches no authentic record but
was shown by a fake before is `KNOWN_FORGED`, not `ABSENT`. Every strike also
writes `artifact_forge` to the audit log.

A cross-check gives one of four answers:

- `AUTHENTIC`: claim and record match.
- `CONFLICT`: the record exists but describes another item **or another
  holder**. This is what burns N1 fakes: the serial is real, the owner is not.
- `KNOWN_FORGED`: only fakes have shown this serial.
- `ABSENT`: nobody has ever claimed it.

## Staging a scene

`/straja identity forge <player> [N1..N5]` makes a forged ID card with a hint
that fits the tier. Without a tier the hints rotate.

## Configuration

```toml
[forgery]
enabled = true
tierWeights = [3, 7, 15, 30, 45]
anvilXpLicensed = 3
anvilXpUnlicensed = 5
exemplarRequired = true
```

`artifactRegistry.serialPrefix` cannot be `FRG-`: that prefix belongs to the
shadow records, and a config that uses it is rejected on load.

## Detection at the gate

A checkpoint reads **only the mark on the item**. It is a scanner, not an
archivist.

- **No mark** on a regulated item: `UNREGISTERED`. The item is confiscated and
  the traveler flagged.
- **An absurd mark** (`#GUNS4U-13`): `CRUDE`. **Arrest at the arrest line.**
- **A malformed mark** (`#RC-15_`, `#rc-15`, `#RC--15`): `FLAGGED`. The item is
  confiscated and a BOLO goes out.
- **A plausible format** (`#RC-<digits>`): it **passes**. The machine does not
  see N1 to N3, exactly as the pyramid intends.

A marked item that is not regulated is evidence in itself: a mark can only come
from the registry or from a forger.

A flag sets off the whole procedure: the exact slot is confiscated (the 2×2
crafting grid, the item on the cursor and Curios slots included) into an
evidence bag with a chain of custody. The offense is recorded as
`document_forgery` or `artifact_forgery`, the audit log gets
`forgery_detected`, and a system BOLO with authority to arrest hunts the bearer.
A second hit does not stack BOLOs, but the forgery is added to the reason of the
warrant that is already out. Every control surface scans: both checkpoint
stages, refusals, boarding, arrival at the linked gate, the wrong way through,
and an escorted exit from a camp. `artifactScanAtGates` (policy
`forgery.scanAtGates`) turns gate scanning off.

Two things are exempt from "no mark means unregistered". A sealed military crate
is one, because the Transporter's seal **is** its registration; this holds only
for `straja:sealed_military_crate`, not for any item with a SealBy tag. The
other is content of foreign storage that does not expose its data: the scanner
does not confiscate what it cannot read.

## The Inspector

The `inspector` role is placed like any other NPC (`/straja npc assign` and the
`bind-*` commands) and has its own level of expertise:

```text
/straja npc expertise <npc> <junior|veteran|expert>
```

The player chooses to present their documents at the Inspector's desk. The
Inspector describes the clue on every item caught, confiscates it, records the
offense and raises the BOLO. Someone clean is told that everything is in order.

**Officers can do the same** with `/straja inspect <player>`. The officer's rank
decides how much they see. Civilians and officers off duty are refused. The
officer must stand next to the traveler (about 8 blocks). The Commissioner
always checks at expert level, on duty or not.

| Who | Level | What they catch |
|---|---|---|
| Junior NPC, guard on duty | JUNIOR | Absurd serials and known fakes |
| Veteran NPC, guard who passed the training quiz, officer | VETERAN | Also serials that are "almost issued" (the next 9 above the last one, the very next included) |
| Expert NPC, Commissioner | EXPERT | Also conflicts with the registry (real serial, wrong item or holder) |

## The patrol guide

```text
/straja book give [player]
```

This hands out the book of the day: the authentic pattern `#<PREFIX>-NNN`, the
sure signs of a fake and **three example flaws that change every day**. The same
day shows the same examples everywhere. Older editions stay readable but dated;
they are never updated, and the same edition is not issued twice. The guide
describes visible clues, never tiers or chances.
