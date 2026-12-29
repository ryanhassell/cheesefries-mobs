# Elephant · Forked ear veins

Open the [paired model views](preview.png) to compare the adult elephant in the journal, head on, walking and spreading its ears. The lower close-ups show the difference between the two ears. The left fork has a narrow fan at the top. The right fork splits earlier and sends a longer branch down the ear.

## Field evidence

This design follows the African savanna elephant (*Loxodonta africana*). The game's `ElephantContent` places herds in grazed grassland or mound savanna within reach of a river. The adult model has broad, flared ears.

- [ElephantVoices on identifying African elephants](https://www.elephantvoices.org/using-ear-notches-and-tears-to-id-african-elephant) explains that each ear has an individual surface pattern of veins. We used that feature and left the ear margins intact.
- [African Wildlife Foundation, *Studying Elephants*, PDF p. 78](https://www.awf.org/sites/default/files/media/Resources/Books%20and%20Papers/AWF_7_studying_elephants_eng.pdf#page=78) describes prominent ear veins as a way to recognize individuals.
- [African elephant ear anatomy, figure 5B, PDF p. 22](https://mdpi-res.com/bookfiles/book/10581/Infrared_Thermography_as_a_Tool_for_Assessing_Animal_Welfare_and_Its_Usefulness_in_Veterinary_Research.pdf?v=1740634238#page=22) shows how the vessels branch across the ear.

Both patterns are original drawings. Their placement and emphasis simplify that anatomy so players can see it at journal size. The game groups a range of natural patterns into one ordinary appearance. The one-in-sixteen draw is a gameplay choice. It says nothing about the proportion of real elephants with visible veins.

## Art and reproduction

The [pixel-studio source](forks.art) contains two hand-placed 16 × 15 brushes on the native 256 × 192 adult atlas. The six colors shade the soft ridge of the vessels and let the tips fade against the existing skin. The left brush starts at (136, 22) and changes 63 opaque texels. The right starts at (196, 22) and changes 59. The two 20 × 22 ear planes show a single painted surface from either side. All other texels and every alpha value match the original.

The adult texture applies to both sexes. The small calf ears use their own 8 × 7 planes and keep their existing texture. A calf saves its single draw and displays the result at growth. Existing residents keep their appearances.

The two matching rows in [brushes.tsv](../0.62.106/field-coats/brushes.tsv) and one in [sheets.tsv](../0.62.106/field-coats/sheets.tsv) feed the [coat build](../0.62.106/field-coats/README.md). Run `paintCoats` to reproduce the packaged elephant PNG. Compare it with the sparse layer from `forks.art` over the original. Git source omits the review snapshot’s final empty line. Both assemble to a byte-identical transparent layer. The [review](verdict.md) covers both the layer and model views. The previews use the game's model, poses and UV coordinates in an offline renderer.
