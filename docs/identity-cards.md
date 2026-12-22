# ID cards

An ID card is a physical item that does not stack, but the item is not the
source of truth. It only carries the number of the card (`ID-n`). The server's
register keeps the holder (by UUID), who issued it, how long it is valid and
whether it was revoked. Renaming or copying the item changes none of that.

## Normal use

At the Receptionist:

- **Get my ID card** issues a card if the player is online and within 6 blocks
  of the configured `receptionist` location.
- **Check my ID cards** lists the player's own cards. The holder can also check
  a card by holding it and using it.

The Commissioner or an operator can use:

```text
/straja identity list
/straja identity issue <player>
/straja identity forge <player>
/straja identity revoke <ID-n> <reason>
```

The Commissioner, operators and guards on duty can check any card. An expired
card is not accepted. A revoked card stays revoked, and the reason is kept in
the audit log.

`forge` is there on purpose, as a roleplay tool for an authority. The forged
card works as a prop, but an authority who checks it may notice something about
the seal, the lamination, the ink or the texture.

## Configuration

```toml
[identityCards]
enabled = true
validityDays = 30
```

The end date is set when the card is issued. If the holder's inventory is full,
nothing is issued, no record is made and no number is used up.
