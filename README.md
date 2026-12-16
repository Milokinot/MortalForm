# Mortal Form

Fabric mod, Minecraft 1.21.10, Java 21 bytecode. Version **0.0.1 Alpha**.

The jar built here is the development build consumed by MortalFormLauncher.

Two systems ship in this jar:

- **MF** — a layered body: gender, skin-derived chest geometry, and garments built from a folder
  tree of 64x64 PNGs. Editable with the `J` panel.
- **MAS** — context-aware music selection (Milo Audio System).

Read `../../docs/ARCHITECTURE.md` before touching packages. The short version:

| Package | Source set | Job |
| --- | --- | --- |
| `morltal.being` | `src/main` | MF core: layer model, folder tree, UV adder, chest arithmetic, sync, compat |
| `morltal.being.client` | `src/client` | MF rendering, chest atlas, customization panel |
| `morltal.mas` | `src/client` | Audio engine, context, selection |

`src/main` must never import from `src/client`. Loom's `splitEnvironmentSourceSets()`
makes that a build error, which is the point.

## Setup

Standard Fabric + Loom project. See the
[Fabric documentation](https://docs.fabricmc.net/develop/getting-started/creating-a-project)
for your IDE.

```bash
./gradlew build      # jar in build/libs/
./gradlew runClient  # dev client, boots straight into the "New World" save
```

The dev client is capped at a 1 GB heap by default because Loom's own default does not fit an
8 GB machine once Metaspace and the JIT are counted. Override it when you have the headroom:

```bash
./gradlew runClient -Pmfmegabytes=2048
```

## Where the textures live

There is no manifest. The folder tree is the data, and there are two spellings of it:

```
config/mortal-form/Layers/          ← the one you edit
{0} Macho/[0] Genetic/(2) Sombreamento/sombreamento_1.png

assets/mortal-form/layers/         ← the one the game can load
male/000000-genetic/000002-sombreamento/sombreamento_1.png
```

`{gender}` filters which body sees the rest, `[category]` decides body versus clothing, each
`(sub-layer)` is one texture slot and may nest, and every PNG in a folder is an alternative
variant of that slot. Bracketed numbers are draw order, and must be powers of two.

The human spelling cannot live under `assets/`: a `ResourceLocation` allows only lowercase
letters, digits, `_`, `-`, `.` and `/`, so braces, brackets, spaces and accents are rejected by
Minecraft before any mod code runs.

Every layer is 64x64. Off-size files are reported and skipped, never resampled. Full rules:
`docs/MF-TEXTURE-LAYERS.md`.

```
src/main/resources/assets/mortal-form/
├─ icon.png
├─ layers/                     normalized layer pack (optional; config overrides it)
├─ mas/tracks/                 track descriptors: mas-<ctx>-<nnnn>.json
└─ sounds/mas/tracks/          audio: mas-<ctx>-<nnnn>.ogg
```

The `sounds/mas/tracks/` path is fixed by Minecraft's sound finder — see `docs/MAS.md § 5a`.
**Every path under `assets/` must be lowercase**; Minecraft's resource pack drops files with
capitals in the path. The music code itself (`MAS-CAV-0001`) stays uppercase inside the JSON.

## The chest layer

Five sliders in the `J` panel, all clamped rather than rejected: `size`, `separation`, `height`,
`depth`, `cleavage`. `BreastGeometry` turns them into two boxes in player-model pixels, and the
texture comes from the player's own skin through `UvAtlas.bake` — the UV texture adder, which
copies skin rectangles into the model's own UV rectangles because a model's UVs are baked into
its vertices and cannot be remapped per frame.

It is drawn only on the slim (3-pixel arm) body, because female forces that model. The saved
shape applies to the local player; everyone else gets the default until a sync packet exists.

If it does not appear, the log says why, once per change:

```
Chest layer paused for entity 13 (NOT_SLIM): model=WIDE skin=...
Chest layer paused for entity 70 (NO_TEXTURE): ... attempt 3/40
Chest layer drawn for entity 70: Box[...] shape=BreastShape[size=1.0, ...]
```

## Tests

`./gradlew test` runs 198 unit tests over the pure-Java core (layer model, folder tree, UV
adder, chest geometry and spring, MAS selection, playback state machine, permission seeds,
JSON parsing). No Minecraft client needed — they cover only classes with zero Minecraft
imports, which is also why the render path is verified by running the game rather than by a
test.

## Music permissions (MAS)

Who may play where lives in `config/mortal-form/mas-seeds.json`. Each location carries a
seed — one `1` (may play) or `0` (may not) per track, in the order listed by `"tracks"`:

```json
{ "name": "game_start", "when": { "inWorld": true, "worldTicks": { "max": 600 } }, "seed": "111" }
```

Rows are checked top to bottom and the first matching `when` applies. Stock rows include
`main_menu`, `game_start`, `sleeping`, `combat`, `in_game_menu`, `mining`, `cave`, `storm`,
`rain`, `underwater`, `night`, `day`, and `default`. The file is created on first launch with
every bit set to `1`; a generated `mas-seeds.txt` beside it lists the bit order and keys.
Full reference: `docs/MAS.md § 4a`.

What is built vs. planned: `docs/STATUS.md`.

## Template leftovers

`ExampleMixin` and `ExampleClientMixin` are the original template smoke tests. They inject an
empty method body into `MinecraftServer.loadWorld` and `MinecraftClient.run`, which proves both
mixin configs load and does nothing else. `AbstractClientPlayerEntityMixin` is the real one.
Delete the examples together with their entries in `mortal-form.mixins.json` /
`mortal-form.client.mixins.json` when you want the two files gone.

## License

**All rights reserved (ARR).** See [`LICENSE`](LICENSE). No permission is granted to use,
copy, modify, publish, distribute, sublicense or sell the source, assets, audio or
documentation without prior written permission from the copyright holder.
