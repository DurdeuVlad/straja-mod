# Changelog

## 1.3.1 - 2026-12-30

### Fixed

- Commands that could not be typed now work: `/straja camp register` with its
  two corners, `/straja checkpoint arrestdest <site> CAMP:<id>`,
  `/straja desk set-price` and `sell`, `/straja checkpoint illegal` and
  `carryban`, storage deposits, equipment, NPC skins such as
  `straja:textures/entity/npc/guard.png`, and a mission start with a date.
- `/straja camp register` takes its corners as `100,40,100 160,80,160` or as
  `100 40 100 160 80 160`. Item names and arrest destinations complete with Tab.
- The admin guide writes the price of freedom the way the command takes it,
  `flat 1g 32s` without quotes. The player guide no longer says that the
  Commissioner must accept a soldier's application.
- A setting changed with `/straja config` could fall back to its old value when
  another one was changed half a second earlier, for example by command blocks.

## 1.3.0 - 2026-12-26

Make Straja your own without touching code. Nothing changes on your server by
itself: every new setting starts with what Straja did before. Only the server
needs the update.

### Added

- `/straja config` shows and changes all 400 settings from the game, the console
  or a command block: `list`, `changed`, `search`, `get`, `set`, `reset`, `add`
  and `remove`. A change is saved and applied at once, and so is an edit of
  `config/straja-server.toml`. Before, that needed a restart.
- Presets: `/straja config preset apply simple-jail confirm` leaves only guards,
  cuffs, fines, cells and sentences. `full-roleplay` puts everything back, and
  `previous` undoes the last preset. Save your own with `preset save`, or ship
  them in a modpack as `config/straja/presets/<name>.json`.
- On/off switches for the admission exam, manhunts, parole, each way to escape
  (digging, breaking locks, bribes, disguise), prison jobs, trades between
  prisoners, dispatch, activity reports, audiences, delegation and army units.
- Numbers that could not be changed before: whip damage and knockback, how far witnesses
  see a murder, how close patrol officers must be to cuff or hit, who may post a
  bounty, how long missions stay on the board, army operation times and more.
- A permission node for every command, `straja.command.<command>`, for LuckPerms
  and similar mods. Without one, op levels decide as before, and
  `commands.adminLevel` and `commands.setupLevel` change those levels.
- Item and block lists take tags (`#minecraft:logs`), whole mods (`create:*`) and
  `*`. The server log names ids that no installed mod has.
- Every setting in the file now explains itself.

### Fixed

- Settings that had no effect now work: `custody.criminalCutterEnabled`,
  `custody.universalKeyEnabled`, `custody.secondWeaponHitBehavior` (`CANCEL`
  spares a knocked out player), `labor_camp.freedomPriceMode` for new camps and
  `rooms.allowedAccessBlocks`. If you changed one of these before, check that it
  says what you want.
- The whip pushes its target away. Before, it threw the target at the guard.

## 1.2.4 - 2026-12-26

**If you set a Discord webhook link in Straja on Minecraft 1.21.1, update now
and replace the webhook.** Up to 1.2.3, every player who joined your server also
received your `straja-server.toml`, with the webhook link in it. Anyone who has
that link can post in your Discord channel. If you never set
`discordWebhookUrl`, you are not affected. The Minecraft 1.20.1 version is not
affected, so there is no 1.2.4 for it.

### What to do

1. Put 1.2.4 on the server and start it. Players can stay on 1.2.3.
2. In Discord, open the channel's settings, Integrations, Webhooks, and delete
   the old webhook. The update cannot take back a link that players already
   received.
3. Make a new webhook and put its link in `config/straja-common.toml`, section
   `[outbound]`, key `discordWebhookUrl`. Restart the server.

### Fixed

- The webhook link is no longer sent to players. It has its own file now,
  `config/straja-common.toml`, which stays on the server.
- A link you already set moves there by itself on the first start, also from a
  world's own `serverconfig` folder. Nothing else in your settings changes.

## 1.2.3 - 2026-12-25

Bug fixes only, for worlds that move from Minecraft 1.20.1 to 1.21.1. Only the
server needs it, and there is no 1.2.3 for Minecraft 1.20.1.

### Fixed

- Mobs near a Straja official keep their gear when the world moves from
  Minecraft 1.20.1. One official in a chunk made the game skip its upgrade for
  everything else there: weapons and armor on zombies and armor stands, items in
  item frames and items on the ground lost their enchantments, names and damage.
  The official's own gear did too. Update Straja before you open the old world.
  Places nobody has visited since the move are still saved in the old form and
  come through fine; items that already lost their data stay plain.
- Wanted posters from a Minecraft 1.20.1 world stayed up forever, with the new
  ones hanging in the same place, so two names covered each other. Old posters
  are recognized now and replaced as usual. If you already moved a world, stand
  at the board and run `/kill @e[type=minecraft:text_display,distance=..3]` and
  the same with `minecraft:item_display`; the board puts up a new poster once
  you walk away.

## 1.2.2 - 2026-12-25

Bug fixes only: every way out of a cell works now, the wanted poster shows the
face, and items keep their names, enchantments and counts. The Minecraft 1.20.1
version of Straja has the same number and the same cell, poster and evidence
chest fixes; its release tag is `v1.2.2-mc1.20.1`.

### Fixed

- A picked, forced or bribed cell door stayed shut. It swings open now, iron
  doors included, and shuts again when the lock works again or when a prisoner
  is put back in the cell.
- Digging out of a cell did nothing: the game does not report which block a
  prisoner hits. Each swing at a diggable block counts now. A hole that was
  filled in again can be dug a second time.
- A prisoner standing next to the east or south wall of the cell counted as
  escaped.
- The wanted poster showed the back of the head, and the head covered the text.
  The face looks at you now and stands above WANTED, the name and the reward.
- A wanted poster far from every player added a copy of itself every few
  seconds.
- When a world moved here from Minecraft 1.20.1, parcels waiting in the post and
  the belongings held for prisoners came back as plain items: no name, no
  enchantments, empty shulker boxes. They keep everything now. Update Straja
  before you open the old world; items already handed out plain stay plain.
- When an evidence chest was nearly full, the rest of a seized stack fell to the
  ground as a whole stack, so a few items were duplicated.

## 1.2.1 - 2026-12-25

Bug fixes only. The Minecraft 1.20.1 version of Straja has the same number and
the same fixes; its release tag is `v1.2.1-mc1.20.1`.

### Fixed

- Documents can be forged at a smithing table by hand; the table did not
  recognize the recipes.
- Shift-clicking a stamped weapon out of the anvil took the stamp and the levels
  but gave a weapon without its mark.
- A transfer to a labor camp without a spawn point measured the distance from
  the middle of the world instead of from the camp. A far camp could move the
  prisoner at once, and a camp next door could call for an escort.
- Text on the CustomNPCs screens was dark grey on a dark background and hard to
  read. It is light now.
- `/straja setup npcs` called the Commander by the old name "comandant".

## 1.2.0 - 2026-12-22

Straja is now written in English first. Romanian stays complete, as one
translation among any number of others.

### Added

- **Every player reads Straja in their own language.** Desks, forms, the FAQ and
  chat follow the language of each player's game, so English and Romanian
  players can share a server. Books, letters, records and the replies to admin
  commands use the server's language. `[general] playerLanguage = false` gives everyone
  the server's language.
- **Any language is one file.** Put `config/straja/lang/<language>.json` on the
  server to add a language or to reword Straja's English. Players with that game
  language get it by themselves. See `docs/translating.md`.
- `/straja npc spawn`, `assign` and the `bind` commands suggest the NPC roles.
- "What is Straja?" at any NPC now says what the word means.

### Changed

- **English command names come first**: `/straja frisk`, `/straja surrender` and
  `/straja denounce` stand in the help. The Romanian names (`verificare`,
  `predare`, `denunt`, `regulament`, `recrute`, `demisie`, `ajutor`) still work.
- NPC roles are called `commander` and `patrol_guard`. `comandant` and
  `patrulier` still work.
- The policy keys `rank.meseriasNames` and `rank.comisarTitle` are now
  `rank.tradeRankNames` and `rank.commissionerTitle`. Old commands and saved
  overrides still work.
- The comments and examples in `straja-server.toml` are in English.
- Menus and messages no longer say "V2".

### Fixed

- The confirm page of every desk said DA and NU instead of YES and NO in English.
- The exam accepts a written answer in any language Straja has, not only the
  server's.
- Player records showed raw names such as `MILITARY_STAGIAR`.
- `/straja policy get` failed for the list of masks.
- On a computer set to Turkish, some commands and ids were not recognized.

Worlds and configs of older versions open unchanged. A shipped name in either
language, such as "Stagiar" or "Trainee" in your config, shows in the reader's
language. Names you chose yourself stay as you wrote them.

## 1.1.2 - 2026-12-22

### Changed

- **Pay no longer fills the chat.** The first coins of a shift are announced at
  once. After that you get one line per service block (10 minutes by default)
  and one with the rest when the shift ends. What you earn is the same.

### Fixed

- Moving a prisoner to a cell in another dimension, or back on release, made
  the server pause while it generated land nobody needed.

## 1.1.1 - 2026-12-22

The small things that were left when the same player tried 1.1.0.

### Added

- **A Jailer comes with `/straja setup npcs`.** Prisoners were told to see the
  Jailer, but setup never placed one. The Jailer stands next to the
  `prisonRelease` location. On a server that is already set up, run the command
  once more: it only adds who is missing.

### Changed

- **The first round of a shift has no waiting.** The next checkpoint opens as
  soon as you reach one. The pause (`timers.checkpointUnlockMinutes`) comes
  between checkpoints from the second round on. `ROUTE` mode and emergency
  patrols keep it from the start.
- **Enter submits a form**, such as the admission exam.
- "The cell is too small" says how big the cell is and how big it must be.
- The Prison Marker's window closes when you confirm the cell, so you can read
  the result.
- New cells are named in the server's language: `cell_1` in English.
- Menu lines that do not fit end at a whole word with "…" instead of being cut
  in the middle.
- Admin commands that change something say "Done". `/straja personnel` and
  `/straja promotion` suggest the grades and appointments, `personnel show`
  lists the active appointments, and `personnel revoke` also takes the type,
  such as `INSTRUCTOR`.

### Fixed

- A refused admin command says why. Before, `/straja personnel` and the other
  record commands answered "An unexpected error occurred" and filled the log
  with a stack trace.

## 1.1.0 - 2026-12-22

Someone who had never seen Straja set it up and played it from start to finish.
This version fixes everything that stood in their way.

### Added

- **Patrols guide you.** The direction and distance to your next checkpoint show
  above the hotbar, and messages about a checkpoint say where it is. Turn it
  off with `duty.checkpointGuide`.
- **Officials have faces, names and manners.** Ten new skins, one per role. They
  show their role above their head and turn to whoever walks up to them.
- `/straja prison cell remove <id>` forgets an empty cell.
- The console and RCON can arrest a player with `/straja prison arrest`.

### Changed

- **A checkpoint registers when you reach it.** Before, you had to press a button
  at the Secretary's desk while standing at the checkpoint.
- **The admission exam is multiple choice.** The questions no longer print the
  answer, you type a letter, and the next question opens by itself. Questions you
  wrote yourself stay as they are.
- **The Prison Marker finds the room.** Click any two blocks of its floor, walls
  or ceiling. Iron bars, glass and wall blocks close a cell too. If the room is
  open, the message says where. The Room Marker works from the floor as well.
- `/straja setup npcs` stands the officials around a shared location instead of
  inside each other.
- `/straja status`, the desk introductions and the button tooltips use plain
  words and are no longer cut off.
- `/straja setup patrol` puts checkpoints on the ground when the land is not flat.
- English messages read better: about 400 of them lost their long dashes.

### Fixed

- **An arrest without a free locker threw the prisoner's items on the ground.**
  The Straja now keeps what does not fit in a locker and returns it on release,
  or at the next login if the prisoner was offline.
- Release from jail no longer lowers the prisoner's health to 10.
- Contraband dropped for lack of a locker keeps its enchantments and other data.

## 1.0.2 - 2026-12-22

### Fixed

- **Typing the letter E in a form closed it and threw the text away**, because E
  is also the inventory key. Every form was affected: with the default keys a
  recruit could not write "commissioner" in the exam.
- Resizing the game window no longer clears a half-written form.

### Changed

- The first box of a form is ready to type in, without a click.

## 1.0.1 - 2026-12-22

### Fixed

- English servers still showed some Romanian: the "INFORMARE" heading and the
  names of the values to type in `/straja help`, the `/straja mission` help, the
  state of an identity card or an activity report, a finished tunnel in a cell
  search, and an equipment debt.

## 1.0.0 - 2026-12-22

The first stable release. It holds everything from 0.8.0, and long-running
servers stay fast.

### Fixed

- **Straja no longer slows down as records pile up.** Every fine, payment and
  arrest used to re-read and rewrite the whole history. On a test world with
  800 waiting payments, one more took about 450 ms. It now takes about 7 ms.
- **Pay that waits for room in a full inventory no longer grows the save.** Each
  retry added a permanent record, and the weekly stipend retried every second.
  Only the last attempt is kept now, and old saves shrink when that pay is
  tried again.
- `/straja backup` left out payroll, letters, join requests, delegations,
  dispatch calls, manhunts, transfers, escapes, prison jobs and parole. It now
  copies every Straja store.
- The official document and the official instrument showed a raw text key
  instead of a name.
- Opening the duty roster no longer reads every known player once per guard.

### Changed

- Waiting pay is handed out smallest amount first, so one large payment that
  does not fit cannot hold up the smaller ones.
- The weekly stipend is checked once a minute.
- Paid and cancelled payment records are removed after 90 days. Unpaid ones
  stay.

## 0.8.0 - 2026-12-22

Straja now speaks English, needs no other mod, and fixes players who could not
die. Mission boards, payroll and letters are new.

### Before you update

- **Romanian servers:** the server text is now English by default. Set
  `[general] language = "ro_ro"` in `config/straja-server.toml` to keep
  Romanian.
- **Coins:** new installs pay in Straja's own coins. An existing config keeps
  the coins it already names.
- **`/strajasalary pay <player> <amount>`** now counts in Brass, like the rest
  of the payroll.
- **Being knocked out:** falls, mobs, lava and other causes now kill as usual.
  Only players and Straja NPCs knock players out. Set
  `[downed] onlyFromPeople = false` for the old behaviour.

### Fixed

- **A player who died while knocked out could never be killed again.** Straja
  kept them recorded as dead and ignored every later lethal hit. Players who are
  already stuck are repaired when they log in, respawn or take a lethal hit.
- `/kill` and the void always kill, also in custody.
- Logging out while knocked out no longer avoids the death.
- The knocked-out message promised that you would wake up. It now says how long
  you have to be resuscitated.
- A second salary claim for the same amount on the same day was marked as paid
  without giving any coins.
- A delayed salary claim could be paid twice, once at login and once from the
  balance.
- Commands run from the console or RCON could print raw text keys
  instead of messages.

### Added

- **English for all server text**, about 2,200 messages. Romanian is a server
  setting.
- **Straja coins:** bronze, brass, silver and gold. No coin mod is needed.
- **Mission goals that count themselves:** `[kill zombie 10]`,
  `[fetch bread 32]` or `[player Name 1]` in the mission text (#261).
- **Mission boards and deposit chests:** `/straja mission board` and
  `/straja mission deposit` (#262).
- **Payroll for anyone:** `/straja payroll` (#263).
- **Letters:** `/straja letter` sends a summons, an order or a parcel, and keeps
  it until the player is online (#260).
- A Straja tab in the creative inventory.

### Changed

- **Envelope is optional.** Without it, Straja delivers mail itself.
- The README and the player and admin guides are in English and up to date.

## 0.7.4 — 2026-12-21

New item icons and a mod-list logo. No gameplay changes.

### Changed

- **17 items had flat one-colour placeholder squares** (baton, crowbar,
  handcuffs, cuff key, bolt cutters, keychain, archive document, folder and
  stamp, carbon paper, fine book, order book, mission carnet, fine notice,
  head sack, official envelope, rope). Each now has its own 16x16 pixel art in
  the vanilla item style. The alarm whistle is redrawn too.
- The whip, identity card and training manual showed vanilla textures (lead,
  paper, written book). They now use their own; the whip shows its animated
  crack texture.
- The NeoForge mod list now shows the Straja shield logo (#304).

## 0.7.3 — 2026-12-21

Hotfix: the Secretary desk no longer disconnects players.

### Fixes

- **Opening the Secretary desk kicked the player** with `desk lore lines out
  of bounds: 7` at every rank. The desk header (wrapped guidance, the live duty
  hint and the page indicator) reached 7 lore lines, but the client accepted at
  most 6. The limit is now 12, and the server trims lore and truncates long
  names and lines before sending, so an oversized tile loses trailing text
  instead of disconnecting the client (#301).

## 0.7.2 — 2026-11-30

Hotfix: dying through Straja no longer deletes the inventory.

### Fixes

- **Inventory kept on a real death**: giving up while downed and the downed
  deadline expiring killed the player with `setHealth(0)`, which on a real
  server skips `die()`: no death event, no inventory drops and no corpse for
  corpse mods. The player respawned at spawn with an empty inventory. Both
  paths now call a new `PlayerGateway.kill()` that runs `ServerPlayer.die`,
  so drops, the death event and the Corpse mod all fire at the death location.
  (The Corpse mod builds its corpse from `LivingDeathEvent` and `LivingDropsEvent`,
  neither of which fires without a real `die()`.)

## 0.7.0 — 2026-11-04

The institution advertises its hunts, and criminals can hide their faces:
physical wanted posters that update themselves, and a disguise mechanic
that turns patrol recognition into a real chase.

### Afișe de căutare (POSTER-1)

- **The board that updates itself**: an admin runs `/straja poster add
  <id>` at a wall and the spot materializes a floating player head over
  a caption — `CĂUTAT`, the target's name, the reward. The face cycles
  through every active bounty on the feed.
- **No mid-look flicker**: a poster only swaps its face while nobody
  stands inside `poster.holdRadius` (default 14 blocks) — the board
  waits for the reader to walk away. An empty feed shows "Nimic de
  căutat" instead of going dark.
- **Captured means down**: the moment a bounty resolves, its face stops
  being advertised — the board shows the next hunt or the idle face on
  the next sweep.
- **Offline faces still post**: the wanted head resolves the target's
  skin through the player list and the server profile cache — a logged-
  out criminal keeps their face; an unresolvable profile degrades to a
  plain head while name and reward still read.
- Boards persist across restarts (`SetupData.posterSpots`), entities are
  tagged `strajaPoster` and adopted-or-cleared on reload — never
  duplicated. `/straja poster remove <id>` tears the spot down.

### Masca (MASK-1)

- **A covered face beats the scan**: a wanted player wearing a full-face
  item from `mask.itemIds` — carved pumpkin, head sack, mob or player
  heads — is unrecognized by patrol scan. The officer walks past.
- **Not immunity**: the mask only defeats casual recognition. An officer
  inside `mask.recognitionRadius` (default 3 blocks) still makes you,
  checkpoints demand ID regardless, and the mark itself never clears —
  remove the cover and the hunt resumes instantly.
- The pumpkin's tunnel-vision cost is the balance the mechanic needed:
  evasion you pay for in awareness.

## 0.6.1 — 2026-11-04

The institution runs itself: automatic criminal marking, an NPC patrol
force, voluntary surrender, consented frisks, corruption reporting and
item-first bribery — everything below works with zero admins online.

### Autonomous institution (INST-1..4)

- **Desk GUIs read as menus, not chests**: labeled desk actions replace
  icon grids so the institution's surfaces explain themselves.
- **Verificare corporală**: officers can request a consented inventory
  check; refusing costs nothing, and the check never runs without a DA.
- **Automatic criminal marking**: an unlawful kill writes the incident,
  the BOLO and the wanted mark without a clerk — the state also posts
  the bounty itself after the grace window.
- **Patrulier — the institution's force**: patrol NPCs scan their post,
  engage wanted players, apply system cuffs and book them into free
  cells. No human officer required; desk NPCs stay at their desks.
- **Unarmed faction NPCs never fight**: a CustomNPC with empty hands
  stays passive — armament is the engagement license.

### Predarea voluntară (SURR-1)

- Wanted players get a clickable `[Predă-te]` in chat, re-offered on a
  cooldown. Debt offences settle through one pooled payment and clear;
  violent offenders take system cuffs and a discounted sentence through
  the same booking path a patrol uses — no admin needed.

### Corupția se plătește (COR-1)

- Every pocketed bribe writes an auditable money trail. Any citizen can
  run `/straja denunt <nume|uuid>` — the report checks the ledger, not
  the accusation: a proven trail writes a system warrant a patrol will
  serve, a clean file stays unproven. A witnessed exchange convicts on
  the spot. Reporter cooldown prevents spam; offline guards stay
  answerable through uuid and trail-name resolution.

### Mită cu monede & soldați plătitori (ITEM-1 + DROP-1)

- **Bribery is an item, not a command**: a jailed prisoner holding any
  coin denomination right-clicks an officer — human guards get the
  `[Acceptă]`/`[Refuză]` prompt; NPC officers answer by a stable
  honesty trait (`escape.npcBribeAcceptPercent`, default 40%). Honest
  refusals report the attempt; a witnessed acceptance relieves the
  officer on the spot — natives are dismissed, bound CustomNPCs lose
  the binding, registered entities lose the badge. No BOLO is ever
  written on an identity a patrol cannot serve.
- **Soldiers pay their own bounty**: killing a patrulier or jailer on
  a player-attributed kill drops ~2 brass (`npc.soldierCoinsMin..Max`)
  plus `npc.soldierXp` experience — farming the force is a real
  criminal income. Desk roles and environmental kills drop nothing.

## 0.6.0 — 2026-10-24

Polish + stability over 0.5.0, then the gendarmerie institution: native
desk GUIs for police and army work, commissioner setup as a command,
clickable consent links, and a full custody-to-bail loop.

### Institution surfaces & custody loop (rc.4)

The gendarmerie desks become the real way things get done: commissioner
setup is a single command, custody and bail run through the custom GUI,
and common paperwork stops needing typed commands.

- **Commissioner setup is one command**: `/straja setup commissioner
  <player>` appoints through the personnel register — effective
  immediately, survives restarts, and hands the mandate over cleanly when
  re-run. `/straja commissioner select` remains as the config-pin
  bootstrap path. The `/straja setup` checklist shows who's appointed.
- **Clickable answers instead of typed replies**: cuff requests,
  surrender offers, bribe and trade proposals arrive as `[Acceptă]` /
  `[Refuză]` links in chat — one click, time-limited, re-checked by the
  server.
- **The Temniță desk covers the whole custody loop**: prisoners see work
  quotas, trades, IOUs, bribes, debt, bail and parole status; officers
  get cell search, manhunt/transfer/bounty boards and document checks.
  Money and destructive actions confirm with a DA/NU page first.
- **Bail and trade flow through native forms**: a friend can pay a
  prisoner's bail at the jailer desk (`Plătește cauțiunea altui
  deținut`), and prisoner-to-prisoner trade offers open a form that
  delivers a clickable offer to the buyer.
- **Reliability fixes**: promotion petitions, trade/IOU/bail/bounty and
  inspection forms now open reliably from desk tiles on all NPC surfaces.
- **Commissioner authority tightened**: the config pin is now strictly a
  bootstrap seed — once a commissioner is appointed through the personnel
  register, the register alone decides who holds the role. The pin can no
  longer linger as a second, parallel grant.
- Desk pages lead with urgent actions, questions sit behind FAQ, and
  every refusal explains the remedy.

### Regression fixes (rc.5)

- **A held book no longer locks out the Secretary desk**: the
  "hold a book to get a copy" affordance used to swallow the whole
  interaction, so anyone carrying paperwork (an arrest proces-verbal, a
  signed order) could never reach `Registre și dosare` or file a report.
  The copy still happens — the desk GUI now opens on top of it, keeping
  institution tasks on the clear custom GUI instead of an item-only flow.
- **`/straja test reset-all` clears real players' inventories too**:
  scenario state used to leak across test journeys (an arrest's
  proces-verbal survived into the next run and poisoned held-slot
  checks); every reset now leaves the world truly clean for the next
  journey.

### Earlier release candidates (rc.1–rc.3)

- **Idle operations resolve quietly**: auto-scheduled unit operations
  that nobody signed up for and nobody attended drop from the ledger
  instead of recording `-8` readiness failures every cycle — units stop
  sliding to 0 while the garrison sleeps. Committed no-shows and
  officer-planned operations still fail honestly.
- Terminology normalized: members are `străjer` (RO) / displayed rank
  names (EN) across refusal, custody and mission text; the player help
  intro, FAQ "Despre Strajă", manual oath and quickstarts now describe
  Straja as the garrison's police *and* army.
- Fixes a server crash when an idle auto-operation resolved while
  another operation was due in the same tick.
- **Commissioner bootstrap**: `/straja commissioner select <player>`
  (OP 4 / console) pins the commissioner identity into the authoritative
  server config and applies it immediately — non-local installs no longer
  need hand-edited TOML to grant the role. `/straja commissioner status`
  reads back the pin; every selection is audited.
- Small copy corrections in the player/admin quickstarts and config
  comments.

## 0.5.0 — 2026-10-18

The Straja career epic: the faction now matches the public recruitment
announcement — two part-time corps, a four-grade officer ladder, announced
hourly wages, weekly activity minimums, and officer postings — on top of the
FUN overhaul (delegated authority, work economy, paperwork, duty presence,
dispatch, prison escapes, prison economy, parole). All persisted stores
upgrade in place; no world migration is required over 0.4.0.

### Announced rank & pay parity (RPP-1..4)

- Military part-time: **Stagiar → Străjer → Sergent**; professional:
  **Zilier → Meseriaș → Maistru**; officers:
  **Locotenent → Căpitan → Maior → Colonel**. `CareerGrade.nextGrade()` is
  the single transition source; demotion returns officers to their origin
  track's top rung.
- Announced hourly wages at the 64:1 bronze ratio — part-time
  64/128/256, officers 512/1024/1536/2048 — via grade-keyed
  `salaryPerGrade` (legacy level-keyed map stays as fallback for non-V2
  records). Mission reward caps rescaled to the wage economy.
- **Trades work shifts** (`WORK` duty mode): professional members earn
  hourly like enlisted — same accrual engine, same anti-AFK gate, no
  routes or checkpoints, stoppable via `/straja stop`.
- **Weekly minimum activity**: `lastActiveAt` stamps on login + duty;
  dossiers flag `INACTIVE` past `weeklyInactivityDays` (default 7).
  `/straja absence <days> [reason]` files an audited Comandament notice
  (≤ `absenceMaxNoticeDays`, default 30); returning early clears it.
- **Officer postings**: `POSTING` appointments carry a Comandament-set
  title + station + jurisdiction — sections and specialist desks —
  audited and revocable via `/straja admin personnel post|revoke`.
  Organizational only; capabilities stay grade-uniform by design.

### Duty presence (RP-friendly AFK + disconnect handling)

- Anti-AFK grace 90s → **15min** and **chat counts as activity** —
  presence on an RP server is talking, not shuffling.
- Disconnect **pauses the shift**: the wage clock resets at rejoin so
  offline minutes never pay. Away longer than
  `dutyAutoEndOfflineMinutes` (default 5, 0 disables) auto-ends the
  shift with earned wages still claimable, audited.

### FUN overhaul (#264–#273)

- FUN-1 delegated authority — bounded standing orders + revocation for
  safe delegable actions, fail-closed everywhere else.
- FUN-3 work economy; FUN-4 paperwork; FUN-5 duty presence; FUN-6
  dispatch pipeline; FUN-7 prison breaks; FUN-8 transfer rides; FUN-9
  escape paths; FUN-10 prison economy; FUN-11 parole & appeal hearings.

### Rank remodel + petition flows

- **Persisted saves migrate on load**: legacy grade names (`SERGENT`,
  `STAGIAR_SPECIALIST`, `SPECIALIST`, `MAISTRU`, `INSPECTOR`) remap —
  persisted `MILITARY_SERGENT` still means Locotenent, as it always did.
  Unknown values fail closed into corrupt-backup; checkpoint `roleBans`
  keep matching migrated records via legacy role aliases.
- All officer grades share the full non-Comisar capability set;
  professional-origin officers keep the mobilization-gated patrol rule.
- **Join quiz simplified**: fixed-order 6-question bank, pass at ≥5/6,
  per-question feedback, cooldown + full retake on failure.
- **Promotion petitions at the Secretary**: "Cere avansarea" files an
  optional-reason petition straight to review. The Comisar reads each
  petition as a written book (with advisory service stats) and stamps
  Aprobă/Respinge in a form bound to the application version, so a stale
  review fails closed. Outcomes reach the applicant live or on next
  login.
- **Trades join petitions at the Receptionist**: choosing a profession
  opens a work-petition form; the Comisar reviews and approval enrolls a
  part-time Zilier. Sworn members, suspended and fired records cannot
  petition.
- Admin `promote` now means "approve the member's filed petition"; the
  legacy direct rank-bump path is removed.

### Custom desk GUI + the army loop

- **Slotless `straja:desk` menus**: every native NPC desk and every
  `bind-desk` host renders through a purpose-built `MenuType` +
  `StrajaDeskScreen` — live titles, per-action icons, tooltips plus an
  instant info bar, «Mai multe…»/«Înapoi» pagination, and dedicated DA/NU
  confirm pages with spelled-out consequences. Clicks travel as
  `sessionId + sequence + slot` packets validated server-side; the old
  chest-item renderer is gone. `npcMenus.enabled=false` still degrades to
  the same actions as clickable chat rows, and CustomNPCs-bound surfaces
  keep the provider-native `GuiCustom`.
- **The Comandant**: a fifth physical official (spawned at the HQ anchor)
  fronts the garrison's army — Straja is now police *and* army.
- **Army units + operations** (`/straja unit` for admins): military-track
  members enlist at the Comandant; the station unit self-organizes on
  first enlistment and the first officer takes command (succession falls
  to the next officer on leave). Officers schedule drills, patrol sweeps
  and exercises; populated units without a scheduler auto-plan their next
  op on a cadence. The player loop is three clicks — sign up, report at
  muster (walk-ups count), done: the background sweep starts and
  completes operations, pays every reported participant
  `serviceBlocks` through the same progression wallet missions use,
  moves unit readiness by turnout, and keeps the last 20 results per
  unit for the history view. Leaving the unit is a confirmed action that
  also drops the player's operation sign-ups.
- Enlistment is gated server-side to active military-track members;
  scheduling to active officers of the unit, and a unit runs one open
  operation at a time. Every refusal follows the reason→remedy
  convention.
- Every desk-rendered icon now ships a real item model + texture —
  `seal_stamp`, `official_document`, `guard_uniform`, `identity_card`,
  `training_manual` and the rest no longer render as missing-texture
  placeholders.

## 0.4.0 — 2026-10-06

The Papers-Please forgery epic (#245): a server-authoritative artifact
registry, physical black-market forging, and a two-layer detection and
enforcement pipeline. All persisted stores upgrade in place; no world
migration is required over 0.3.1.

### Central artifact registry + licensing (M1, #246)

- `ArtifactRegistryStore` — schema-versioned `SavedData` covered by
  `/straja backup`; records carry serial `RC-<n>`, marking `#RC-<n>`,
  itemId, classified kind, holder, issuing inspector, `pendingUntil`,
  status
- 24h pending maturation (`artifactRegistry.pendingMaturationHours`):
  a pending mark is not yet legal — legality costs a day
- `/straja inspector register [player]` binds the held item and stamps
  `ArtifactSerial`/`ArtifactMark`; already-marked items refuse, and a
  failed mark burns the serial as REVOKED so no unbound serial exists
- INSPECTOR and TRANSPORTER licenses — authority grant/revoke (OP 3),
  audited, self-view via `/straja license`, `inspector status`,
  `transporter status`
- Sealed military crates: `sealed_military_crate` + `seal_stamp`;
  `/straja transporter seal|unseal` writes `SealBy`/`SealId`/`SealAt`,
  transporters unseal only their own
- `/straja artifact check|revoke <mark>` admin surface,
  `[artifactRegistry]` config section, `artifactRegistry.*`
  `/straja policy` overrides

### Forging engine (M2, #247)

- Physical forging verbs only — anvil strikes and smithing copies, no
  commands, no menus: a forgery kit is materials + a station
- Locked 5-tier roll N1=3 / N2=7 / N3=15 / N4=30 / N5=45 via
  `forgery.tierWeights`; malformed values fall back to the pyramid
- Anvil: `seal_stamp` + regulated item — licensed inspectors strike
  authentic pending registrations, unlicensed strikes roll on the take
- Smithing: `straja:exemplar` template ingredient (only data-carrying
  documents match — can't fake a doc class never held) + blank stock +
  `carbon_paper`; exemplar returned, only carbon consumed
- The roll happens only at the take — UI previews show unmarked copies,
  no reroll-on-refresh vector
- Forged items carry the claimed serial, the physical malformed mark,
  and the `ArtifactForgery` tier; the registry keeps `FRG-n` FORGED
  shadow records that never mature legal
- One `artifact_forge` audit record per attempt
- `/straja identity forge <player> [N1..N5]` stages forged identity
  cards for scenario testing

### Mark detection + enforcement pipeline (M3, #248)

- Gate scanners read physical marks only — a barcode scanner, not an
  archivist: `UNREGISTERED`, `FLAGGED` (malformed), `CRUDE` (absurd) →
  arrest lane; a plausible `#RC-<digits>` walks through by design
- Trained eyes add the registry cross-check: JUNIOR catches
  known-forged + far-fetched claims, VETERAN adds near-miss serials,
  EXPERT adds holder/item conflicts + retired marks
- `/straja inspect <player>` officer parity — comisar→EXPERT,
  quiz-trained/sergent+→VETERAN, on-duty→JUNIOR; duty-gated,
  proximity-bound (~8m hands-on)
- One enforcement path everywhere: targeted seizure to evidence
  (craft grid, cursor, and Curios via `DeepScanGateway.seizeAt`),
  `document_forgery`/`artifact_forgery` offense, `forgery_detected`
  audit row, idempotent system BOLO appending `falsificare`
- Every control surface scans: stage-1 inspect, stage-2 arrest,
  deny-stage, board checks, linked-gate arrivals, wrong-way repels,
  escorted camp exits

### Release pipeline

- Retry release-asset uploads over the create/upload race — follow-up
  to the 0.3.1 prerelease-rollback fix

## 0.3.1 — 2026-10-05

Patch release: tester-protocol onboarding and release-pipeline fixes over
0.3.0.

### Tester protocol onboarding

- `/straja protocol` no longer requires a `serverconfig` edit: operators
  (or the singleplayer host with cheats on) and commissioners can run it
  in-game; `protocol.enabled` remains only as the opt-in for non-op
  testers on dedicated servers
- `protocol start` auto-provisions missing LAW fixtures around the tester
  as pure store records — a DENY walk-through gate (`protocol_gate`), an
  ARREST intake lane (`protocol_intake`), a cell (`protocol_cell`), and a
  labor camp (`protocol_camp`). Provisioned worlds are left untouched
- Chapter books resolve `{gate}`/`{intake}` to the live site name and
  coordinates so the invisible bounds stay findable

### Release pipeline

- GitHub releases are created before assets upload — inline asset upload
  on a fresh release raced `uploads.github.com` and rolled the release
  back
- CurseForge game-version resolution is constrained to file-applicable
  type categories (minecraft/modloader/environment/java), fixing the
  invalid-dependency upload failure

## 0.3.0 — 2026-10-05

Targets Minecraft 1.21.1 on NeoForge 21.1.x (built against 21.1.252).
All persisted stores upgrade in place; no world migration is required
over 0.2.0.

### Law enforcement series (LAW-000 → LAW-008)

- Full native port of the law-enforcement stack off the legacy KubeJS
  layer into hexagonal application services with Gson-backed
  `SavedStores` persistence
- M2 checkpoint core: gate crossing ledger, contraband detection,
  repel/deny flows, drop-off bookkeeping
- M3 rules of the gate and M4 custody & escort: arrest, escort tethers,
  cell assignment, locker seizure
- M5 trade NPCs, M6 labor camps, M7 guard integration, M8 hardening and
  migration tooling (`/straja migrate`)

### Prisoner debt and bail

- Fine ledger with `paidAmount` + pooled `contributions[]`; anyone may
  chip in any amount, capped at the remainder, final
- Locker levy: at release, camp transfer, or bail-set, coins are
  extracted live inventory → locker chests → pending reservations,
  oldest-first, with exact-change breaking and spill-never-void
- Release gate: debt over `releaseBlockThreshold` blocks release
  (`onBlocked = CAMP|CELL`); jailer-gated, commissioner/op bypass
- `/straja debt`, `/straja debt pay`, `/straja bail`
- Written-book notices at every key moment — levy receipt,
  release-denial, transfer order, credit notice — queued for offline
  players

### State-issued bounty hunting

- Inspector+/Comisar post bounties (`/straja bounty post|list|cancel`);
  posting auto-issues a wanted-on-sight BOLO
- Civilian capture: rope binds only a downed or surrendered
  (`/straja surrender`) target; escort tether to checkpoint delivery
- Hunter payout by the state; prisoner owes 2× bail payable by anyone;
  unpaid after 24h → automatic labor-camp transfer

### Guided tester protocol

- `/straja protocol` — a nine-chapter acceptance dossier delivered as
  written books, one step at a time, covering every player and admin
  surface
- `/straja protocol actor` summons "Suspectul", a joined fake player
  (real player-list entry) that can be cuffed, arrested, roped,
  escorted, and bountied — no second human needed
- Per-tester progress persists across relog/restart; `next`/`back`/
  `skip`/`reset` recovery controls; `[protocol]` config gate (off by
  default — enable in test worlds only)

### Hardening and docs

- `GameTestChunkWatchdog`: works around a vanilla chunk-ticket race that
  could stall the GameTest batch on cold worlds
- Player and administrator quick-start guides (RO), refusal→remedy
  denial sweep, audit/command surface tightening
- Gradle 9.8.0; CI action bumps

## 0.2.0 — 2026-09-28

Targets Minecraft 1.21.1 on NeoForge 21.1.x (built against 21.1.252;
`neoforge` dependency range `[21.1.0,)`, `minecraft` `[1.21.1, 1.22)`).
No world migration is required over 0.1.0; all persisted stores upgrade
in place.

### NPC provider platform

- Provider-neutral NPC surface boundary: authored profiles project to both
  the native Straja surface and CustomNPCs through one canonical model,
  with tokenized actions bound to player, binding, action, and proximity
- CustomNPCs presentation foundation plus a persistent binding lifecycle:
  assignment revisions, durable audit intents, and recovery after
  interrupted bind, unbind, reproject, or cross-provider switch
- In-game provisioning: admin wand gated at the early-attack boundary,
  in-game NPC profile selector, and spawn/remove commands with
  provisioning audit and recovery
- Provider rollout and migration controls with per-binding audit, plan
  previews, and rollback on failure
- Role bindings onto existing foreign NPCs, plus hardened dialog trees

### CustomNPCs workflows

- Admission vertical slice: receptionist application flow feeding the
  instructor quiz, with persisted application status projection
- Armorer orders, recruiter career surface, secretary and receptionist
  civic workflows (complaints, fines, audiences)
- Jailer custody and prison workflows; archivist archive workflows
  (folders, sheets, recipients, signatures, envelopes, document issue)
- Native and CustomNPCs surfaces both render bounded forms through the
  server-authoritative form-session port

### Custody and downed domain

- Persisted downed state and custody deadlines across restarts, with
  canonical state serialization and idempotent recovery
- Single-owner lethal-event resolver; terminal second-hit damage;
  Vampirism provider boundary with its own DBNO path
- Server-owned carry transport, interruptible resuscitation, criminal
  rope and black sack visuals, bolt-cutters release
- Cuffed arrests resolve into canonical jail custody with delivery and
  revival deadlines evaluated by a dedicated deadline engine
- Confirmed give-up action for eligible downed players; bound and cuffed
  players are told why their actions are blocked
- Bici whip custody item; event-driven custody messaging; optional-mod
  safeguards for the custody visuals

### Personnel, careers, and economy

- Rank ladder realignment (Stagiar → Străjer → Sergent → Inspector +
  specializations) with rank display in chat, TAB, and nameplates
- Straja V2 personnel foundation checkpoint: career grades, promotion
  applications, evidence, and Comisar-approved reconciliation
- Self-service Meseriași trades path: civilians enroll as Ziler (part-time,
  per-trade label) at the Receptionist
- Maistru grade and full-time trades advancement: promotion requests
  submitted by the player, approved by the Comisar, employment upgraded
  to full-time on approval
- 64:1 coin ladder (Bronze/Brass/Silver/Gold), hourly salary accrual,
  secretary-gated shifts, faction capture/restore, looping patrols
- Mission templates with calculated budgets

### Items, documents, and roleplay systems

- Physical admin tools (AT-001..AT-007), permanent guard gear, armorer
  shop, and variable-length patrols
- UUID-bound identity cards plus a controlled forgery route;
  bookshelf-compatible archive papers
- §25 emergency system and Comisar admin surface behind the Secretary
- Runtime-editable YAML policy store with live apply; native roleplay
  baseline (trainer, guided setup, config GUI, free duty, factions)

### GUI and visual revamp

- Visual design contract with annotated mockups driving a four-milestone
  surface revamp: themed headers with item icons, a generated icon pack,
  panel backgrounds, and a texture pipeline
- Surface-by-surface GuiTheme revamp for CustomNPCs and a restyled
  StrajaFormScreen with an adaptive field layout budget

### Forms and wire protocol

- Unified form field bound: `MAX_FIELDS` now lives once on the form-session
  port (5 fields) instead of three divergent copies; oversize requests
  fail at construction on the server, never at client decode
- BOLO_CREATE form renders correctly (was silently rejected / crash-prone
  at five fields against a four-field cap)

### CI, release engineering, and reliability

- Evidence-gated release pipeline: `vX.Y.Z-rc.N` tags run the full gate
  set and publish a beta; matching `vX.Y.Z` tags promote the exact
  RC-tested bytes to stable across GitHub Releases, Modrinth, and
  CurseForge with Sigstore provenance and a publication ledger
- Blocking NeoForge GameTests (27 tests across two suites), dedicated-
  server dependency profiles, a declarative RCON scenario/recovery suite,
  and release-blocking server health budgets on real servers
- Advisory real-client UI suite (MC Pilot + Xvfb) covering forms, custody,
  physical items, and reconnect delivery; CustomNPCs client UI suite
- Chunked NBT persistence for oversized JSON stores (fixes silent save
  failures past the 64 KiB string limit)
- Dozens of CI hardening fixes: scenario click-path alignment, client
  relaunch retries, log capture, token/chat-wait races, sequential
  GameTest servers on constrained runners

### Fixes and hardening

- CustomNPCs interaction listener registration and native GUI client
  compatibility fixes
- V2 GameTests run through the real commissioner bootstrap
- CustomNPCs surfaces no longer overlap labels, tooltips, or submit areas
- Training manual no longer opens incorrectly on real clients
- Gradle wrapper 9.7.1, ModDev 2.0.147, Minotaur 2.10.0, setup-node 7.0.0,
  NeoForge 21.1.248 → 21.1.252

## 0.1.0 — Initial release

Server-side NeoForge implementation of the Straja police system, replacing the
legacy KubeJS runtime:

- Recruitment lifecycle (invite, quiz, ranks, resignation, rejoin)
- Duty engine: patrols, checkpoints, configurable timers, service leases,
  equipment issue/reclaim with serials
- Physical coin economy with receipt-scoped idempotent payouts; coin item IDs
  configurable under `[economy]` (defaults: Ady's Decorations)
- Missions with drafts, rewards, retention pruning
- Fines, appeals, recovery tasks and arrest bounties (alive/death multipliers,
  daily caps)
- Cuffs, restraints, downed state, custody and prison sentences
- Rooms, waitlists, complaints, archive documents
- Envelope-based mail delivery, native NPCs, KubeJS world migration
- 162 unit tests plus RCON-driven live-server scenario (`tools/scenario.sh`)
