# `morltal.being.sync`

Server → client payloads. Identifiers and integers, never texture bytes.

**Belongs here**

- Payload records and their codecs: layer state, variant picks, tier ceiling.
- The server-side attachment holding per-entity layer state.
- Change detection — only send when the `layerSetHash` actually moved.

**Does not belong here**

- Rendering. The payload is data; the client decides what to do with it.
- Music. MAS is client-only and sends nothing.

Design note: the whole point of this package is to keep the wire quiet. If a payload
fires every tick for an unchanged entity, the implementation is wrong.
