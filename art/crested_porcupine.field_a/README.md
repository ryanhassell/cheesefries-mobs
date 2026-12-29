# Crested porcupine · Dark rump stripe

[Hand-painted layer](mantle.art) · [Game texture](../../src/main/resources/assets/realistic_worldgen/textures/coat/crested_porcupine.field_a/crested_porcupine.png) · [Independent review](verdict.md)

## Field mark

The [original species entry](../../README.md#aardvarks-and-crested-porcupines-in-0400) identifies the crested porcupine as [*Hystrix cristata*](https://animaldiversity.org/accounts/Hystrix_cristata/). [D. J. van Weers, 1979, p. 231](https://repository.naturalis.nl/pub/504738/BEAU1979029356001.pdf#page=17) describes the midline of the rump as black or mottled. [Mori et al., 2017, Table 1](https://boa.unimib.it/retrieve/e39773b4-867b-35a3-e053-3a05fe0aac26/Morietal.2017_H.indica.pdf#page=3) list both appearances in the *H. cristata* row. The white rump in the neighboring rows belongs to other species.

The [original skin](../../src/main/resources/assets/realistic_worldgen/textures/entity/crested_porcupine.png) retains its pale flecks along the center of the quills. Look from above for a continuous black center in the new ordinary form. The stripe follows the raised quill fan and the dark fur beneath it. Ivory tips and the two long banded spikes frame the stripe. The papers give no frequency for this marking. Its exact contour and the game's ordinary selection rate are design choices.

## Texture map

The [existing renderer](../../src/client/java/org/realisticworldgen/client/PorcupineRenderer.java) raises the quill fan separately from the body. Four small grids on the 128 × 64 texture keep the marking in the same place as the animal turns or folds the quills. Coordinates start at the upper left.

| Part | Columns | Rows | Painted texels |
| --- | --- | --- | ---: |
| Top of fan | 94–97 | 1–9 | 26 |
| Underside of fan | 100–103 | 1–8 | 20 |
| Top of rump | 12–14 | 0–5 | 14 |
| Back of rump | 29–31 | 10–12 | 6 |

The other 8,126 texels, including the head, crest, sides, feet, tail and quill tips, stay unchanged. Both forms use the same model and animations. The journal opens the striped form at 45° to show the mark. The original opens at 14°.

The [field-coat build](../0.62.106/field-coats/README.md) reads four `crested_porcupine.field_a` rows in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) and one source skin in [sheets.tsv](../0.62.106/field-coats/sheets.tsv).
