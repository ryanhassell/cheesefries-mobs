# Alligator snapping turtle • Dark head blotches

[Six original and marked views](preview.png) · [Pixel Studio source](blotches.art) · [Visual review](verdict.md)

[Naturalis, Turtles of the World](https://turtles.linnaeus.naturalis.nl/linnaeus_ng/app/views/species/taxon.php?id=7971) describes optional dark head blotches in the alligator snapping turtle under its older genus name *Macroclemys*. [Texas Turtles](https://www.texasturtles.org/alligator-snapping-turtle) uses *Macrochelys temminckii*. The drawing avoids age-related lightening, the pale patch by the ear and the eye itself.

[Sam Stukel, USFWS Mountain-Prairie](https://commons.wikimedia.org/wiki/File:Alligator_snapping_turtle_%2851239805410%29_%28cropped%29.jpg) and [USFWS Southeast](https://commons.wikimedia.org/wiki/File:Alligator_Snapping_Turtle_%285687008503%29.jpg) supplied visual references for the shape of the head, patches near the temple and natural earth tones. No photo pixels are included.

The flat brush spans the original 128 × 64 UV sheet. Two offset dark areas on the crown turn down behind the eyes. Native olive scales show through. The 24 crown pixels and 5 and 6 temple pixels leave the eyes, ochre flecks, beak, jaw, lure and shell untouched. All 35 changed pixels appear across the six views of the existing model. The lure pose shows only the near temple from this angle.

The three hand-placed stamps in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) reproduce the source above. [Bake.java](../0.62.106/field-coats/Bake.java) composes them on the original sheet for the game and journal. Each newly created turtle has a one-in-sixteen chance in the game's ordinary draw. This is a game setting. The references do not estimate prevalence. A loaded turtle retains its previous appearance.
