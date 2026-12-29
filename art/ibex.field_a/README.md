# Ibex • Dark shoulder patches

The original ibex has a tan shoulder with a thin darker line above the cream belly. On this second ordinary coat a brown patch sweeps down behind each shoulder and runs into a broader stripe that ends near the thigh. Watch the side of the animal as it steps across a ledge.

## Reference

The game calls this mountain animal an ibex. The drawing uses the Siberian ibex (*Capra sibirica*) as a marking reference. [Animal Diversity Web, Physical Description](https://animaldiversity.org/accounts/Capra_sibirica/) reports wide individual differences in the brown patches on the shoulders and sides, including animals that lack them. The [Altai ibex account, comparison after Tsalkin](https://www.wilddocu.de/altai-ibex-capra-sibirica-sibirica/) describes a variable shoulder band and a dark strip low on the flank toward the thigh. I left seasonal pale saddle markings out of this design.

These references inform the placement of the patches. The game keeps its existing species name, habitat, sex differences and anatomy. Both adults can carry the pattern. The one-in-sixteen draw on new animals, persistence and reveal at adulthood are gameplay choices. They give no estimate of prevalence in the wild.

## Drawing

[The transparent layer](mantle.art) uses eight colors on the shared 128 × 128 UV layout. The original tan shows through the gaps along each edge. I placed the left and right tufts separately and kept the deepest umber inside the shoulder, away from the moving legs. Two narrow grids soften the turn onto the top of the body without covering the spine.

| Paired grids | Upper left on the atlas | Size | Role |
| --- | --- | --- | --- |
| shoulder.left, shoulder.right | (0, 10) and (20, 10) | 10 × 9 | Tawny edges and dark centers |
| crest.left, crest.right | (10, 2) and (18, 2) | 2 × 6 | Short hairs over the shoulder |
| flank.left, flank.right | (0, 32) and (18, 32) | 7 × 5 | Taper above the belly |

Each finished skin changes 215 opaque texels and preserves the entire alpha channel. The horns, muzzle, beard, legs and underside keep their original pixels. The lighter doe and darker buck each use their own base. The kid keeps its own unpainted skin. Its saved pattern becomes visible and collectible only after growth.

## Rebuild and review

Use the [field coat baking instructions](../0.62.106/field-coats/README.md) with the six `ibex.field_a` grids in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) and both adult entries in [sheets.tsv](../0.62.106/field-coats/sheets.tsv). The resulting skins are [buck](../../src/main/resources/assets/realistic_worldgen/textures/coat/ibex.field_a/ibex.png) and [doe](../../src/main/resources/assets/realistic_worldgen/textures/coat/ibex.field_a/ibex_female.png).

The paired views use the existing model with the same camera and pose for each control and its painted counterpart. They are offline renders. The small pairs show the original on the left at heights of 64, 40 and 24 pixels. [Independent review](verdict.md) passed round one.

[Adult buck](adult.png) · [Buck at playing size](size.png) · [Adult doe](doe.png) · [Doe at playing size](doe-size.png)
