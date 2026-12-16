# `morltal.being.core`

Bootstrap and cross-cutting policy.

**Belongs here**

- Mod config load/save.
- The MFK (Milo's Key) gate — one boolean, validated once, consulted at startup.
- Shared constants: mod id, asset namespace, default tier ceiling.

**Does not belong here**

- Rendering. Nothing in `src/main` may reference the renderer.
- Layer logic — that is `morltal.being.layer`.
- Anything that only makes sense on a dedicated server.
