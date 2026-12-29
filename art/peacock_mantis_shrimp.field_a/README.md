# Peacock mantis shrimp · Broad leopard spots

The peacock mantis shrimp (*Odontodactylus scyllarus*) carries dark patches on the pale sides of its carapace. Look just behind the eyestalks. An upper spot sits above the folded club. Two lower spots run into the edge of the shell and become easier to see when the animal raises a club.

[Compare both skins on the original model](preview.png) · [Pixel Studio brush](spots.art) · [Independent review](verdict.md)

## Biological reference

Anna E. McQuillan compared photographs of the two sides of 26 peacock mantis shrimp in [*Visual signals of the peacock mantis shrimp, Odontodactylus scyllarus*](https://research-information.bris.ac.uk/en/studentTheses/visual-signals-of-the-peacock-mantis-shrimp-odontodactylus-scylla/), University of Bristol, 2025. [Chapter 3, section 3.4.2](https://research-information.bris.ac.uk/ws/portalfiles/portal/461607952/PGR_submission_McQuillan_Anna_P183047811.pdf#page=63) describes variation in spot count, size and spacing. The new marking shows a shrimp with a few large spots. Figure 3.2 shows how irregular spots meet the lower margin. Both sides of the model have corresponding spots, with small differences in outline.

[Animal Diversity Web](https://animaldiversity.org/accounts/Odontodactylus_scyllarus/) locates these markings on the lower sides of the carapace. [FFESSM DORIS](https://doris.ffessm.fr/Especes/Odontodactylus-scyllarus-Mante-de-mer-paon-1892) provides photographs and a description of the dark lateral markings. These sources guide the placement and pattern. The seven paint colors follow the game's existing warm shell highlights and blue-black shadows.

The game uses its ordinary 1-in-16 draw for new animals. The odds and lifetime persistence are game choices. The research does not establish a population frequency, a unique identity for each pattern or its persistence through molts.

## Paint and rebuild

I drew two 8 × 4 grids by hand for the `/shield` box on the 128 × 64 `peacock_mantis_shrimp.png` atlas. The eye stalks, upper plates, legs, clubs, abdomen and fan retain their original pixels. Transparent cells in the brush leave the underlying shell intact. The finished skin preserves the full alpha channel.

| Grid | Upper left (u, v) | Size | Changed pixels |
|---|---|---|---:|
| `shield.east` | 13, 8 | 8 × 4 | 25 |
| `shield.west` | 0, 8 | 8 × 4 | 24 |

The [two brush rows](../0.62.106/field-coats/brushes.tsv) and [sheet selection](../0.62.106/field-coats/sheets.tsv) reproduce the reviewed skin through the [existing bake](../0.62.106/field-coats/README.md). The [new skin](../../src/main/resources/assets/realistic_worldgen/textures/coat/peacock_mantis_shrimp.field_a/peacock_mantis_shrimp.png) applies only to this species’ original texture. The preview uses the original model, poses and UVs with an offline depth-tested renderer.
