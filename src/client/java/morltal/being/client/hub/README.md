# `morltal.being.client.hub`

The user-facing screens. Right now that is the customization panel
(`CustomizationScreen`, opened with **J**), which is the first slice of the texture hub:
gender, the chest layer, and the clothes the current body can wear.

**Belongs here**

- Screens and their widgets.
- Reading the current state from `CustomizationStore` and writing changes straight back —
  there is no Apply step, the renderer reads the store every frame.
- Listing only the clothes the current gender can wear. Ask `GenderFilter`; never
  hardcode a garment list. Add `clothes/female/skirt/` to the pack and it appears here.

**Does not belong here**

- Compositing. Ask `render/`.
- Skin and model layout. `render/SkinLayouts` owns the wide/slim decision.
- Owning selection state across sessions. `custom/CustomizationStore` persists it in
  `config/mortal-form-client.json`.

**Rule:** a client-only screen. It never assumes it can change state on the server and
have it stick. Per-entity customization still needs the sync payloads described in
`docs/ARCHITECTURE.md`.
