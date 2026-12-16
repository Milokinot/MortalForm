# `morltal.mas` — Milo Audio System

Context-aware music. **Client-only.** No packets, no server cost.

```
context snapshot ──▶ hard filter ──▶ score ──▶ anti-repeat ──▶ transition ──▶ play
   (every 20 ticks)    (eligible)    (rank)     (history)      (fade/gap)
```

**Subpackages**

| Package | Job |
| --- | --- |
| `context/` | Sample the world: tick, time, weather, biome, speed, derived situation. |
| `registry/` | Track descriptors and music codes (`MAS-<CTX>-<NNNN>`), reload listener. |
| `audio/` | `MasSoundInstance` — the SoundManager handle. Volume comes from the controller. |
| `putter/` | Import tracks: scan, validate, assign codes, write descriptors. |
| `bps/` | **Empty on purpose.** The spec does not define BPS yet. |

Top-level classes in this package are pure Java and unit-tested: `MusicCode`,
`MusicContext`, `MasContext`, `TrackConditions`, `IntRange`, `DoubleRange`,
`TrackDescriptor`, `SelectionHistory`, `Selector`, `PlaybackController`.

**Rules**

1. Sample context once per second, not per tick, plus on discrete events.
2. Never hard-cut a track. Fade out, gap, fade in — except for high-priority preemption.
3. Suppress vanilla music only while active, and restore it on toggle without a restart.
4. Gated by MFK. A failed gate turns MAS off quietly; it never throws.

Spec: `docs/MAS.md` at the repository root.
