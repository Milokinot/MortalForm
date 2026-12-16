# `morltal.being.compat`

Soft integrations, one subpackage per upstream mod. Everything here is optional and
must no-op cleanly when the target mod is absent.

Planned subpackages:

| Subpackage | Target | Mod id |
| --- | --- | --- |
| `mca/` | Minecraft Comes Alive Reborn | `mca` |
| `wfg/` | Wild Fire Gender Mod | `female_gender_mod` |
| `skinlayers/` | 3D Skin Layers | `skinlayers3d` |

**Rules**

1. Gate every entry point on `FabricLoader.isModLoaded(...)`. Never let a missing mod
   throw during init.
2. Talk to their public API and documented data formats only.
3. **No copied code.** See `docs/BASES.md` — two of the three are copyleft and the
   third forbids reuse.
4. Never make MF *require* one of these. MF must boot and render with none installed.
