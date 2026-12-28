# Dark mottling • Ptarmigan

![Adult summer comparison in four poses, with original moult, winter and chick below](preview.png)

The game identifies a tundra grouse simply as Ptarmigan. The high-fell habitat, white wings and dark tail informed the choice of Rock Ptarmigan (*Lagopus muta*) as the reference. The [Cornell Lab of Ornithology](https://www.allaboutbirds.org/guide/Rock_Ptarmigan/id/) describes the dark and pale browns of mottled birds, summer barring and darker populations in the far north and on maritime islands. The [Alaska Department of Fish and Game](https://www.adfg.alaska.gov/index.cfm?adfg=smallgamehunting.rockptarmigan) describes dark summer feathers, pale wings and differences in when summer plumage appears.

This is an ordinary illustration of that variation. It does not identify an island, population or sex. The in-game 1 in 16 draw is a design choice. The current local summer coat controls visibility, including when the game's season effects are off. An individual's choice survives seasonal changes. Chick, moult and winter use their native sheets.

## Drawing and rebuild

The [Pixel Studio ink atlas](mottling.art) is a flat hand-typed 64 × 64 layer. Twelve matching rows in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) use the same digits and palette. All select exactly `ptarmigan.png`. The project's [Bake.java](../0.62.106/field-coats/Bake.java) assembles the ink over the existing summer sheet. The result ships as a [complete new skin](../../src/main/resources/assets/realistic_worldgen/textures/coat/ptarmigan.field_a/ptarmigan.png).

Broken buff marks turn over the 6 × 5 back, the 5 × 3 breast top and the leading edge of the rump. The opposite ends of the front breast carry shorter bars. Two deliberate gaps preserve the dark outline by the wing. No ink covers the face, comb, tail, wing feathers, belly or boots. The original skin supplies every other pixel. No model edits, blanket tint, procedural noise or particles.

Run the existing `paintCoats` task to reproduce the full skin or use Pixel Studio's `assemble.py mottling.art --out <directory>` to check the ink alone. The stock painter reports 12 grids, 138 strokes and 138 changed pixels. The [independent review](verdict.md) passed in one round after a preliminary visual correction. Pixel Studio's contrast and cluster checks flag small grids. The assembled preview above uses the actual r129 model, posed in an offline renderer. Git normalizes the review source's final line ending. The drawing and palette are unchanged.

| File | SHA-256 |
| --- | --- |
| Pixel Studio review source | `53b768e4b27f834d3baa7db368f4be770a5abb47480b881d8348fff333b35e99` |
| Git source | `e665a8fbda3280d45c87b206e5a95261e06830081956e30c1feefa60f33593a7` |
| Ink PNG | `49db0760b2f16bcf178126c8f2c0bf0c43b9f3b99138ff2cdfbafb8b6e47929e` |
| Full runtime PNG | `554d57bd84e93f5f4705d0089c11baddfe53ea88eef710d46610039e2e225c42` |
