# Greater Roadrunner • Streaked breast

The Greater Roadrunner (*Geococcyx californianus*) has dark chest streaks on a warm ground. [Cornell’s field guide](https://www.allaboutbirds.org/guide/Greater_Roadrunner/id/) describes that pattern, and [White Sands National Park](https://www.nps.gov/whsa/learn/nature/roadrunner.htm) describes the similar appearance of both sexes. This ordinary drawing emphasizes the streaks. It makes no claim of a separate biological morph, sex, age or natural frequency. The one-in-sixteen draw is a game rule.

The reference was [Jessie Eastland’s *The Greater Roadrunner Walking*](https://commons.wikimedia.org/wiki/File:The_Greater_Roadrunner_Walking.jpg) ([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)), already in the project's woodland240 library as `greater_roadrunner/sources/stalk.jpg`. The artist used it to study how pale edges break up the dark neck feathers. No photograph or sampled image data ships here.

## Drawing on the rig

[Compare the original and finished skins](preview.png) on the r130 Java model. These are offline views of the throat, upper breast, raised tail and sprint. The neck covers much of the chest at rest. Two broken strokes continue onto the breast to keep the pattern legible as the neck turns.

[streaks.art](streaks.art) contains the hand-entered Pixel Studio layer. Its six grids are also stored in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) under `greater_roadrunner.field_a`, matched exclusively to `greater_roadrunner.png` by [sheets.tsv](../0.62.106/field-coats/sheets.tsv). Dots preserve the underlying texel. All eight colors come from the existing palette. The neck has three 3 × 7 grids. The chest has one 5 × 4 front grid and two 3 × 4 side returns. They stop short of the buff belly. The head, crest, wings, feet and tail are unchanged.

Use the standard [paintCoats process](../0.62.106/field-coats/README.md) with the original `textures/entity/greater_roadrunner.png`. It writes the complete 64 × 64 skin to `textures/coat/greater_roadrunner.field_a/greater_roadrunner.png`. The six stamps cover 57 positions and change 45 opaque pixels. The original alpha channel is identical throughout. The approved PNG has SHA-256 `f537da1010abc16bd4d97c8d3c956367c7ceec4b6af3162b4ad1204bc353c1be`.

The [independent review](verdict.md) passed round one. Its hash identifies the studio copy of the layer before Git line-ending normalization. The isolated marks flagged on the sparse layer were checked against the completed skin on the moving joints. The project painter reproduced the reviewed composite byte for byte.
