# `morltal.being.layer`

The layer model. Data and rules only — no drawing.

**Belongs here**

- `LayerTier` — the power-of-two resolution enum (`OFF, X2 … X128`) and its bitmask.
- `LayerKey` — category + id + path, the stable identity of a layer.
- `LayerDef` — a layer descriptor: category, tier range, `order`, parent, variants.
- `LayerStack` — the resolved ordered list for one entity, plus its hash.
- The registry that loads descriptors from `assets/mortal-form/layers/`.

**Does not belong here**

- Texture bytes, GL, or anything from `net.minecraft.client`.
- Network transport — that is `morltal.being.sync`.

Spec: `docs/MF-TEXTURE-LAYERS.md` at the repository root.
