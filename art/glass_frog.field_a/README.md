# Glass frog • Gold eyespots

The game uses a generic glass frog. The drawing refers to the emerald glass frog (*Espadarana prosoblepon*), whose green back can be plain or spotted. Both patterns occur within this species. Small dark flecks curve around yellow spots, creating marks that resemble eyes. Look down at the back and the folds above the hind legs.

## Evidence

* [Guayasamin et al., Glassfrogs of Ecuador, 2020](https://www.mdpi.com/1424-2818/12/6/222), *Espadarana prosoblepon*, Figure 95 and the accompanying “Color in life” account. The authors describe several dorsal patterns recorded in Ecuador, including plain green and yellow spots surrounded by dark ones. The figure compares animals from around Mindo. The account also describes streamside vegetation and clutches above water.
* [German Federal Agency for Nature Conservation, BfN-Schriften 740, species account](https://bfn.bsz-bw.de/files/1987/Schrift740.pdf#page=492). The diagnosis lists both unspotted individuals and instances of the broken dark outlines around yellow centers known as false ocelli.

These are visual references for a stylized marking. The exact arrangement on the game mesh, one-in-sixteen selection and adult reveal are game choices. The field sources provide no such frequency. There is no claim that all glass frog species have this marking. No photograph is copied into the art.

## Drawing and controls

[Hand-typed layer](ocelli.art) · [Paired poses](adult.png) · [Small comparisons](size.png) · [Independent review](verdict.md)

Nine grids with eight colors add 60 pixels to the original adult's 32 × 32 atlas. A yellow center is one pixel, with green-black flecks around it. The back and head use different broken outlines. Each thigh has its own position and shading. The original black eyes, pale lip, fingertips, toe tips and ventral skin remain exposed.

| Region | UV origin | Design |
|---|---|---|
| Upper back | (6,0) | Full broken ring near the hip, smaller mark near the shoulder |
| Flanks and rump | (0,6), (10,6), (16,6) | Uneven dark flecks around the upper side seams |
| Crown and temples | (4,9), (0,13), (11,13) | Off-center highlight, interrupted edge behind the brow |
| Thighs | (18,16), (4,22) | Offset yellow centers that follow each leg through the jump |

The [brush strokes](../0.62.106/field-coats/brushes.tsv) and [adult source](../0.62.106/field-coats/sheets.tsv) reproduce the [finished atlas](../../src/main/resources/assets/realistic_worldgen/textures/coat/glass_frog.field_a/glass_frog.png) with the [coat baking workflow](../0.62.106/field-coats/README.md). The PNG retains all 1,024 original alpha values. The adult renderer continues to supply its translucent tint. The tadpole and egg layer use separate, unmodified textures.

The comparisons project the native mesh headlessly and composite the front surface at the adult tint over a neutral background. They isolate the frog, omitting the separate egg cluster. For the journal pair both frogs share the 35° angle of the new entry. The existing entry still opens at 10°. The small pairs show the original on the left.
