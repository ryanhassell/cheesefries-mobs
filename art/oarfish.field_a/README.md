# Slanted bars on the oarfish

![Original and marked oarfish compared on the game model](preview.png)

## Field evidence

The [Smithsonian Tropical Research Institute account of *Regalecus russelii*](https://biogeodb.stri.si.edu/sftep/en/thefishes/species/5806) records small spots, oblique dark dashes and longer bars covering variable portions of the silver body within this species. This painting uses the longer slanted marks. The original has shorter shadowy marks under the fin.

The game calls the fish simply “Oarfish”. It has the flattened silver body, long paired pelvic rays and red dorsal ribbon of *Regalecus*. The game does not identify a particular species or stock. [Fishes of Australia on *R. glesne*](https://fishesofaustralia.net.au/home/species/1506) also reports dark streaks on the flanks. The [FAO identification sheet for oarfishes, page 7](https://www.fao.org/4/ad468e/AD468eJL.pdf#page=7) describes variation in marking dimensions at family level. The Smithsonian account supplies the within-species evidence.

The label describes a visible field mark. Its exact spacing, persistent identity and one-in-sixteen rate for new fish are gameplay choices. It carries no claim about natural prevalence, inheritance, age, sex, locality or lifelong stability.

## Painting and checks

The original skin and model are in the [0.49.0 source folder](../0.49.0/oarfish/). The new flat layer [bars.art](bars.art) was typed by hand in Pixel Studio over the current atlas. The periods leave original pixels intact. Eight brush entries and one sheet entry under [field-coats](../0.62.106/field-coats/) reproduce the complete 128 by 128 texture via the existing paintCoats task. The finished game asset is [oarfish.png](../../src/main/resources/assets/realistic_worldgen/textures/coat/oarfish.field_a/oarfish.png).

| Model side faces | Left origin and size | Right origin and size | Left and right pixels changed |
|---|---|---|---|
| Front | 23,18 · 14×5 | 1,18 · 14×5 | 19 and 18 |
| Mid | 63,18 · 13×5 | 43,18 · 13×5 | 16 and 18 |
| Rear | 101,17 · 13×4 | 82,17 · 13×4 | 14 and 14 |
| Tail | 94,40 · 10×3 | 77,40 · 10×3 | 7 and 7 |

Opposing faces run in different directions on this atlas. The staggered strokes fade toward the belly and stop clear of the joints. The face, fins, tail tip and all transparency remain unchanged. The [review](verdict.md) covers the flat layer and a supporting model comparison. The comparison above shows the same artwork on the native Java rig, with the opening view set to the oarfish journal’s 26° pitch. It is an offline projection with simple lighting. No game screenshots or external illustrations are included.
