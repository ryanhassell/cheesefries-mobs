# Canary · Olive streaks

An ordinary field appearance for the Atlantic canary (*Serinus canaria*). The bird in the game is a small yellow finch of island scrub, with a separate chick skin and a cage. Its existing yellow appearance stays available.

## Evidence

* [SEO/BirdLife, Serín canario](https://seo.org/ave/serin-canario/) identifies the species and describes streaks across the back and flanks of both sexes.
* [Michael Dahlem, Atlantic Canary](https://mdahlem.net/dbirds/24/canary.php) describes the grey cap, dark tail, dark flight feathers and yellow edges. The field photos include perched and flying birds.
* [The canary comparison in Figure 4](https://pmc.ncbi.nlm.nih.gov/articles/PMC12598284/) describes the brown markings of wild canaries against yellow-green plumage. [The Wilson Journal of Ornithology study](https://research.monash.edu/en/publications/rapid-evolution-of-bright-monochromatism-in-the-domestic-atlantic/) compares wild birds with bright yellow domestic canaries of the same species.

The drawing borrows the wild feather pattern. Its gold face, chest and belly retain the game's shared adult colors. Real males and females differ in the amount and intensity of yellow. Both can receive the streaks in the game, independently of sex. The original bright yellow body is a stylized game skin. The one-in-sixteen draw and reveal on the adult model are game choices. Wild populations do not have those stated odds.

## Drawing and UV layout

[Typed source](olive.art) · [Six paired native poses](adult.png) · [Small matched pairs](size.png) · [Independent review](verdict.md)

The adult texture uses 28 hand-typed grids and nine colors. Across 667 opaque pixels, the plumage follows the native 64 × 64 UVs.

| Region | Placement |
|---|---|
| Mantle and sides | Three offset dark feather centers on the top face at (8,0). Shorter flank streaks on the side faces at (0,8) and (16,8). |
| Crown and nape | The cap starts at (38,0). Olive and ash cheeks stop behind the eyes. A narrow band continues over the exposed neck joint. |
| Wings | Arm faces at (7,24) and (35,24) carry dark feathers with a stepped yellow edge. Separate lower faces, hands, narrow rims and tips carry the pattern through a wingbeat. The transparent notches at the tips remain open. |
| Tail | Paired shafts at (44,14), lighter edges, an olive root and a shaded underside. The end and sides are separate strips. |

The controls use the native model in matched poses, rendered headlessly. The small pairs compare the original on the left and this form on the right. They approximate 64, 40 and 24 pixels in height. No face or wing geometry changed. The chick, eyes, eyelids, beak, breast, legs, toes, existing entity textures and cage sprites are unchanged.

The build uses the same typed strokes in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) and the adult row in [sheets.tsv](../0.62.106/field-coats/sheets.tsv). Use the [coat baking workflow](../0.62.106/field-coats/README.md) to reproduce the complete skin. The finished PNG is the native adult plus those strokes, with its original alpha throughout. No field texture is selected for the chick or cage. The cage saves the adult decision for release.
