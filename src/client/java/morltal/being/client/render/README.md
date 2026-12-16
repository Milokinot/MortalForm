# `morltal.being.client.render`

The compositor. Where a layer stack becomes pixels and then a texture.

**Pipeline**

```
layers/**/*.json ──LayerPackLoader──▶ LayerRegistry
                                          │
entity stack ──LayerStack.resolve(tier)──▶ DrawOp[]
                                          │
               LayerCompositor.compose ───┴──▶ Composite (ARGB)
                     ▲
                     │ pixels
            ResourcePixelSource (PNG → PixelData)
                                          │
                     LayerTextureService ─┴──▶ Identifier  (cached per CompositeKey)
```

| Class | Job |
| --- | --- |
| `LayerPackLoader` | Resource-reload listener. Builds the registry, skips bad files, logs them. |
| `ResourcePixelSource` | Identifier → PNG → ARGB `PixelData`. Caches absent textures too. |
| `LayerTextureService` | Composite → `NativeImageBackedTexture` → `TextureManager`. LRU-bounded, releases on eviction. |

**Rules**

- One texture per distinct `(stack hash, ceiling)`. Twenty villagers in the same stack share
  one upload.
- Composite on miss only. An off-screen or unchanged entity costs nothing.
- Eviction destroys the texture. A cache that leaks native memory is worse than no cache.
- Nearest-neighbour when fitting a lower tier to the canvas. Never bilinear.

**Open decision — this package has no caller yet**

`LayerTextureService` returns an `Identifier`, and nothing binds it to a model. That is
deliberate. There are two viable integrations and they are not interchangeable:

1. **Replace `SkinTextures`.** Cheap, but the composite must then be a *complete* skin.
   Overlay-style layers would render the player invisible outside their opaque pixels.
2. **Feature renderer with per-bodypart UVs.** Supports true overlays, but is a lot more
   work and has to track the model's parts.

Pick one before writing the hook. Everything downstream depends on the answer.
