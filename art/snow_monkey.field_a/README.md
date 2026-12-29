# Snow monkey · White tail tuft

[Paired views](preview.png) · [Pixel Studio drawing](tuft.art) · [Independent review](verdict.md) · [Finished skin](../../src/main/resources/assets/realistic_worldgen/textures/coat/snow_monkey.field_a/snow_monkey.png)

## Field mark

Some Japanese macaques (*Macaca fuscata*) have a tuft of white hair on the end of the short, furry tail. The [species account in Handbook of the Mammals of the World, volume 3, page 647](https://zenodo.org/records/6863180) describes this variation and the darker infant coat. [Japan Nature Guides](https://www.japannatureguides.com/japanese-macaque/) describes winters in the snowy forests of northern and central Honshu and the hot springs at Jigokudani. The species keeps its existing habitats. The white tip is independent of snow cover, time of year and sex.

In game, `snow_monkey.field_a` is an ordinary field marking. The game uses its existing one-in-sixteen draw for each new animal. Infants keep the original appearance until they grow up. The stored draw survives a reload at either age. The frequency and adult reveal are gameplay choices. The reference gives neither a frequency nor an age at which the white tuft first appears.

## Drawing on the model

The native 64 × 64 atlas supplies the face, brown body, pink rump and tail root. The three hand-drawn grids in `tuft.art` cover only the tip of `SnowMonkeyModel`’s 2 × 2 × 3 tail at `/body/tail`. The six warm tones carry a highlight from the upper surface around the end and into a darker, uneven fringe. A short brown section separates the tuft from the rump. The cooler snow layers on the crown and shoulders can shake off while the tip stays put.

| Grid | Origin in pixels | Opaque changes |
|---|---|---|
| `tuft.top.under` | 30, 23 | 4 above and 3 below |
| `tuft.left` | 27, 26 | 3 on one side |
| `tuft.right.end` | 33, 26 | 4 on the opposite side and 4 on the end |

The complete tail net spans 32 texels. The 18 edits leave the root face, adjacent ring, all alpha values and every other model part intact. Read the grids according to the [brush format](../0.62.106/field-coats/README.md), where a dot leaves the underlying pixel alone.

## Rebuild and check

Keep the same three grids and palette in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) and the single 64 × 64 registration in [sheets.tsv](../0.62.106/field-coats/sheets.tsv). Use [the field-coat bake instructions](../0.62.106/field-coats/README.md) to rebuild. The base remains `textures/entity/snow_monkey/snow_monkey.png`. Only the exact native texture can select the finished skin.

Pixel Studio round 1 passed independent review. Two palette-step warnings and two local-contrast warnings correspond to the brief transition between white fur and the darker underside. The reviewer examined the color and grayscale sheets, the detail page and the six pairs of posed models. The [paired views](preview.png) use the packaged model and its own pose code in an offline depth renderer. Across the six views all 18 edited texels are visible. The native opening journal view shows eight. The eyelids, muzzle, snowball, cap and shoulder snow use separate UVs.
