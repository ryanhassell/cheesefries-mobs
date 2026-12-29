# Hippopotamus · Freckled pink

[Adult pairs](adult.png) · [Calf pairs](calf.png) · [Typed source](mara.art) · [Review](verdict.md) · [Adult texture](../../src/main/resources/assets/realistic_worldgen/textures/coat/hippo/hippo.png) · [Calf texture](../../src/main/resources/assets/realistic_worldgen/textures/coat/hippo/hippo_young.png)

## The sighting

In September 2010, Will and Matt Burrard-Lucas photographed a young common hippopotamus (*Hippopotamus amphibius*) near Kenya’s Mara River. [Their account](https://blog.burrard-lucas.com/2010/09/rare-pink-hippo-discovered-in-the-masai-mara/) describes pink skin, dark eyes and spots on the back. They found very few earlier reports. [National Geographic](https://www.nationalgeographic.com/animals/article/100929-pink-hippo-hippopotamus-leucism-leucistic-science-kenya-pictures) identifies the animal as an unusual field observation and reports a zoo specialist’s interpretation of reduced pigmentation. A [later report from Kenya](https://weather.com/science/nature/news/rare-pink-hippo-discovered) also describes freckled pink skin.

This entry records the observed markings. The reports do not give a population frequency or establish a particular mutation. The game uses its usual rare odds. The adult and calf skins show the same marking through growth in the game. The adult painting is an interpretation of the pattern, without assuming that anyone followed the photographed calf into adulthood.

## Two skins, one record

The native adult has a separate raised rump, small ears and tusks. The calf has its own short body and head. Compare the gray clusters over the pink back, including the rump in the adult, with the brown back of the ordinary **Pink feet** appearance. The two backs use different arrangements to keep small marks visible at each scale. The folds change direction on opposite sides. The cheek, lower flanks and belly use rose highlights and deeper folds. The dark eyes, nostrils, mouth, nails and adult tusks show through the original cutouts in the new brush layers.

[Pixel Studio source](mara.art) holds the adult at (0, 0) and the calf at (128, 0). Each grid was drawn by hand for its own UVs. Both skins keep the original alpha channel. The palette indices in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) are local to each brush so the same symbols can use the nine-color brush format without losing a shade. Select the corresponding adult and calf files in [sheets.tsv](../0.62.106/field-coats/sheets.tsv). Follow the [field-coat build instructions](../0.62.106/field-coats/README.md) to rebuild both.

| Skin | UV layout | Grids | Changed texels | Gray freckle texels |
|---|---|---:|---:|---:|
| Adult | 128 × 128. Back starts at (40, 0). Rump starts at (18, 57). Upper flanks occupy rows 40 through 47. | 31 | 7,000 | 209 |
| Calf | 64 × 64. Back starts at (12, 0). Upper flanks occupy rows 12 through 14. | 20 | 882 | 20 |

The paired views use the original `HippoModel`, pose code and fitted cameras in an offline renderer. The [independent review](verdict.md) covers both ages and Pixel Studio’s source, color, grayscale and detail sheets. No model, spawn habitat, native skin or previous painted skin changes.

## Saved identity

The displayed form is `hippo.shiny`. The body texture directory uses `hippo` under the project’s rare naming convention. The two ordinary keys remain `hippo.base` and `hippo.field_a`. A new rare hippo stores byte 14. Only that value maps to the internal rare choice for this species. Byte 9 keeps Pink feet and byte 8 keeps the original. Untagged residents and retired bytes, including 3, cannot reveal the new appearance. The original sighting location stays in history. The new rare location uses `v2:hippo.shiny`, and only a fresh sighting grants the current criterion.
