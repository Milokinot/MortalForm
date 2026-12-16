# `morltal.being.custom`

The small part of MF that is about the person rather than the pixels.

| Class | Job |
| --- | --- |
| `Gender` | `MALE` = wide model / 4-pixel arms, `FEMALE` = slim model / 3-pixel arms. Also supplies the path tag used by clothes descriptors. |
| `GenderFilter` | Which clothes a gender may wear, by path convention: `male/…`, `female/…`, everything else unisex. |

**Why a path convention instead of a schema field**

A clothes descriptor already has a path. Adding `"gender": "male"` would mean two sources
of truth that can disagree — a file at `clothes/female/dress.json` declaring `"gender":
"male"` is a bug nobody would catch until it rendered. The path is the name; the name is
the rule.

**What this package deliberately does not do**

It does not know about rendering, models, textures or the config file. It answers one
question — "may this gender wear this layer?" — and the client renderer asks it. That is
what keeps it unit-testable without Minecraft.
