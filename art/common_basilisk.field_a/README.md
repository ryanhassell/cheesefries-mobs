# Common basilisk • Cream flank stripe

[Compare the two forms on the game model](preview.png) · [Pixel Studio brush](stripe.art) · [Visual review](verdict.md)

A cream line crosses the dark bars below the sail, brightest by the shoulder. It fades into the olive scales above the hip. Look side-on while the lizard stands still. A raised foreleg can cross the line during a water run.

## Field evidence

[Darren Naish, The Remarkable Basilisks](https://tetzoo.com/blog/2023/5/10/basilisks-revisited) identifies the pair in [Michelle Reback’s photograph](https://commons.wikimedia.org/wiki/File:Basilisk_Lizards_Fighting_edit_%28cropped%29.jpeg) as two male common basilisks (*Basiliscus basiliscus*) in Manuel Antonio National Park, Costa Rica, and notes variation in their stripes. Both have developed sails. The individual at left has a bright line above distinct dark bars. The other shows a much weaker lateral pattern. The photo was a reference for placement. The brush is original.

[The San Vito survey](https://www.scielo.sa.cr/j/rbt/a/nyPvWmL3SprgmbHjvfpZJKc/?lang=en) describes differences in stripe visibility by age and sex. This design takes its variation from the two crested males in one photograph and keeps the existing game's single crested body. Neither source establishes a frequency or lifelong stability. One draw in sixteen for new animals and saving its result are game conventions.

## Native artwork

The [original skin](../../src/main/resources/assets/realistic_worldgen/textures/entity/common_basilisk.png) and [original model source](../0.46.0/common_basilisk/common_basilisk.model.json) remain unchanged. The [alternate skin](../../src/main/resources/assets/realistic_worldgen/textures/coat/common_basilisk.field_a/common_basilisk.png) uses two typed brush shapes on the 64 × 64 atlas. On row 7 they touch columns 1–5 and 11–15. On row 8 they touch columns 1, 5, 11 and 15. The original central bar shows between the two dark accents on each side. The eyes, throat, sail, feet and tail retain the original colours.

[Brushes](../0.62.106/field-coats/brushes.tsv) and [sheets](../0.62.106/field-coats/sheets.tsv) are the inputs to [paintCoats](../0.62.106/field-coats/README.md). The reviewed layer combines with the base at exactly 14 pixels. All 4,096 alpha values stay unchanged. The preview renders the existing Java model offline with both textures in each view. The model’s normal journal angle already exposes the cream stripe.
