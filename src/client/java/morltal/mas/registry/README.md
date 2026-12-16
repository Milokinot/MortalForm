# `morltal.mas.registry`

Track identity. Codes, descriptors, lookup.

**Belongs here**

- `MusicCode` — `MAS-<CTX>-<NNNN>`. Assigned once, **never reused**, sortable as a
  plain string with no locale awareness.
- `TrackDescriptor` — the JSON sidecar: code, title, length, loop, fades, volume,
  priority, weight, conditions.
- Loading descriptors from `assets/mortal-form/mas/tracks/*.json`.
- Content hashing, to detect a swapped file behind an unchanged code. The hash is a
  guard, not the identity.

**Does not belong here**

- Selection logic — `selector/`.
- Importing new tracks — `putter/`.

**Rule:** never derive identity from a filename or load order. Those change; codes
must not.
