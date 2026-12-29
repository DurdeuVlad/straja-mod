# Admin quick start

From the jar to **"The installation works - ready for players."** The steps
follow the checklist that `/straja setup` prints, so if a line is marked ✗ in
the game, the fix is here.

## 1. Install

- **Minecraft** 1.21.1, **NeoForge** 21.1.x, **Java** 21.
- Put `straja-<version>.jar` in `mods/` on the server **and on every client**.
- No other mod is required.
- Optional: [Envelope](https://www.curseforge.com/minecraft/mc-mods/envelope)
  0.6.2 or newer. With it, official mail arrives in its mailboxes. Without it,
  Straja keeps a queue and hands letters to the player.

Settings are in `config/straja-server.toml`. Start the server once to create it.
Only the Discord webhook link lives elsewhere: `discordWebhookUrl` in
`config/straja-common.toml`, which stays on the server.

**Language.** Desks, forms and items show in the language of each player's game,
English or Romanian today. Chat announcements, books and records are read by
everyone, so they use the server's language, English unless you change it:

```toml
[general]
language = "en_us"      # or "ro_ro", or a language you add yourself
playerLanguage = true   # false: everyone sees the server's language
```

You can add a language or reword a message with one file, without a new version
of the mod: see [translating.md](translating.md).

**Coins.** Straja has its own bronze, brass, silver and gold coins, each worth
64 of the one before. To pay in another mod's coins or in vanilla items, set
`bronzeCoin`, `brassCoin`, `silverCoin` and `goldCoin` under `[economy]`. If an
item you set does not exist, Straja falls back to its own coin.

**Being knocked out.** By default only hits by players and Straja NPCs knock a
player out. Falls, mobs and lava kill as usual, and `/kill` always kills. See
`enabled` and `onlyFromPeople` under `[downed]`.

## 2. The Commissioner

```
/straja setup commissioner <player>
```

An operator (level 4) names the Commissioner. It works at once and survives
restarts. Run it again to move the office to someone else. For an offline
player, use the UUID: names can be faked on offline-mode servers, so they are
refused.

You can also pin the Commissioner in the config, either with
`/straja commissioner select <online player>` or by hand:

```toml
[identity]
commissionerName = "your_name"
commissionerUuid = "your-uuid"
```

An appointment made in the game wins over the pin. `environment` is `local` by
default. If you change it to `staging` or `production`, the server refuses to
start without a Commissioner, so appoint one first.

## 3. The `/straja setup` checklist (operator level 4)

`/straja setup` shows what is done and the single next step.

1. **Commissioner.** See above.
2. **Locations.** Stand where the station should be and run
   `/straja setup here`. It places all of them there, and the officials will
   stand around that spot. Move one with
   `/straja set-location <name>`.
3. **Patrol checkpoints.** `/straja setup patrol` lays a ring around you. Adjust
   it with `/straja set-checkpoint <id>` and `/straja checkpoint add` or `/straja checkpoint remove <id>`.
4. **NPCs.** `/straja setup npcs` spawns the officials that are missing. The
   Jailer stands next to the `prisonRelease` location. Move
   them, or turn another mod's NPC into one, with the NPC Wand.
5. **Cells.** Build a closed room with one door; iron bars and glass count as
   walls. Click two opposite corners with the Prison Marker, from inside or
   outside.
6. **Economy.** The configured coins exist.
7. **Stations.** Every station has a valid fallback.

`/straja setup tools` gives you the NPC Wand, Patrol Wand, Survey Rod, NPC
Cloner and markers. They only work for the Commissioner and operators.

When you are done, run `/straja setup verify`. It changes nothing and tells you
whether the server is ready for players.

## 4. Missions that count by themselves

Put a goal in square brackets anywhere in the text of a mission:

| Goal | Meaning |
|---|---|
| `[kill zombie 10]` | kill 10 zombies |
| `[kill mymod:troll 3]` | kill 3 of another mod's mob |
| `[fetch bread 32]` | bring 32 bread |
| `[player Name 1]` | defeat that player once |

Straja counts the progress and shows it to the player.

**Mission board.** Run `/straja mission board`, then right-click a chest. An
officer then writes and seals an Order Book and right-clicks the board with it
to post every remaining copy. Straja members right-click the board, or use
`/straja board` within 8 blocks, to take an order and turn it in. The pay arrives as soon as the
goal is met. Orders nobody takes expire after 7 days and their budget is freed.

**Deposit chest.** Run `/straja mission deposit`, then right-click a chest. What a
player leaves in it counts toward their fetch missions.

Do the same on that chest again to remove a board or deposit.

## 5. Payroll

```
/straja payroll rank add <rank> <brass per hour>
/straja payroll rank set <rank> <brass per hour>
/straja payroll rank del <rank>
/straja payroll member add <player> <rank>
/straja payroll member del <player>
/straja payroll members | payday | ledger
/straja payroll pay <player> <amount>
```

Use it to pay anyone, not only guards: a judge, a mayor, a builder. Guards earn
while on duty. Everybody else on the payroll earns while online and active.
Members collect with `/strajasalary claim`.

## 6. Letters

```
/straja letter send <player> <template>
/straja letter templates | queue
/straja letter cancel <id>
```

The templates are `summons`, `project`, `request`, `questioning` and `order`.
Use `held` to send the item in your hand. A letter waits until the player is
online and has a free slot. If you cancel a parcel, you get the item back.

## 7. Trader desks

Players sell the goods you list. The goods go into linked chests and the seller
is paid in coins, or in labour credit if they are a prisoner.

```
/straja desk create <id> <npc name or uuid>
/straja desk add-chest <id>                    then right-click the chests in order
/straja desk set-price <id> <mod:item> <bronze>   0 removes the item
/straja desk labor <id> on|off                 pay prisoners in labour credit
/straja desk quartermaster <camp> <id> <price>
/straja desk ledger <id> [seller]
/straja desk list | /straja desk remove <id>
```

Players sell with `/straja desk sell <id> [item] [amount]` next to the desk. If
the chests are full, the sale is refused and nobody loses anything.

## 8. Labour camps

Prisoners mine, sell at the camp desk and are freed when their labour account
reaches the price of freedom.

```
/straja camp register <id> <name> <minX,minY,minZ> <maxX,maxY,maxZ>
/straja camp spawn <id> intake|release|dormitory
/straja camp link-exit <id> <checkpoint>
/straja camp link-desk <id> <desk>
/straja camp set-freedom-price <id> flat 1g 32s
/straja camp set-freedom-price <id> fines_multiplier <x>
/straja checkpoint arrestdest <site> CAMP:<id>
/straja camp transfer <player> <id>
/straja camp status [player] | list | unregister <id>
```

Do it in this order: register the camp, set its spawns, create the exit
checkpoint, link the exit, then link the desk. A prisoner who leaves without an
escort becomes a wanted fugitive. One who dies wakes up in the dormitory. The
Commissioner can release anyone at any time.

## 9. Bounties and wanted players

Officers (Lieutenant and above) and the Commissioner can post a bounty:

```
/straja bounty post <player> <amount> [reason]
/straja bounty cancel <name or id>
/straja bounty list
```

- The amount is in bronze, between `minAmount` and `maxAmount` under `[bounty]`.
  A bounty lasts 7 days by default. A target with no criminal record needs a
  reason.
- The target becomes wanted. Guard NPCs attack wanted players on sight, but
  never one who is cuffed and escorted, or already a prisoner.
- Anyone can catch the target with a Rope once they are knocked out or have
  surrendered (`/straja surrender`), then bring them to an arrest checkpoint.
- The hunter is paid. The prisoner gets bail of twice the bounty, which anyone
  can pay with `/straja bail <player>`. After `bailWindowHours` they go to the camp.
- You cannot collect a bounty you posted.

## 10. Prisoners' debts

```
/straja debt <player>
/straja debt pay <player> [amount]
/straja bail <player> [amount]
```

```toml
[debt]
enabled = true
releaseBlockThreshold = 0   # a larger debt blocks release
onBlocked = "CAMP"          # CAMP: move to the labour camp. CELL: stay in the cell
```

A prisoner's coins are taken from their pockets, then from their personal
locker, and applied to their fines, oldest first. They get a written notice each
time. The Commissioner and operators can release a prisoner despite a debt.

## 11. Your first player

A new player goes to the Receptionist, chooses **Apply to join** and, once you
accept, takes the exam at the Instructor: 6 questions, 5 to pass. Tradesmen send
a job request at the Receptionist. Promotions are requested at the Secretary.
You decide each one after reading it.

Share the [player quick start](player-quickstart.md) with your players.

## 12. Giving a build to a tester

A tester only needs operator rights. `/straja protocol start` builds the test
gate, cell and camp it needs around them, then guides them through every feature
with written books. Progress survives a relog. The `protocol_*` places stay
afterwards and can be deleted by hand.

To let testers without operator rights use it, set `protocol.enabled = true` in
`config/straja-server.toml`. Do this on a test world only: the protocol hands
out officer rank and spawns a fake suspect.
