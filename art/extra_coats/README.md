# Squirrel, sea otter and capybara coat palettes

These Pixel Studio palette blocks extend the approved hand-typed skins. They share the original grids, rigs, eyes and UV layouts. The game selects a stable form from the entity UUID through `ExtraCoats.variant`, used by both the renderer and the collection. `RareCoat.present` takes priority at 1 in 1,000. The remaining animals use approximately 70% base, 15% warm and 15% pale. The shiny key selects a natural coat without any glow or particles. These are gameplay weights.

| Entity | Original art | Warm | Pale | Shiny | Round 1 art hash |
|---|---|---|---|---|---|
| squirrel | art/squirrel | Dark walnut | Wheat buff | White cream | a5b1db4b |
| sea_otter | art/sea_otter | Chestnut | Fawn | Silver over charcoal | f7c9d58c |
| capybara | art/0.50.0/capybara | Mahogany | Ash brown | Flax blond | be3608f9 |

The woodland, marine and marsh palettes follow the existing design notes in `design/gold-pass/squirrel-detail.md`, `design/gold-pass/sea_otter-detail.md` and `design/large-fauna-2/capybara.md` in the design repository. Colour references include [squirrel fur variation](https://www.wildlifeonline.me.uk/animals/article/squirrel-fur-colour-characteristics), [Alaska's sea otter profile](https://www.adfg.alaska.gov/index.cfm?adfg=seaotter.main) and [San Diego Zoo Wildlife Alliance's capybara fact sheet](https://ielc.libguides.com/sdzg/factsheets/capybaras/characteristics). The rare palettes emphasize the ends of those colour ranges for readability.

## Rebuild the additional skins

1. Copy each original `<entity>.art` and its `<entity>.model.json` into a separate scratch folder. Append the matching `.palette` file to that copy after a blank line, using UTF-8 and LF line endings.
2. Run `python <pixel-studio>/scripts/assemble.py <entity>.art --out skins` there. The three variant keys are `warm`, `pale` and `shiny`. Use `<entity>.<key>.png` for adults, `squirrel.kit_<key>.png` for kits and `sea_otter.pup_<key>.png` for pups. The capybara uses one skin at both ages.
3. The sea otter's runtime atlas adds separate accessories outside the coat UVs. Copy these three RGBA rectangles at identical positions from the original corresponding adult or pup PNG. Coordinates are zero-based and the dimensions are in texels.

| Accessory | x | y | Width | Height |
|---|---:|---:|---:|---:|
| Stone | 116 | 27 | 10 | 3 |
| Prey | 58 | 31 | 51 | 10 |
| Kelp | 0 | 41 | 39 | 11 |

4. Use the packaged base stem with `_<key>.png` under `textures/entity/`. The juvenile stems are `squirrel_baby` and `sea_otter_pup`. Keep the original PNGs unchanged. Run `ExtraCoatsTests` and `ExtraCoatTextureTests` to check form selection, age changes, skin layout, painted eyes and all 500 visible accessory texels on each otter skin.
