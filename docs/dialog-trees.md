# NPC dialog trees

NPCs are brokers, not security principals. Every clickable action is a short-
lived, player-bound token and is revalidated by the target use case.

```text
Reception
├─ applying, rules, status
├─ papers, fines, room, native faction
└─ incidents and complaints

Instructor
├─ admission exam
├─ training and progress
└─ promotion petition

Secretary
├─ missions, order book, incidents and BOLOs
├─ duty and roster
├─ personnel file and active campaigns
└─ the Commissioner's desk, only for whom central authorization allows

Archive
├─ case files and evidence
└─ the player's own documents

Armorer
├─ equipment offers
└─ equipment register
```

Forms carry only bounded input. Identity, status, authorization, document
validity, quota, and currency remain server-side records.
