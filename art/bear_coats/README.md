# Bear coat palettes

The adults and cubs share the same named palettes. Each sleep palette changes only the original eye and lid symbols. Base skins and rare appearances keep their own textures.

| Skin stem | Original art directory | Coat 1 | Coat 2 |
| --- | --- | --- | --- |
| brown_bear | 0.15.0 | blond | chocolate |
| brown_bear_cub | 0.23.0 | blond | chocolate |
| black_bear | 0.24.0 | cinnamon | slate |
| black_bear_cub | 0.24.0 | cinnamon | slate |

## Rebuild

1. In a scratch directory copy each `art/<version>/<stem>/<stem>.art` with its model JSON. Append the species' `brown_bear.palette` or `black_bear.palette` on a new line in the copy. Keep UTF-8 with LF line endings.
2. From that directory run `python <pixel-studio>/scripts/assemble.py <stem>.art --out skins`. The four extra files per stem have names such as `brown_bear_cub.blond.png` and `brown_bear_cub.blond_sleep.png`.
3. Restore the carried salmon by copying the rectangle from `src/main/resources/assets/realistic_worldgen/textures/entity/<stem>[_sleep].png` to the identical position in each new skin. Preserve the RGBA values at full scale. For adults copy 22 × 12 at (0, 116). For cubs copy 16 × 8 at (0, 48).
4. Save the new files as `<stem>_<1 or 2>[_sleep].png` under the entity texture directory, e.g. `brown_bear_cub_1_sleep.png`. Check that alpha and the set of pixels changed by sleep match the base pair exactly.

## Rare bear coats

The cream black bear and silver-tipped brown bear use the same one-in-1,000 UUID rule as the field guide. The rare palette files replace the base and sleep palette sections in each original art file. Reassemble with the four sets of original face grids and restore the salmon strip as above. Save the results with the suffixes _shiny and _shiny_sleep. The saved ordinary coat remains unchanged.
