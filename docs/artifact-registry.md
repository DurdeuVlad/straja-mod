# The central artifact registry

The registry is the source of truth for regulated items: weapons, official
documents and other goods that carry a Straja serial mark. Registering an item
writes the mark into its data (`ArtifactSerial`, and `ArtifactMark` =
`#RC-<n>`). The server's registry keeps the holder (by UUID), the issuer, the
time and any revocation. Renaming or copying the item changes none of that: what
counts is the serial in the item compared with the record in the registry.

## Marks and the waiting time

A newly registered item gets the next free serial, `<prefix><number>`. The
prefix is `RC-` by default, so `RC-1`, `RC-2` and so on. Registered does not
mean legal at once: the item is `pending` for `pendingMaturationHours` (24 real
hours by default), and until then checks treat it as illegal. Being legal costs
a day, and that is the pressure that keeps a black market alive.

After that the item is `active`. Revoking makes it illegal for good, but the
record stays, with the reason.

## Licenses

- **Inspector**: may register and strike authentic marks, with
  `/straja inspector register` or with a seal stamp on an anvil (see
  [forgery.md](forgery.md)).
- **Transporter**: may seal military crates. A licensed transporter with a
  sealed crate has a legal way through checkpoints.

An authority (the Commissioner or an operator, level 3) manages them:

```text
/straja inspector grant|revoke <player>
/straja transporter grant|revoke <player>
/straja inspector list | /straja transporter list
```

Any player can see their own licenses with `/straja license`,
`/straja inspector status` or `/straja transporter status`.

## Registering and checking

```text
/straja inspector register [player]   a licensed inspector (or an authority)
                                      registers the item in their hand and marks
                                      it, for themselves or for the named player
/straja artifact check <mark>         what the registry knows about a mark
                                      (authority, level 3)
/straja artifact revoke <mark>        revokes it (authority)
```

`register` refuses an item that already carries a mark. If marking the item
fails, the registration is revoked by itself, so the registry never claims a
mark that no item carries. Comparing item and registry is the lie detector the
whole forgery economy rests on: the item claims one thing, the registry knows
another.

## Sealing crates

```text
/straja transporter seal      seals the military crate in your hand
/straja transporter unseal    opens your own crate (an authority: any crate)
```

The seal is data on the item (`SealBy`, `SealName`, `SealId`, `SealAt`), not a
separate item. A transporter cannot open a crate someone else sealed.

## Configuration

```toml
[artifactRegistry]
    enabled = true
    pendingMaturationHours = 24
    serialPrefix = "RC-"
    regulatedItemIds = []   # item ids that count as regulated weapons
```

`regulatedItemIds` decides whether an item is registered as `weapon`,
`document` or `other`. Straja's own documents are recognized by themselves.

## Audit

Every license granted or revoked, every registration, revocation and seal is in
the audit log. [Forgery](forgery.md) builds on this registry: a fake carries a
malformed mark or a serial that is not here, and a check compares the two.
