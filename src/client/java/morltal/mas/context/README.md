# `morltal.mas.context`

Sampling the world, and deriving a situation from it.

**Belongs here**

- `MasContext` — the immutable snapshot (tick, time, weather, biome, dimension, y,
  light, speed, situation, health fraction).
- The sampler: fixed 20-tick cadence, plus immediate resample on biome/weather/
  dimension change and on damage.
- `Situation` derivation — combat, mining, sleeping, village, boss, menu, idle.

**Does not belong here**

- Choosing music. That is `selector/`.
- Reading anything that requires a server round-trip. If a signal needs the network,
  MAS does not use it.

**Rule:** this is the only place in MAS allowed to hold mutable per-frame state.
