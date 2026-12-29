# Mallard hen • Dark bill saddle

[Compare original and marked hens](preview.png) · [Pixel Studio layer](saddle.art) · [Independent review](verdict.md)

[Andersson et al., Ornis Svecica 26, 61–81 (2016)](https://doi.org/10.34080/os.v26.22530) describe individual variation in the extent, shape and intensity of the dark patch on the upper bill of a female mallard (*Anas platyrhynchos*). See the discussion of female bills and Figure 12. The patch often ends before the dark nail at the bill tip. [Bernard Spragg’s side photograph](https://commons.wikimedia.org/wiki/File:Mallard_female_%2811769849824%29.jpg) shows the dark curve around the nostril and the break before the nail. The photograph is [CC0](https://creativecommons.org/publicdomain/zero/1.0/). It was used for visual reference only.

The field entry represents a broad saddle among adult hens. Its dark edge reaches farther down one side than the other. The original orange margin remains visible between the patch and the tip. The duckling phase keeps its ordinary skin, including on a bird with a saved marking. One draw in sixteen among eligible new hens and a permanent saved result are game conventions. The reference does not establish either the frequency or lifetime stability of this particular pattern.

## Native controls

[Duck.java](../../src/main/java/org/realisticworldgen/fabric/Duck.java) preserves the renderer’s UUID-based plumage selection. A new bird enters the ordinary draw only if it has both hen plumage and the hen role assigned by [BirdLife](../../src/main/java/org/realisticworldgen/fabric/bird/BirdLife.java). The existing role and plumage can differ. Neither is rewritten. The discovery and renderer use the same saved result, hidden until adulthood. The guide keeps the drake as the original portrait and opens the additional entry on the marked hen at 35°.

## Painting and reproduction

The [actual Java model](../../src/client/java/org/realisticworldgen/client/DuckModel.java) puts the upper bill at UV 0,52. Its top starts at 4,52. The rearmost row is buried in the head. Three typed brush rectangles change seven opaque pixels, four on top and three on the edges. The orange gap at 5,54 and the nail at 5,55 are unchanged. The lower mandible, head, blue speculum, body, feet and cutouts retain every native pixel.

Use [paintCoats](../0.62.106/field-coats/README.md) with [these brushes](../0.62.106/field-coats/brushes.tsv) and the [hen selector](../0.62.106/field-coats/sheets.tsv) to rebuild the [marked skin](../../src/main/resources/assets/realistic_worldgen/textures/coat/duck.field_a/duck_hen.png). The [original hen](../../src/main/resources/assets/realistic_worldgen/textures/entity/duck_hen.png) and [original drake](../../src/main/resources/assets/realistic_worldgen/textures/entity/duck_drake.png) remain unchanged. The offline preview uses the native model and poses. Its first column compares the two hens at the same angle so the bill markings can be compared directly.
