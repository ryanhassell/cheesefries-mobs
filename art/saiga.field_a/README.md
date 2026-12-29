# Saiga · Narrow back stripe

[Pixel Studio source](ridge.art) · [Summer skin](../../src/main/resources/assets/realistic_worldgen/textures/coat/saiga.field_a/saiga.png) · [Review](verdict.md)

## What to look for

From slightly above, follow the brown line from the rump toward the shoulders. The darkest hairs sit just ahead of the tail. Both sexes wear the sandy summer coat. Horns distinguish adult males.

[Sokolov and Tembotov, Mammals · Ungulates (1993)](https://ru.djvu.online/file/n1AIhuVKhJ5z3) describe a deeper band of pigment along the summer back and neck in *Saiga tatarica*. They also describe how the fur over the sacrum and shoulder blades can be brown. Find the summer paragraph under Saiga by searching for “Окраска тела в летнем наряде”. [Shaw, General Zoology, p. 339](https://upload.wikimedia.org/wikipedia/commons/b/b9/General_zoology%3B_or%2C_Systematic_natural_history_%28IA_p2generalzoology02shawuoft%29.pdf#page=177) independently describes the dark dorsal stripe. [San Diego Zoo Wildlife Alliance](https://animals.sandiegozoo.org/animals/saiga) describes the contrast between the cinnamon summer coat and the pale winter coat.

The drawing emphasizes the visible intensity of a natural marking. Its exact width, broken edge and persistence between summers are game design choices. The sources give no rate for a discrete striped morph. The original lamb and winter skins remain in use.

## How the painting fits

The [saiga model](../../src/client/java/org/realisticworldgen/client/SaigaModel.java) maps a 64-unit grid onto the adult 128 × 128 texture. Its upper back occupies physical columns 24–35 and rows 0–23. Row 0 is the rump. The two hand-typed grids occupy the middle four columns, with 24 colored texels over the rump and 18 toward the shoulders. The other 16,342 pixels stay unchanged. Transparency in the source layer leaves the original fur visible.

Rebuild with the [field-coat instructions](../0.62.106/field-coats/README.md) using the two `saiga.field_a` rows in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) and its one summer-adult entry in [sheets.tsv](../0.62.106/field-coats/sheets.tsv). The game saves the ordinary choice once. Only a visible adult summer coat can unlock this entry. A marked animal shows the same stripe when the summer coat returns.
