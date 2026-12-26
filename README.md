# Straja Mod

![Straja Mod banner](docs/media/straja-banner.png)

A police force, army and prison for roleplay servers, run by NPCs. Players
apply, pass an exam, patrol for wages in real coins, arrest wanted players and
guard the prison. It keeps running when no admin is online.

"Straja" (say STRAH-zhah) is Romanian for "the watch". In the game it is the
name of the force, like a proper name; everything else is in plain English.

- **Minecraft** 1.20.1, **Forge** 47.1.10 or newer (or NeoForge for 1.20.1), **Java** 17.
  This is the `ver/1.20.1` branch; the 1.21.1 version lives on `main`.
- **Required mods:** none. Install Straja on the server and on every client.
- **Optional:** Vampirism (vampires keep
  its own downed rules), CustomNPCs (use its NPCs as Straja officials), and any
  mod's coins
- **Languages:** English and Romanian. Menus, forms and chat follow each
  player's game language, so both can play on one server. Any other language is
  [one file](docs/translating.md).
- **License:** LGPL-3.0

**Start here:** [player quick start](docs/player-quickstart.md)
([în română](docs/ro/player-quickstart.md)),
[admin quick start](docs/admin-quickstart.md),
[changelog](CHANGELOG.md)

Download: [CurseForge](https://www.curseforge.com/minecraft/mc-mods/straja)

## Commands in two languages

Command names are English. The Romanian names of older versions (`regulament`,
`recrute`, `demisie`, `verificare`, `predare`, `denunt`, `ajutor`) keep working;
the list is in [docs/translating.md](docs/translating.md).

## Architecture (hexagonal)

```
domain/model          pure value objects & aggregates (no MC imports — enforced by test)
application/
  port/in             inbound ports: *RoleplayUseCase, GuardDutyUseCase,
                      GuardRecruitmentUseCase, PlayerQueryUseCase,
                      NpcRegistryUseCase, FormSessionUseCase,
                      RoleplayExpansionUseCase
  port/out            outbound SPI: PlayerGateway, ServerGateway, CurrencyProvider,
                      DeliveryProvider, repositories, WorldGateway, Clock, IdGenerator
  service             use-case services: PlayerService, GuardService, EquipmentService,
                      MissionService, CustodyService, PrisonService, FineService,
                      ComplaintService, RoomService, ArchiveService, NpcAdminService,
                      MigrationService, AuditService, FormSessionService,
                      IncidentService, BoloService, EvidenceService,
                      ArrestRecordService, ReputationService, RpExpansionService
  StrajaContext       the assembled ports record injected into every service
adapter/
  in/command          Brigadier command trees (Straja/Test/Debug/Npc commands)
  in/event            Forge events (tick, login recovery, damage hooks, cell guard)
  in/npc              StrajaNpcEntity + role routing
  in/form             StrajaFormMenu + FormPayloads + FormSubmissionRouter
  in/item             physical Straja items → inbound port calls
  in/test             virtual players (test mode only)
  out/minecraft       ServerPlayer-backed gateways (inventory, position, effects)
  out/client          StrajaFormScreen (native EditBox/MultiLineEditBox UI)
  out/persistence     JsonBackedStore + NbtStore SavedData adapters
  out/delivery        LetterDeliveryProvider (Straja's own queue; Envelope has no
                      1.20.1 version)
  out/economy         ItemCoinCurrencyProvider (configurable coin items)
  out/migration       KubeJsNbtReader (pure-Java gzipped NBT reader)
bootstrap/            StrajaRuntime composition root, StrajaServerConfig → StrajaPolicies
```

Rules: adapters never contain business rules; domain/application never import
Minecraft or Forge classes (`ArchitectureBoundaryTest` enforces it).

## Player experience and commands

Straja is roleplay-first. Normal players and officers use native Straja NPCs,
physical items, clickable chat prompts, and native form screens in the world.
The NPC roles are:

- **Receptionist** — records the Straja application ("Apply to join"),
  rules, status, complaint submission/confirmation/withdrawal, fine
  payment/refusal/appeals, room status/release, native-faction declaration.
- **Trainer / Recruiter (the Instructor)** — handles the admission exam for
  applicants and invited recruits, then owns training modules, service-block
  points and progress, self-service rank-ups for configured ranks, and the
  physical training manual (`straja:training_manual`) — right-click it to read
  the rules.
- **Secretary** — copies a book recognized by `#minecraft:bookshelf_books`
  held in the main hand without consuming the original; duty self-service
  (start/checkpoint/stop, salary, coins,
  food, kit, resignation/rejoin), mission browsing/accept/report/fail, order
  carnet, complaint investigation reports, archive catalog, and **weekly
  activity reports** (§11): every member files a report per interval
  (`reports.intervalDays`, default 7) through a native form — activity,
  missions, incidents, notes for the Commissioner. The Commissioner reviews them at the
  same surface: accept, return-with-note (reopens submission), or call the
  author in. An overdue report can refuse duty start when
  `reports.blockDutyWhenOverdue` is enabled. Members can also **request an
  audience with the Commissioner** (§12) — one open request each, re-requesting
  updates the reason; the online Commissioner gets a coalesced notification and
  resolves/dismisses with an optional note, delivered to the requester on
  their next visit or login. Patrol shifts **must** start and
  end here — `/straja stop` away from the Secretary is refused for normal
  duty (free-duty ranks keep at-will stop). On duty start the guard's
  scoreboard team is captured and the `Straja` team is applied; the captured
  team is restored at shift end. Patrol routes loop — after the last
  checkpoint the next round returns to checkpoint 1 and duty ends only on
  stop or a missed deadline.
  Mission issuing is template-driven (§13): the Secretary lists enabled
  **mission templates** with the budget computed live from the wage table —
  `reward = hourlyWage(minRank) × estimatedHours × risk` Bronze per
  participant, `× maxPaidParticipants` for the draft's maximum budget. One
  click turns a template into a work order draft; a native form adjusts
  hours/risk (recomputed) or an explicit reward — anything beyond
  `mission.rewardOverrideMargin` (default +25% over the calculated value)
  requires a reason and lands in the audit log. Templates never store coin
  amounts, so wage changes re-derive every preview and new draft. The
  Commissioner administers templates in-game via `/straja mission template`
  (create/set/duplicate/enable/disable); issued missions keep their stamped
  reward, persist the template id, and can mark patrol-substituting work.
- **Armorer** — rank-gated equipment, coin purchases and requisition-reserve
  offers in the second-floor changing room.

Every role surface also exposes a contextual **I have a question** FAQ. The FAQ
is read-only and filters explanations by lifecycle state, rank and Commissioner
authority; it never replaces the server-side use-case checks. The Secretary
also copies a book held in the player's main hand on right-click, preserving
  the original and all book components.

- **Emergency system** (§25) — the Commissioner (or op/console/RCON) can raise a
  TTL-bound **urgency call** (`/straja emergency alert <message>`, default
  `emergency.urgencyTtlMinutes=60`): every online member — on- or off-duty —
  hears it once, members logging in while it is live still receive it, and the
  message points at the `hq` location when configured. `clear` dismisses early;
  expiry lapses silently. A sustained **emergency mode**
  (`/straja emergency start [multiplier] [rounds] [reason]`) multiplies every
  hourly wage accrual by the hazard-pay factor (`emergency.payMultiplier`,
  clamped by `emergency.maxPayMultiplier`; the salary tell notes the bonus)
  and turns new patrol shifts into finite runs of `emergency.patrolRounds`
  full route laps — the shift snapshots its requirement at start, so ending
  the emergency mid-shift never strands a patrol. `end` restores the base
  rate; accrued salary is untouched. State persists across restarts.
- **Commissioner admin surface** (§14) — the Secretary gives the Commissioner a
  personnel desk: the full roster and the on-duty roster, per-member
  dossiers, direct authorization at rank (skips application/exam for
  experienced hires), promote/demote/suspend/fire/reinstate, plus live
  YAML policy editing and the emergency controls. Member-scoped clicks
  carry the member's UUID and are revalidated against current state
  before dispatch — a stale or forged token cannot mutate a record.
  Every mutation is audited; non-Commissioner, non-op actors see nothing.
- **Jailer** — custody, downed-state and sentence status, officer task
  accept/complete/arrest, and issues the cuffs item when permitted.
- **Archivist** — folder read/issue, sheet authoring/edit/submit/sign,
  numbered copies via carbon paper, official envelopes, document issue.

NPC actions are rendered primarily as vanilla chest-menu desks: right-clicking
a Straja NPC opens a paged inventory-style grid where each row is an action —
destructive choices pass through an in-menu YES/NO page and nothing ever
moves in or out of the grid. The clickable chat surface stays as the fallback
for virtual/headless players, for anything the desk cannot express, and when
`npcMenus.enabled=false` in the server config turns the feature off; on that
path each click uses a short-lived, one-use token bound to the clicking
player — `/straja npc-action <token>` remains an internal boundary that is
never typed by hand and cannot be reused by another player. Bound foreign
NPCs (villagers, other mods' entities) take the same desk through the
canonical provider binding: a CustomNPCs host keeps its native `GuiCustom`
surface, while `/straja npc bind-desk` or `provider migrate desk-menu` gives
a host with no GUI of its own the same chest-menu desk — every click there
mints and consumes a provider action token, so a stale or forged click
cannot fire a second effect. Text-bearing decisions (quiz answers, mission
reports and failure reasons, complaint submissions and withdrawal reasons,
investigation reports, appeals, archive sheet edits, activity reports and
their review decisions) open a native
form screen — a server-authoritative session that is owner-bound, allowlisted,
expiring, and one-use; the payload carries only an opaque session ID and
bounded field values.

Physical items complete the loop: the Order Carnet and mission draft on
`straja:order_book`, archive folder/document/carbon paper/stamp/envelope
items, `fine_book`/`fine_notice`, the `training_manual`, cuffs, rope, head
sack, baton, whip, keys, cutters, crowbar, and room markers all route through the same
inbound ports — item metadata is only a display hint and never grants
authority.

The Service Whip is available from the Armorer for active guards (rank 2+),
for the same coin and requisition prices as the service baton. It follows the
same custody rules: damage is capped above zero health, a lethal hit creates a
downed state and surrender request, and cuffed, bound or already-downed players
cannot be struck again. A successful hit plays the eight-frame whip flick,
holding the two impact poses slightly longer alongside the normal attack swing
and strong-hit sound. It pushes the target away (`whip.knockback`, 1.75) for its low base
damage and +2 attack speed for faster follow-up swings.

The RP expansion adds a closed incident loop: citizens report incidents at the
Receptionist, on-duty guards can raise a cooldown-bound whistle call, the
Secretary dispatches one lead and bounded support, and the call resolves into
an auditable outcome. BOLOs are persistent notices, not arrest authority;
authority comes from a valid warrant/task and custody validation. A valid
search produces a read-only inventory snapshot, exact-stack confiscation and a
chain-of-custody record. Arrest paperwork links the sentence, task, fine,
incident, evidence, BOLO, complaint and reputation history. Reputation is a
separate bounded civic score: it affects recruitment and rehabilitation, but
never grants omniscient detection or the right to arrest.

## First-time setup

One command drives installation: `/straja setup` prints a checklist —
commissioner identity, the 10 administrative locations, the 4 patrol
checkpoints, and the 4 NPC officials — and always ends with the single next
step. The commissioner is also nudged at login while anything is missing.

The fast path from a fresh world:

1. Stand where the service desks should be → `/straja setup here` stamps all
   10 locations (receptionist, trainer, secretary, armorer, infirmary, …) at
   your spot; refine the NPC locations individually for the building
   layout.
2. Stand in the patrol area → `/straja setup patrol` lays a 16×16 checkpoint
   square around you with default mission times.
3. `/straja setup npcs` spawns every missing official at its configured
   location (idempotent — roles already registered are skipped, so it only
   fills gaps).

Done. Refine individual points later with `/straja set-location <name>`,
`set-checkpoint <id>`, `set-mission-time <id> <min>`, and `/straja npc …`.
Everything persists in SavedData, so setup can be interrupted and resumed
safely — the checklist always shows what remains. Prison cells and guard rooms
stay world-built (real geometry: enclosed shell, one door) via
`/straja prison cell` and `/straja room discover`.

### Admin tools

`/straja setup tools` (Commissioner or op) hands out the physical tool kit —
CustomNPCs-style pointers that converge on the same service calls as the
commands above. Every use re-checks authority server-side, so a stolen or
duplicated item is inert in a normal player's hands; pending routes, corners,
and templates live in a per-holder SavedData store and are dropped on logout.
The items are non-craftable, non-stackable, and have no mob drops.

- **NPC Wand** — for a native CustomNPCs entity, an operator left-click opens
  a native `GuiCustom` profile selector. Choose one of the preconfigured
  Straja profiles to durably wire its dialog, quest journal, and action surface
  to the NPC; click again to replace the profile or unassign it. The selector
  requires operator permission and the wand, so normal players never see it.
  The `/straja npc bind-custom` command remains a setup/debug seam using the
  same provider-neutral provisioning service. Native Straja NPCs retain the
  legacy role-management menu.
- **Patrol Wand** — click blocks to record the patrol route (re-click removes
  a point), sneak + click air to finish. Writes a variable-length route
  through the same path as `checkpoint add`/`set-checkpoint`; routes cannot
  cross dimensions.
- **Survey Rod** — click a block to choose which administrative location to
  stamp there, or stamp every missing one at once (`setup here` behavior).
- **Prison Marker** — click two opposite corners, then confirm the chat prompt
  to register the cell through `prison cell` validation.
- **NPC Cloner** — click a registered NPC to capture its role/name/skin, click
  a block face to spawn a registered copy, sneak + click air to clear the
  template. With a template captured, clicking an *unregistered* entity
  applies just the role — clone the logic onto an existing NPC, keep its
  appearance.
- **Room Marker** — unchanged room corner selection for `room discover`.

Bound foreign NPCs keep their host mod's rules: name/skin options in the
registry only reflect onto native `StrajaNpcEntity`, and the jailer assault
lifecycle (damage → arrest mission) requires the bound jailer to be
damageable in its own mod. Bindings key on entity UUID — if a host mod
respawns an NPC under a fresh UUID, detach the stale record and rebind.

Commands remain useful as an administrator/reference surface and for console or
RCON operation. Manually typed gameplay roots are OP 3 admin-gated, while setup,
policy, migration, NPC, debug and test surfaces require OP 4, so
ordinary players should not need to type them. The inventory below is therefore
not the target player UX:

- `/straja invite|recruit|quiz|resign|rejoin` — lifecycle
- `/straja start|checkpoint <id>|stop|special …` — duty & patrols
- `/straja salary|coins|food|kit` — economy
- `/straja mission create|draft|issue|accept|decline|report|fail|list` — missions
- `/straja cuffs request|accept|refuse|release|key|emergency` — restraints
- `/straja prison cell|arrest|release|status` — prison
- `/straja fine book|write|draft|issue|pay|appeal|appeals|review|recover|list|
  tasks|accept|complete|refuse|arrest|warrant|cancel` — fines & recovery
- `/straja complaint submit|list|claim|mobilize|join|leave|report|decide|
  review` — complaints
- `/straja mission board|deposit`, `/straja board`: mission boards and deposit chests
- `/straja payroll`: pay ranks and members, guards or not
- `/straja letter`: summons, orders and parcels that wait for offline players
- `/straja room mark|discover|assign|release|status|waitlist` — rooms
- `/straja archive folder|sheet|edit|recipients|submit|sign|revoke|copy|
  envelope|catalog` — archive
- `/straja npc list|spawn|assign|set-name|set-skin|remove` — native NPCs
- `/straja setup tools` — hand out the physical admin-tool kit (Commissioner/op)
- `/straja emergency alert|clear|start|end|status` — §25 urgency calls and the
  sustained emergency mode (Commissioner or op/console; `status` is public)
- `/straja migrate <worldPath>` — import legacy `kubejs_persistent_data.nbt`
  + `playerdata/*.dat` (OP 4, idempotent, audit-logged)
- `/straja backup` — create a bounded SavedData snapshot (OP 3)

Typed setup, administration, diagnostics, migration, backup, and test surfaces remain
permission-gated: OP 3 for normal administration and OP 4 for setup/operating tools.
`/straja help` is also OP 3-gated and supports `/straja <command> help` on every
command-tree node. `/straja status` and `/straja rules`
are public text conveniences; `/straja npc-action <token>` is an internal
clickable-chat boundary and is intentionally omitted from help. `/straja backup`
creates an OP 3, durable SavedData snapshot of Straja's stores; corrupt-state
preservation remains a separate internal persistence recovery behavior. See
[`docs/admin-command-help.md`](docs/admin-command-help.md) for the full operator
surface.

## Economy

Salaries, fines and rewards are physical coins. Straja has its own bronze,
brass, silver and gold coins. Each is worth 64 of the one before
(`tierRatio`). Set `bronzeCoin`, `brassCoin`, `silverCoin` and `goldCoin` under
`[economy]` to use another mod's coins or vanilla items. If a configured item
does not exist, Straja uses its own coin for it.

## Configuration

Everything can be changed without touching code, and most of it without a
restart. Two ways, both editing the same file:

- **In the game, the console or a command block:** `/straja config`
- **In a text editor:** `config/straja-server.toml`. Every setting has a comment
  with what it does, its default and its range. Saving the file applies it.
  Stop the server before you replace the file over FTP: Forge can read a half
  uploaded file, put the missing settings back to their defaults and keep yours as
  `straja-server-1.toml.bak`. The command has no such risk.

The file stays in `config/`, not inside a world. Modpacks ship
`config/straja-server.toml`.

### `/straja config`

```
/straja config                                   # all sections, changed ones marked
/straja config list escape                       # the settings of one section
/straja config changed                           # everything that differs from the default
/straja config search bribe                      # find a setting by a word
/straja config get escape.digClicks              # value, default, range, explanation
/straja config set quiz.enabled false
/straja config set fines.allowedAmounts 10; 25; 50
/straja config add escape.contrabandItems #minecraft:swords
/straja config remove escape.contrabandItems straja:lockpick
/straja config reset escape.digClicks
```

Changes are saved and applied at once; the answer says so when a setting needs a
restart (`npc.providerMode` and `npc.debugTextEnabled`). Lists take entries
separated by `;`, and `[]` empties them. Keys complete with Tab.

Settings that decide who controls the server (`identity`, `security`, `debug`
and `testing`) can be read with the command but change only in the file, and
apply after a restart.

### Switch features off

Set any of these to `false`. What is already running, such as a filed parole
case, can still be finished.

| Feature | Setting |
| --- | --- |
| Admission exam (applicants become Trainees at once) | `quiz.enabled` |
| Manhunts (a runner is simply wanted) | `manhunt.enabled` |
| Parole and appeals of a sentence | `parole.enabled` |
| Digging out, breaking locks, bribes, walking out in uniform | `escape.diggingEnabled`, `escape.lockBreakingEnabled`, `escape.bribesEnabled`, `escape.disguiseEnabled` |
| Prison jobs, trades between prisoners | `jobs.enabled`, `jobs.tradeEnabled` |
| Escorted transfers (the prisoner is moved at once) | `transfer.rideEnabled` |
| Dispatch calls, incidents, whistle | `dispatch.enabled`, `incidents.enabled`, `incidents.whistleEnabled` |
| Activity reports, audiences, delegation | `reports.enabled`, `audiences.enabled`, `delegation.enabled` |
| Army units | `army.enabled` |
| Bounties, wanted posters, masks | `bounty.enabled`, `poster.enabled`, `mask.enabled` |
| Knockout instead of death | `downed.enabled` |
| Fines, appeals, debt, reputation | `fines.enabled`, `fines.appealsEnabled`, `debt.enabled`, `reputation.enabled` |
| ID cards, serial marks, forgeries | `identityCards.enabled`, `artifactRegistry.enabled`, `forgery.enabled` |
| Cuffs, rope, head sack, cutters, other mods' keys | `custody.*Enabled` |
| Archive, letters, complaints, evidence | `archive.enabled`, `envelope.enabled`, `complaints.enabled`, `evidence.enabled` |

### Presets

```
/straja config preset                            # list
/straja config preset show simple-jail           # what it would change
/straja config preset apply simple-jail confirm
/straja config preset apply previous confirm     # undo the last one
/straja config preset save my-server             # keep your changes as a preset
```

`simple-jail` leaves guards, cuffs, fines, cells and sentences. `full-roleplay`
puts every setting back to its default. Your own presets are
`config/straja/presets/<name>.json`, so a modpack can ship some:

```json
{
  "description": "Hard prison",
  "settings": { "escape.digClicks": 40, "escape.bribesEnabled": false }
}
```

A preset is never applied by itself.

### Permissions

Admin commands need op level 3 and setup commands op level 4.
`commands.adminLevel` and `commands.setupLevel` change that; with `setupLevel`
at 2, command blocks and functions can use `/straja config`.

With a permission mod such as LuckPerms, every command has the node
`straja.command.<command>`, for example `straja.command.prison` or
`straja.command.config`. A few subcommands have their own, such as
`straja.command.checkpoint.add`, and need the node of the command too. Without
an answer from the permission mod, the op level decides. Commands for everyone,
such as `/straja bribe`, have a node as well, so you can take them away:

```
/lp group moderator permission set straja.command.prison true
/lp group default permission set straja.command.bribe false
```

In a new world Forge 1.20.1 hands permissions to LuckPerms from the second start
on, so restart the server once after you install it.

### Item and block lists

`mask.itemIds`, `escape.tunnelBlocks`, `escape.contrabandItems`,
`rooms.allowedAccessBlocks`, `artifactRegistry.regulatedItemIds` and
`storage.watchedItems` take ids (`minecraft:dirt`), tags (`#minecraft:logs`),
everything of one mod (`create:*`) and `*`. An id that no installed mod has is
named in the server log at start.

Other lists use the encodings shown in the file's comments:

- integer tables: `"rank=coins"`, `"amount=days"`, `"severity=coins"`
- kits: `"rank=itemId,count"`
- service equipment: `"rank=key|itemId|count|replacementCost|label"`
- quiz questions: `"id|minRank|question|answer1;answer2"`

A malformed line falls back to the default. Checkpoints, officer locations,
cells, rooms and NPCs are placed in the game and saved with the world.

### Names and texts

`ranks.names`, `ranks.gradeNames` and `ranks.comisarTitle` rename the ranks.
`[Rank] Name` in chat and the player list can be switched off with
`ranks.prefixChat` and `ranks.prefixTab`. Every other message can be reworded in
`config/straja/lang/<language>.json`; see
[docs/translating.md](docs/translating.md).

### Discord link

The Discord webhook link is `discordWebhookUrl` under `[outbound]` in
`config/straja-server.toml`. On Minecraft 1.20.1 that file is never sent to
players, and `/straja config` never shows the link.

### Older overrides: `straja-policies.yaml`

`/straja policy set` from earlier versions still works and wins over the config
file. Changing the same setting with `/straja config` removes the override.
`/straja config get` tells you when one is active.

## Building & releasing

```bash
./gradlew build         # produces build/libs/straja-1.20.1-<version>.jar
```

Gradle itself needs Java 21; it compiles for Java 17 and runs the game on it.

Releases are evidence-gated. Push `vX.Y.Z-mc1.20.1-rc.N` to run
[`.github/workflows/rc.yml`](.github/workflows/rc.yml): the JAR is built once,
attested with Sigstore provenance, verified by digest through GameTests,
dedicated-server profiles, the RCON scenario suite, and the performance
budgets, then published as a GitHub **prerelease** carrying the release manifest, SBOM,
checksums, and publication ledger. The advisory real-client UI job reports
its verdict in the manifest but never blocks publication.

Push the matching stable tag `vX.Y.Z-mc1.20.1` on the **same commit** to run
[`.github/workflows/release.yml`](.github/workflows/release.yml): it locates
the highest green RC for that version+commit, downloads the exact RC bytes,
re-verifies the digest and attestation, uploads the identical bytes to CurseForge
as a release file with the notes of the `CHANGELOG.md` section
`## [X.Y.Z+mc1.20.1]`, and creates the stable GitHub Release last. No compile or
JAR task runs during promotion. `workflow_dispatch` supports `dry_run` for a
no-mutation validation pass.

Repository setup (names only — values stay in GitHub settings):

- **Secrets:** `CURSEFORGE_API_KEY`
- **Variables:** `CURSEFORGE_PROJECT_ID`
- **Environment:** `release`, restricted to release workflows/tags
- **Tags:** restrict `v*` creation to maintainers; protect `ver/1.20.1` with the
  PR checks from `ci.yml`

All external mutations are query-before-create: a matching remote
version/hash is an idempotent no-op, while the same version carrying
different bytes fails closed. The workflow never deletes remote releases.

## Testing

```bash
./gradlew test          # unit tests — pure domain, in-memory fakes
./gradlew runGameTestServer # Forge GameTests
./gradlew runRpExpansionGameTestServer # RP expansion GameTests (7 required tests)
./gradlew runServer     # headless dev server (RCON on :25575, password in run/server.properties)
```

Test mode (`config/straja-server.toml → testing.enableTestCommands = true`,
local environment, OP 4) exposes `/straja test …` — virtual players
with real inventories/positions for deterministic service and integration
checks. This is an administrator/test surface, not the player UX:

```bash
python tools/rcon.py "straja test create-player civ1"
python tools/rcon.py "straja test fine-write guard1 civ1 50 disorder "broke a window""
python tools/rcon.py "straja test fine-dump"
python tools/rcon.py "straja test advance-time 600"
python tools/rcon.py "straja test assert civ1 coins 60"
```

Virtual players are never visible when test mode is off.

The coherent expansion smoke flow is available as
`/straja test rp-expansion-flow` when test commands are enabled. It exercises
incident reporting/dispatch, callsign allocation, BOLO separation, custody,
exact-stack evidence and case linking in one server-authoritative path.

The full test matrix, GameTest batch and live-client/restart UAT checklist are
in [docs/testing.md](docs/testing.md).

## Persistence & migration

The unreleased persistence and domain foundation is documented in
[docs/straja-v2-implementation.md](docs/straja-v2-implementation.md). New
personnel, document, equipment, mission, campaign, settlement, operation, and
outbox state is server-authoritative and idempotency-keyed; physical artifacts
remain projections.

State lives in SavedData (`data/straja_*.dat`) via `JsonBackedStore` — corrupt
payloads are preserved as `_corrupt_backup` and reset, matching the reference.
Per-player state is a player SavedData section keyed by UUID.

`/straja migrate <legacyWorldPath>` imports the KubeJS world:
`kubejs_persistent_data.nbt` (fines, prisons, rooms, complaints, archive,
missions, custody, setup, audit) plus every `playerdata/*.dat`'s
`KubeJSPersistentData` (`straja_state`, fine drafts, archivist flag). Merging is
idempotent (dedup by record id) and each run is audit-logged.

## Invariants

Server is authoritative; rank text never grants authority; UUIDs take
precedence over names; every economy op is idempotent (receipt-scoped
deposits); failed delivery/payment persists a review/retry state instead of
false success; sentence time only ticks while the prisoner is online and active;
the baton and whip are structurally non-lethal.

## Known limitations

See `docs/parity-matrix.md` for the full PASS/PARTIAL/BLOCKED matrix. The
player flow is native NPCs, physical items, clickable chat, and native
server-authoritative form screens. The test profile now starts with the built
mod loaded successfully. Client live UAT is still needed to verify rendered
NPC interactions, form screens, item use, and the end-to-end client
experience.
