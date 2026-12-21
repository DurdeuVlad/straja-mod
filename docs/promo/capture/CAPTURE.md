# Straja promo capture (2026-12-21)

Real in-game screenshots for the CurseForge gallery, taken in the NeoForge 1.21.1
dev client (`gradlew runClient`, English client, 1920x1080, GUI scale 3) with
Ady's Decorations 1.0.7.2 coins. Raw shots are in `raw/`; the gallery cards in
`../out/` are rendered from them by `../src/build.py`.

Not captured, and why:
- Secretary desk, mission templates, Comisar desk: opening the Secretary desk
  disconnected the client (`desk lore lines out of bounds: 7`). Fixed in PR #301.
- Patrol NPC arrest: patrol NPCs only chase players with a BOLO or fugitive
  status, and posting a bounty did not give one.
- Downed state: baton hits did no damage to the protocol suspect.

Bugs seen during the capture:
1. Secretary desk disconnects every client (PR #301).
2. 17 item textures are flat placeholder squares: baton, cuffs, cuff_key, rope,
   head_sack, fine_book, fine_notice, mission_carnet, order_book, keychain,
   crowbar, bolt_cutters, archive_stamp, archive_document, archive_folder,
   carbon_paper, official_envelope.
3. Config screen shows raw `straja.configuration.*` keys; identity is listed twice.
4. English text in the Romanian game: Submit/Cancel on forms, cuff/sack/rope
   refusals, protocol messages, "The bounty board is empty", the remedy line
   "Reopen the NPC menu and retry" on item use, untranslated key
   `straja.inspect.call`.
5. One right-click with cuffs, sack or rope fires 3 or 4 times.
6. Desk intro text cut mid-sentence; Armorer labels cut; "V2" in labels; raw
   item ids in Armorer offers; raw sentence status and long id.
7. Wanted poster head covers the name and reward; typo "ciclhează".
8. "+1 monede" should be "+1 monedă"; exam form title "Straja" without ă.
9. Members still see "Depune cererea" on the Receptionist desk.
10. `setup patrol` can put checkpoints inside walls.
11. Protocol suspect vanishes on rejoin, needs `protocol actor` twice, spawns
    in creative mode and inside a cell.
12. `guard_uniform` is a plain item that cannot be worn.
13. Iron-bar cells cannot be registered; `setup npcs` NPCs have no names, face
    south, cannot be turned and land 1 block off.
14. The Archivist has no default location.
