# `morltal.mas.selector`

Turning a context snapshot into one chosen track, then into one playing track.

**Belongs here**

- Hard filter: every present condition satisfied, else disqualified.
- Scoring: `priority` → `weight` → recency bonus. Ties break on code ascending, so
  selection is deterministic and reproducible when debugging.
- Anti-repeat: history of the last `N` codes (default 8) plus a per-code cooldown.
- Transitions: fade out, randomized gap, fade in. Priority jump ≥ 20 preempts
  immediately.

**Does not belong here**

- Reading the world. Take a `MasContext` and return a decision.
- Playing audio. That is the audio core.
- Descriptor parsing — that is `registry/`.

**Rule:** filter and score must not allocate on the hot path. They run on every
candidate, once per second.
